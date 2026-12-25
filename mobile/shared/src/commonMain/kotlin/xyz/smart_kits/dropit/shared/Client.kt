package xyz.smart_kits.dropit.shared

import io.ktor.client.HttpClient
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.OutgoingContent
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** What the app keeps for the client: its key and the service addresses that worked */
interface ClientStore {
    suspend fun token(): String?
    suspend fun endpoints(): List<String>?
    suspend fun setEndpoints(list: List<String>)

    /** Sends that got no answer, not yet told to the service (see [missedAfter]); null when there are none */
    suspend fun missed(): String? = null
    suspend fun setMissed(list: String?) {}
}

private val SEND_PATH = Regex("^/v1/(ingest|items/\\d+/resend)")
private val FILE_PATH = Regex("^/v1/ingest/(file|blob)")
private const val MISSED_EACH = 100

/**
 * Sends that got no answer are counted on the phone (why, text or file, how many times; nothing else) and told with the next request that
 * carries the key, which costs no request of its own. [kept] is what is counted so far, like `timeout.file.1,network.text.2`; the result adds
 * the request to [path], when that was a send. Null: nothing to keep.
 */
fun missedAfter(kept: String?, path: String, why: Throwable?): String? {
    val sum = linkedMapOf<String, Int>()
    fun add(key: String, n: Int) { sum[key] = minOf((sum[key] ?: 0) + n, MISSED_EACH) }
    kept.orEmpty().split(',').filter { it.contains('.') }.forEach { p -> add(p.substringBeforeLast('.'), p.substringAfterLast('.').toIntOrNull() ?: 0) }
    if (SEND_PATH.containsMatchIn(path)) {
        val late = why is AttemptTimeout || why is ConnectTimeoutException || why is SocketTimeoutException
        add((if (late) "timeout" else "network") + "." + (if (FILE_PATH.containsMatchIn(path)) "file" else "text"), 1)
    }
    return sum.entries.joinToString(",") { "${it.key}.${it.value}" }.ifEmpty { null }
}

/** A file to send: opened again for every attempt, so a retry starts from the beginning */
class FileBody(val length: Long, val open: () -> ByteReadChannel)

/** After a connection dropped on the way (a flaky proxy), the same address is tried again after these waits */
val RETRY_MS = listOf(400L, 1200L)

/**
 * How long the first try of an ordinary request (not a file) may take; each later try gets one more of these (10 s, 20 s, 30 s). A try
 * that needs a new connection is slow on a bad network, so the first is short only to find a dead connection quickly, and the
 * ones after it wait long enough for a new connection to be made. A stuck request costs seconds, not minutes.
 */
const val ATTEMPT_MS = 10_000L

private val MONOTONIC_ORIGIN = kotlin.time.TimeSource.Monotonic.markNow()

/** The warm-up gives up after this long (it is never waited for) */
const val WARM_TIMEOUT_MS = 15_000L

/** How asking for a file ended: 200 with all its bytes handed over, or the refusal and what it said */
class Fetched(val status: Int, val refusal: String?) {
    /** How many seconds until it may be asked again, when the refusal said */
    val retryAfter: Long? get() = refusal?.let { Regex("\"retry_after\"\\s*:\\s*(\\d+)").find(it)?.groupValues?.get(1)?.toLongOrNull() }
}

/** One try ran out of time: nothing came back */
class AttemptTimeout : Exception("no answer in time")

/**
 * The only layer between a phone app and the dropit service. Falls back to the next address and remembers
 * the one that works; a server's answer (even an error) is never a reason to try another address.
 */
/** [block] with the per-try deadline, unless it is a file on its way (those take as long as they take) */
private suspend fun <T> withDeadline(on: Boolean, ms: Long, block: suspend () -> T): T =
    // On the real clock (a test's virtual time must not make a slow answer look like a quiet one)
    if (!on) block() else withContext(Dispatchers.Default) { withTimeoutOrNull(ms) { block() } } ?: throw AttemptTimeout()

