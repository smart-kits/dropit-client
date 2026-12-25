package xyz.smart_kits.dropit.shared

import io.ktor.client.HttpClient
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Addresses, retries and what is sent on the wire */
class ClientTest {
    private class Store(var endpointsSaved: List<String>? = null, val token: String? = "dk_t") : ClientStore {
        override suspend fun token() = token
        override suspend fun endpoints() = endpointsSaved
        override suspend fun setEndpoints(list: List<String>) { endpointsSaved = list }
        var missed: String? = null
        override suspend fun missed() = missed
        override suspend fun setMissed(list: String?) { missed = list }
    }

    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private fun dropped(): Nothing = throw Exception("connection reset")

    @Test fun `a request that goes quiet is given up after the deadline and a read is tried again while a write is not`() = runTest {
        var n = 0
        val engine = MockEngine { _ ->
            n++
            if (n == 1) kotlinx.coroutines.delay(5_000)     // a connection that went quiet
            respond("""{"devices":[]}""", HttpStatusCode.OK, json)
        }
        val waits = mutableListOf<Long>()
        val t0 = kotlin.time.TimeSource.Monotonic.markNow()
        val a = DropitClient(HttpClient(engine), Store(), listOf("https://a.example"), sleep = { waits += it }, attemptMs = 300).send(Requests.devices())
        assertEquals(2, n)
        assertEquals(listOf(RETRY_MS[0]), waits)
        assertTrue(t0.elapsedNow().inWholeMilliseconds < 3_000, "gave up at the deadline, not when the quiet connection finally answered")
        assertTrue(a.data.containsKey("devices"))

        var m = 0
        val stuck = MockEngine { _ -> m++; kotlinx.coroutines.delay(5_000); respond("{}", HttpStatusCode.OK, json) }
        assertFailsWith<OfflineError> { DropitClient(HttpClient(stuck), Store(), listOf("https://a.example"), sleep = {}, attemptMs = 300).send(Requests.createAccount("Phone", null)) }
        assertEquals(1, m)
    }

    @Test fun `asking for a checkout is tried again when no answer comes while creating an account is not`() = runTest {
        var n = 0
        val engine = MockEngine { _ ->
            n++
            if (n == 1) kotlinx.coroutines.delay(5_000)
            respond("""{"checkout_url":"https://x.example/upgrade?_ptxn=txn_1","transaction_id":"txn_1"}""", HttpStatusCode.OK, json)
        }
        val a = DropitClient(HttpClient(engine), Store(), listOf("https://a.example"), sleep = {}, attemptMs = 300).send(Requests.checkout("year"))
        assertEquals(2, n)
        assertTrue(a.str("checkout_url")!!.contains("_ptxn"))
    }

    @Test fun `a connection that never opened is tried again even for creating an account while a dropped one is not`() = runTest {
        var n = 0
        val engine = MockEngine { _ ->
            n++
            if (n <= 2) throw ConnectTimeoutException("connect", null)
            respond("""{"user_id":"u","device_id":"d","token":"dk_x"}""", HttpStatusCode.OK, json)
        }
        val waits = mutableListOf<Long>()
        val a = DropitClient(HttpClient(engine), Store(), listOf("https://a.example"), sleep = { waits += it }).send(Requests.createAccount("Phone", null))
        assertEquals("dk_x", a.str("token"))
        assertEquals(3, n)
        assertEquals(RETRY_MS, waits)

        var m = 0
        val dropping = MockEngine { _ -> m++; dropped() }
        assertFailsWith<OfflineError> { DropitClient(HttpClient(dropping), Store(), listOf("https://a.example"), sleep = {}).send(Requests.createAccount("Phone", null)) }
        assertEquals(1, m)
    }

    @Test fun `U-R1 the second address works and is remembered first`() = runTest {
        val seen = mutableListOf<String>()
        val engine = MockEngine { req ->
            seen += req.url.host
            if (req.url.host == "a.example") dropped()
            respond("""{"plan":"free"}""", HttpStatusCode.OK, json)
        }
        val store = Store(listOf("https://a.example", "https://b.example"))
        val waits = mutableListOf<Long>()
        val answer = DropitClient(HttpClient(engine), store, listOf("https://b.example", "https://a.example"), sleep = { waits += it }).send(Requests.me())
        assertEquals("free", answer.str("plan"))
        assertEquals(listOf("a.example", "a.example", "a.example", "b.example"), seen)
        assertEquals(RETRY_MS, waits)
        assertEquals(listOf("https://b.example", "https://a.example"), store.endpointsSaved)
    }

    @Test fun `U-R2 an error answer does not try another address`() = runTest {
        val seen = mutableListOf<String>()
        val engine = MockEngine { req ->
            seen += req.url.host
            respond("""{"error":"RATE_LIMITED","window":"hour"}""", HttpStatusCode.TooManyRequests, json)
        }
        val client = DropitClient(HttpClient(engine), Store(listOf("https://a.example", "https://b.example")), listOf("https://b.example", "https://a.example"), sleep = {})
        val err = assertFailsWith<ApiError> { client.send(Requests.ingestText("text", "x", null, 1)) }
        assertEquals("RATE_LIMITED", err.code)
        assertEquals(listOf("a.example"), seen)
    }