class DropitClient(
    private val http: HttpClient,
    private val store: ClientStore,
    private val defaults: List<String> = listOf(DEFAULT_ENDPOINT),
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    private val attemptMs: Long = ATTEMPT_MS,
    /** One line per try (path, which try, how it ended, how long): for finding out where a slow request spends its time. Never a token or a body */
    private val trace: (String) -> Unit = {},
    /** Milliseconds on a clock that only goes forward: what the warm-up's spacing is measured on */
    private val clock: () -> Long = { MONOTONIC_ORIGIN.elapsedNow().inWholeMilliseconds },
) {
    private var lastWarmAt: Long? = null

    /**
     * Open a connection to the service before one is needed (the person is still choosing or writing), by asking for a tiny file
     * that is just there for this: no key, nothing sent, nothing kept. Quiet: never more than once in [WARM_GAP_MS], only the
     * first address, no second try, no other address, and any failure is swallowed — this is not a send. True when it connected.
     */
    suspend fun warm(): Boolean {
        val now = clock()
        if (!warmDue(lastWarmAt, now)) return false
        lastWarmAt = now
        val spec = Requests.warm()
        val url = endpointList(store.endpoints(), defaults).first().trimEnd('/') + spec.target
        val began = kotlin.time.TimeSource.Monotonic.markNow()
        return try {
            val status = withDeadline(true, WARM_TIMEOUT_MS) {
                val res = http.request(url) { method = HttpMethod.Get }
                res.bodyAsText()
                res.status.value
            }
            trace("warm: $status in ${began.elapsedNow().inWholeMilliseconds} ms")
            status in 200..299
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            lastWarmAt = null     // nothing was warmed: the next chance may try
            trace("warm: ${e::class.simpleName}")
            false
        }
    }

    /**
     * A received file, from the address the service gave for it, over the connection everything else uses (opening another one is the slow
     * part on a phone network). The address speaks for itself: no key goes with it. [onOpen] is given the size (null when not said) once
     * the file is really coming, then [onBytes] each piece as it comes. One try: whoever asked decides about another.
     */
    suspend fun download(url: String, onOpen: suspend (Long?) -> Unit, onBytes: suspend (ByteArray, Int) -> Unit): Fetched =
        http.prepareGet(url).execute { res ->
            if (res.status.value != 200) return@execute Fetched(res.status.value, res.bodyAsText().take(4096))
            val size = res.headers["content-length"]?.toLongOrNull()?.takeIf { it > 0 }
            onOpen(size)
            val channel = res.bodyAsChannel()
            val buffer = ByteArray(64 * 1024)
            var got = 0L
            while (true) {
                val n = channel.readAvailable(buffer)
                if (n < 0) break
                if (n > 0) { onBytes(buffer, n); got += n }
            }
            // A connection that broke off can end the reading like the end of the file does: half a file is not a file
            channel.closedCause?.let { throw it }
            if (size != null && got != size) throw kotlinx.io.IOException("got $got of $size bytes")
            Fetched(200, null)
        }

    suspend fun send(spec: RequestSpec, file: FileBody? = null): Answer {
        val endpoints = endpointList(store.endpoints(), defaults)
        val token = if (spec.auth) store.token() else null
        val took = if (token != null) store.missed() else null
        if (took != null) store.setMissed(null)
        val target = spec.target + (took?.let { (if ('?' in spec.target) "&" else "?") + "missed=" + it } ?: "")
        var lastErr: Throwable? = null
        for (base in endpoints) {
            val url = base.trimEnd('/') + target
            val (status, text) = try {
                attempt(spec, url, token, file)
            } catch (e: CancellationException) {
                if (took != null) store.setMissed(took)
                throw e
            } catch (e: Throwable) {
                lastErr = e
                continue
            }
            if (base != endpoints.first()) store.setEndpoints(listOf(base) + endpoints.filter { it != base })
            return parse(status, text)
        }
        if (token != null) missedAfter(listOfNotNull(took, store.missed()).joinToString(","), spec.path, lastErr)?.let { store.setMissed(it) }
        throw OfflineError(lastErr)
    }

    private suspend fun attempt(spec: RequestSpec, url: String, token: String?, file: FileBody?): Pair<Int, String> {
        var tries = 0
        while (true) {
            try {
                val began = kotlin.time.TimeSource.Monotonic.markNow()
                var serverTime: Long? = null
                val answer = withDeadline(file == null, attemptMs * (tries + 1)) { val res = http.request(url) {
                    method = HttpMethod.parse(spec.method)
                    if (token != null) header("authorization", "Bearer $token")
                    for ((k, v) in spec.headers) header(k, v)
                    when {
                        file != null -> setBody(object : OutgoingContent.ReadChannelContent() {
                            override val contentLength = file.length
                            override val contentType = spec.contentType?.let { ContentType.parse(it) }
                            override fun readFrom() = file.open()
                        })
                        spec.body != null -> {
                            header("content-type", "application/json")
                            setBody(spec.body.toString())
                        }
                    }
                }
                    serverTime = serverMs(res.headers["server-timing"])
                    res.status.value to res.bodyAsText()
                }
                // The service's own part of the time, when it says it: what is left is the network and making the connection
                val inService = serverTime?.let { " (service $it ms)" }.orEmpty()
                trace("${spec.method} ${spec.path.substringBefore('?')} try ${tries + 1}: ${answer.first} in ${began.elapsedNow().inWholeMilliseconds} ms$inService")
                return answer
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                trace("${spec.method} ${spec.path.substringBefore('?')} try ${tries + 1}: ${e::class.simpleName}")
                // A request that never got a connection was never sent: trying again cannot do it twice, even for creating or joining
                // Said again: only what is safe to send twice is tried again after it ran out of time (it may have got there)
                if (!(spec.retriable || e is ConnectTimeoutException) || tries >= RETRY_MS.size) throw e
                sleep(RETRY_MS[tries++])
            }
        }
    }
}