    @Test fun `U-R3 a send gets through after two dropped connections`() = runTest {
        var drops = 2
        val engine = MockEngine { if (drops-- > 0) dropped() else respond("""{"seq":9}""", HttpStatusCode.OK, json) }
        val answer = DropitClient(HttpClient(engine), Store(listOf("https://a.example")), listOf("https://a.example"), sleep = {})
            .send(Requests.ingestText("text", "x", null, 1))
        assertEquals(9L, answer.seq)
    }

    @Test fun `U-R4 U-R5 joining is sent once per address · and no answer anywhere is offline`() = runTest {
        val seen = mutableListOf<String>()
        val engine = MockEngine { req -> seen += req.url.host; dropped() }
        val client = DropitClient(HttpClient(engine), Store(listOf("https://a.example")), listOf("https://b.example", "https://a.example"), sleep = {})
        assertFailsWith<OfflineError> { client.send(Requests.claim("ABC123", "Redmi", null, null)) }
        assertEquals(listOf("a.example", "b.example"), seen)
    }

    @Test fun `the key goes only where it is needed`() = runTest {
        val auths = mutableListOf<String?>()
        val engine = MockEngine { req -> auths += req.headers["authorization"]; respond("{}", HttpStatusCode.OK, json) }
        val client = DropitClient(HttpClient(engine), Store(), sleep = {})
        client.send(Requests.me())
        client.send(Requests.claim("ABC123", "Redmi", null, null))
        assertEquals(listOf("Bearer dk_t", null), auths)
    }

    @Test fun `a file is sent as its own bytes · with its length and type`() = runTest {
        val bytes = "hello file".encodeToByteArray()
        var got: ByteArray? = null
        var type: String? = null
        var length: Long? = null
        val engine = MockEngine { req ->
            got = req.body.toByteArray()
            type = req.body.contentType?.toString()
            length = req.body.contentLength
            respond("""{"seq":3}""", HttpStatusCode.OK, json)
        }
        val client = DropitClient(HttpClient(engine), Store(), sleep = {})
        val answer = client.send(Requests.ingestFile("a.txt", "text/plain", null, null), FileBody(bytes.size.toLong()) { ByteReadChannel(bytes) })
        assertEquals(3L, answer.seq)
        assertTrue(got.contentEquals(bytes))
        assertEquals("text/plain", type)
        assertEquals(bytes.size.toLong(), length)
    }

    @Test fun `a file comes over the same client without the key and piece by piece`() = runTest {
        val bytes = ByteArray(200_000) { (it % 251).toByte() }
        var asked: String? = null
        val engine = MockEngine { req ->
            asked = req.url.toString() + (req.headers["authorization"] ?: "")
            respond(bytes, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, bytes.size.toString()))
        }
        var size: Long? = null
        var got = ByteArray(0)
        val end = DropitClient(HttpClient(engine), Store(), listOf("https://a.example")).download("https://a.example/v1/files/7?s=x", { size = it }) { b, n -> got += b.copyOf(n) }
        assertEquals(200, end.status)
        assertEquals("https://a.example/v1/files/7?s=x", asked)
        assertEquals(bytes.size.toLong(), size)
        assertTrue(got.contentEquals(bytes))
    }

    @Test fun `sends that got no answer are counted and told once with the next request that carries the key`() = runTest {
        val urls = mutableListOf<String>()
        var down = true
        val store = Store()
        val client = DropitClient(HttpClient(MockEngine { r -> urls += r.url.toString(); if (down) dropped(); respond("{}", HttpStatusCode.OK, json) }), store, listOf("https://a.example"), sleep = {})
        assertFailsWith<OfflineError> { client.send(RequestSpec("POST", "/v1/ingest")) }
        assertEquals("network.text.1", store.missed)                      // once, however often it was tried
        assertFailsWith<OfflineError> { client.send(RequestSpec("POST", "/v1/ingest/file", listOf("kind" to "image"))) }
        assertEquals("network.text.1,network.file.1", store.missed)
        assertFailsWith<OfflineError> { client.send(Requests.devices()) }   // a read is not a send
        assertEquals("network.text.1,network.file.1", store.missed)
        down = false
        urls.clear()
        client.send(Requests.devices())
        client.send(Requests.devices())
        assertEquals(listOf("https://a.example/v1/devices?missed=network.text.1,network.file.1", "https://a.example/v1/devices"), urls)
        assertEquals(null, store.missed)
        assertEquals("timeout.file.2", missedAfter("timeout.file.1", "/v1/ingest/file", AttemptTimeout()))
        assertEquals("network.text.100", missedAfter("network.text.100", "/v1/items/5/resend", null))
    }

    @Test fun `a file that stops short is a failure, not a file`() = runTest {
        val engine = MockEngine { _ -> respond(ByteArray(1000), HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, "5000")) }
        val end = runCatching { DropitClient(HttpClient(engine), Store(), listOf("https://a.example")).download("https://a.example/f", {}) { _, _ -> } }
        assertTrue(end.exceptionOrNull() is kotlinx.io.IOException, end.toString())
    }

    @Test fun `a refused file hands over nothing and says when to ask again`() = runTest {
        val engine = MockEngine { _ -> respond("""{"error":"RATE_LIMITED","retry_after":120}""", HttpStatusCode.TooManyRequests, json) }
        val end = DropitClient(HttpClient(engine), Store(), listOf("https://a.example")).download("https://a.example/f", { error("opened") }) { _, _ -> error("bytes") }
        assertEquals(429, end.status)
        assertEquals(120L, end.retryAfter)
    }
}
