package xyz.smart_kits.dropit.work

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.ktor.utils.io.jvm.javaio.toByteReadChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import xyz.smart_kits.dropit.R
import xyz.smart_kits.dropit.app
import xyz.smart_kits.dropit.App
import xyz.smart_kits.dropit.shared.ASK_NONE
import xyz.smart_kits.dropit.shared.Answer
import xyz.smart_kits.dropit.shared.BatchPlan
import xyz.smart_kits.dropit.shared.SendFailure
import xyz.smart_kits.dropit.shared.Targets
import xyz.smart_kits.dropit.shared.targetsIn
import xyz.smart_kits.dropit.retentionMs
import xyz.smart_kits.dropit.shared.ApiError
import xyz.smart_kits.dropit.shared.BatchTooLarge
import xyz.smart_kits.dropit.shared.Failure
import xyz.smart_kits.dropit.shared.FileBody
import xyz.smart_kits.dropit.shared.FileInfo
import xyz.smart_kits.dropit.shared.Item
import xyz.smart_kits.dropit.shared.Letter
import xyz.smart_kits.dropit.shared.LaterStep
import xyz.smart_kits.dropit.shared.LetterFile
import xyz.smart_kits.dropit.shared.keepsWaiting
import xyz.smart_kits.dropit.shared.laterStep
import xyz.smart_kits.dropit.shared.Message
import xyz.smart_kits.dropit.shared.OfflineError
import xyz.smart_kits.dropit.shared.Requests
import xyz.smart_kits.dropit.shared.fileSize
import xyz.smart_kits.dropit.shared.mb
import xyz.smart_kits.dropit.shared.planBatch
import xyz.smart_kits.dropit.shared.sendConcurrently
import xyz.smart_kits.dropit.shared.seqRange
import xyz.smart_kits.dropit.shared.uploadPercent
import java.io.File

/**
 * Sends one held drop. Whatever happens, it ends in one notification: sent (gone after 3 seconds), or not
 * sent with the reason and a Retry button. Never says "sent" without an answer from the service.
 */
class SendWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val outbox = Outbox(context)
    private val notes = Notes(context)

    override suspend fun getForegroundInfo(): ForegroundInfo = foreground(inputData.getString(JOB) ?: "", 0, 0)

    private fun foreground(id: String, k: Int, n: Int, percent: Int? = null): ForegroundInfo {
        val note = notes.progress(id, k, n, this.id, percent)
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(Notes.progressIdFor(id), note, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(Notes.progressIdFor(id), note)
    }

    /** Started by itself because a connection came back, not by the person */
    private val auto get() = inputData.getBoolean(AUTO, false)

    override suspend fun doWork(): Result {
        val id = inputData.getString(JOB) ?: return Result.failure()
        // One run of a drop at a time: the one a person starts and the one that waited have different names, so the system would let both go
        if (!sending.add(id)) return if (auto) Result.retry() else Result.failure()
        if (!auto) underway.update { it + 1 }
        return try { send(id) } finally { sending.remove(id); away.remove(id); percents.update { it - id }; if (!auto) underway.update { it - 1 } }
    }

    private suspend fun send(id: String): Result {
        val app = applicationContext.app
        var job = outbox.load(id) ?: return if (auto) Result.success() else Result.failure()
        if (auto) when (laterStep(job.waiting, inList = app.letters.all.value.any { it.id == id }, undoOpen = app.letters.undoOpen(id), inTime = keepsWaiting(job.createdAt, System.currentTimeMillis()))) {
            LaterStep.GO -> {}
            LaterStep.HOLD -> return Result.retry()
            LaterStep.DROP -> { outbox.drop(id); notes.cancel(id); return Result.success() }
            LaterStep.EXPIRED -> { app.stopWaiting { it.id == id }; notes.cancel(id); return Result.success() }
            LaterStep.NOTHING -> return Result.success()
        }
        if (!app.account.signedIn) {
            return fail(job.id, applicationContext.getString(R.string.join_again), retry = true, rejoin = true)
        }
        val me = app.account.me()
        // Big photos are made smaller first (a setting; on unless turned off), once: a retry sends the same file, so it is the same size
        job = Shrink(outbox).apply(job, app.store.imageMode)
        val plan = try {
            planBatch(job.text, job.files.map { FileInfo(it.name, it.mime, it.size) }, job.title, null, me?.itemBytesLimit, job.groupId, shared = job.shared, note = job.note)
        } catch (e: BatchTooLarge) {
            outbox.drop(job.id)
            return fail(job.id, app.strings.render(Message("batchTooLarge", listOf(e.max.toString()))), retry = false)
        }
        val tooLarge = plan.tooLarge.map { i ->
            val f = job.files[i]
            applicationContext.getString(R.string.too_large, f.name ?: "?", fileSize(f.size), mb(me?.itemBytesLimit ?: 0))
        }
        // Only a free account has a way past the size limit; a paid plan is already at the highest one
        val canLift = me?.paid == false
        val unreadable = if (job.unreadable > 0) {
            listOf(applicationContext.resources.getQuantityString(R.plurals.unreadable, job.unreadable, job.unreadable))
        } else emptyList()
        if (plan.isEmpty) {
            outbox.drop(job.id)
            // Only files over the plan's limit: a free account is shown the way to send them
            val upgrade = if (tooLarge.isNotEmpty() && canLift) me?.upgradeUrl else null
            return fail(
                job.id, (unreadable + tooLarge).joinToString("\n").ifEmpty { applicationContext.getString(R.string.nothing_to_send) },
                retry = false, upgrade = upgrade, why = upgrade?.let { "file_size" },
                cards = cardsOf(0, unreadable, plan.tooLarge.map { job.files[it] }, me?.itemBytesLimit),
            )
        }

        var deduped = false
        var sentTo: Targets? = null      // who the service says the first item went to
        var shownAt = 0L
        // Bytes of each file handed to the network so far, for a percentage: one big file is a long wait with nothing to count
        val bytes = java.util.concurrent.ConcurrentHashMap<Int, Long>()
        plan.items.forEachIndexed { k, item -> if (item is Item.File && k in job.done) bytes[k] = job.files[item.index].size }
        val allBytes = plan.items.filterIsInstance<Item.File>().sumOf { job.files[it.index].size }
        // By itself, a small drop shows nothing until it has gone: with no answer from the service it would come and go every few minutes
        suspend fun show(shown: Int, percent: Int?, gap: Long) {
            // The system drops a package's notifications past a few a second; a fast batch needs no more
            val now = SystemClock.elapsedRealtime()
            if (now - shownAt >= gap && id !in away && (!auto || job.done.isNotEmpty() || job.files.sumOf { it.size } > QUIET_BYTES)) {
                shownAt = now
                runCatching { setForeground(foreground(job.id, shown, plan.items.size, percent)) }
            }
        }
        try {
            // A few at a time, started in order; the first failure stops new ones from starting (the ones on their way finish, so
            // what the service already took is written down). Each is recorded as it finishes, so a retry sends only what is left
            val sent = coroutineScope {
              val watch = launch {
                var last: Int? = null
                while (true) {
                    delay(500)
                    val percent = uploadPercent(bytes.values, allBytes)
                    if (percent == null || percent == last) continue
                    last = percent
                    percents.update { it + (job.id to percent) }
                    show(minOf(job.done.size + 1, plan.items.size), percent, 1_000)
                }
              }
              sendConcurrently<Answer>(
                count = plan.items.size, skip = job.done,
                onDone = { k, answer ->
                    deduped = deduped || answer.deduped
                    if (sentTo == null) sentTo = targetsIn(answer)
                    job = job.copy(
                        done = job.done + k, seqs = job.seqs + listOfNotNull(answer.seq),
                        seqAt = job.seqAt + listOfNotNull(answer.seq?.let { k to it }),
                    )
                    runCatching { outbox.save(job) }
                },
            ) { k ->
                val shown = minOf(job.done.size + 1, plan.items.size)
                setProgress(workDataOf(K to shown, N to plan.items.size))
                show(shown, percents.value[job.id], 500)
                when (val item = plan.items[k]) {
                    is Item.Text -> app.client.send(Requests.ingestText(item.kind, item.raw, item.meta, job.createdAt, job.to, once = "${job.id}-t"))
                    is Item.File -> {
                        val held = job.files[item.index]
                        val f = File(held.path)
                        app.client.send(
                            Requests.ingestFile(held.name, held.mime, item.group, item.from, job.to, once = "${job.id}-${item.index}", ask = if (job.shared) ASK_NONE else null, note = item.note, sum = contentSum(f)),
                            // Opened again for another try: counted from the start again
                            FileBody(f.length()) { bytes[k] = 0; Counted(f.inputStream()) { bytes.merge(k, it, Long::plus) }.toByteReadChannel() },
                        )
                    }
                }
              }.also { watch.cancel() }
            }
            sent.failure?.let { throw it }
        } catch (e: CancellationException) {
            // Only the person's own Cancel takes the copies away: nothing half-sent stays behind, and the card of an earlier try goes too.
            // A stop by the system (its time limit, its quota) leaves everything for the run that follows, which sends what is left
            if (Outbox.cancelledByPerson(stopReason)) {
                outbox.drop(job.id)
                notes.cancel(job.id)
                xyz.smart_kits.dropit.entry.Strip.calledOff(job.id)
                runCatching { app.letters.remove(setOf(job.id)); app.letters.release() }
            }
            throw e
        } catch (e: ApiError) {
            // The service answered: a connection is not what it waits for any more
            if (job.waiting) { job = job.copy(waiting = false); runCatching { outbox.save(job) } }
            if (e.failure == Failure.AUTH_LOST) app.store.forget(e.sentence().key)
            // The devices it was addressed to are not on the account any more: the default is everyone again (the person is told), and
            // what was held stays, so one tap sends it to everyone this time
            if (e.code == "TARGET_UNAVAILABLE") {
                app.peers.defaultGone()
                app.scope.launch { app.peers.refresh() }
                val reason = applicationContext.getString(R.string.target_gone)
                recordFailure(job, plan, reason, retry = false, target = true)
                return fail(job.id, reason, retry = false, target = true)
            }
            // The service says so itself when a paid plan would have let this through
            val upgrade = e.data["upgrade_url"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
            val why = e.data["why"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
            val reason = app.strings.render(e.sentence())
            recordFailure(job, plan, reason, retry = upgrade == null)
            return fail(
                job.id, reason, retry = upgrade == null, rejoin = e.failure == Failure.AUTH_LOST,
                upgrade = upgrade, why = why,
            )
        } catch (e: OfflineError) {
            if (keepsWaiting(job.createdAt, System.currentTimeMillis())) {
                // Said once; the tries after it are quiet until it has gone
                val first = !job.waiting
                job = job.copy(waiting = true)
                outbox.save(job)
                val said = applicationContext.getString(R.string.waits_for_net)
                recordFailure(job, plan, said, retry = true, waiting = true)
                if (auto) return Result.retry()
                outbox.later(job.id)
                xyz.smart_kits.dropit.entry.Strip.stopped(job.id, R.string.waits_title, said)
                if (first && !InApp.has(job.id) && !OnScreen.has(job.id)) notes.waiting(job.id, said)
                return Result.failure(workDataOf(ERROR to said, RETRY to true, WAITS to true))
            }
            if (job.waiting) { job = job.copy(waiting = false); outbox.save(job) }
            val reason = app.strings.render(e.sentence)
            recordFailure(job, plan, reason, retry = true)
            return fail(job.id, reason, retry = true)
        }

        val seqs = job.seqsInOrder
        val range = seqRange(seqs)
        val extra = buildList {
            if (plan.overCount.isNotEmpty()) add(applicationContext.getString(R.string.over_count, plan.overCount.size))
            addAll(unreadable)
            addAll(tooLarge)
        }
        val said = applicationContext.getString(if (deduped && seqs.size <= 1) R.string.sent_again else R.string.sent, range)
        // Its progress was swiped off: that it went is not news either; what did not go is
        val seen = extra.isEmpty() && (job.id in away || xyz.smart_kits.dropit.entry.Strip.showing(job.id))
        notes.sent(job.id, said, extra, quiet = OnScreen.has(job.id) || InApp.has(job.id) || seen)
        xyz.smart_kits.dropit.entry.Strip.sent(job.id, said, brief = !deduped)
        // It joins the app's list as a letter from this phone, before the held copies go
        runCatching {
            val text = plan.items.filterIsInstance<Item.Text>().firstOrNull()
            val sentAt = System.currentTimeMillis()
            // Who it went to: as the service says it (it leaves out devices that were not valid), else as asked
            val to = sentTo ?: Targets(job.to, job.toNames)
            app.letters.add(
                Letter(
                    id = job.id, mine = true, at = sentAt, seqs = seqs,
                    toIds = to.ids, toNames = to.names, until = keptUntil(app, sentAt),
                    kind = text?.kind, text = text?.raw, title = text?.meta?.title, note = job.note,
                    files = plan.items.filterIsInstance<Item.File>().map { f ->
                        val held = job.files[f.index]
                        LetterFile(held.name ?: "?", held.size, held.mime, thumb = app.letters.thumb(File(held.path), "${job.id}-${f.index}", held.mime))
                    },
                ),
            )
        }
        outbox.drop(job.id)
        // What went is one thing and what did not is another: the words of the first alone, and the second kept apart (shown in its own card)
        val cards = cardsOf(plan.overCount.size, unreadable, plan.tooLarge.map { job.files[it] }, me?.itemBytesLimit)
        return Result.success(
            workDataOf(
                SEQS to seqs.toLongArray(), DONE to said, PROBLEMS to extra.joinToString("\n"), BIG to (tooLarge.isNotEmpty() && canLift),
                CARD_NAMES to cards.map { it.first.orEmpty() }.toTypedArray(), CARD_WHYS to cards.map { it.second }.toTypedArray(),
            ),
        )
    }

    /**
     * What did not go, for the card at the bottom of the screen, in the order it is listed: the file's name (null where no file is meant) and why,
     * short, so that the name can be shortened on its own line and the reason never is
     */
    private fun cardsOf(overCount: Int, unreadable: List<String>, big: List<HeldFile>, limit: Long?): List<Pair<String?, String>> = buildList {
        if (overCount > 0) add(null to applicationContext.getString(R.string.over_count, overCount))
        for (u in unreadable) add(null to u)
        for (f in big) add((f.name ?: "?") to applicationContext.getString(R.string.card_why_big, mb(limit ?: 0), fileSize(f.size)))
    }

    private fun fail(jobId: String, reason: String, retry: Boolean, rejoin: Boolean = false, upgrade: String? = null, why: String? = null, target: Boolean = false, cards: List<Pair<String?, String>> = emptyList()): Result {
        // A limit that a paid plan lifts was just met: the pill at the top of the home screen may move for a day
        if (upgrade != null) runCatching { applicationContext.app.moments.markWall(System.currentTimeMillis()) }
        xyz.smart_kits.dropit.entry.Strip.stopped(jobId, R.string.send_failed, reason) { notes.next(jobId, retry, rejoin, upgrade, target, why) }
        if (InApp.has(jobId)) outbox.drop(jobId) else notes.failed(jobId, reason, retry, rejoin, upgrade, toAll = target, why = why)
        return Result.failure(workDataOf(ERROR to reason, RETRY to retry, UPGRADE to upgrade, WHY to (if (target) "target" else why), REJOIN to rejoin, CARD_NAMES to cards.map { it.first.orEmpty() }.toTypedArray(), CARD_WHYS to cards.map { it.second }.toTypedArray()))
    }

    /**
     * A drop that stopped part-way becomes a card in the list of what this phone sent, saying which files did not go and why. What was
     * held stays for the retry, which sends only what is left; when it is sent the card is replaced by the sent letter (same id).
     * A drop sent from dropit's own screen is not kept: the screen keeps what was written and says why there — unless it waits for a
     * connection ([waiting]), which is out of the person's hands like any other send.
     */
    private fun recordFailure(job: Job, plan: BatchPlan, reason: String, retry: Boolean, target: Boolean = false, waiting: Boolean = false) {
        if (InApp.has(job.id) && !waiting) return
        runCatching {
            val app = applicationContext.app
            val text = plan.items.withIndex().firstOrNull { it.value is Item.Text }
            val fileItems = plan.items.withIndex().filter { it.value is Item.File }
            app.letters.add(
                Letter(
                    id = job.id, mine = true, at = job.createdAt, seqs = job.seqsInOrder,
                    toIds = job.to, toNames = job.toNames,
                    kind = (text?.value as? Item.Text)?.kind, text = (text?.value as? Item.Text)?.raw, title = (text?.value as? Item.Text)?.meta?.title, note = job.note,
                    files = fileItems.map { (_, item) ->
                        val held = job.files[(item as Item.File).index]
                        LetterFile(held.name ?: "?", held.size, held.mime, thumb = app.letters.thumb(File(held.path), "${job.id}-${item.index}", held.mime))
                    },
                    failure = SendFailure(
                        reason = reason,
                        files = fileItems.mapIndexedNotNull { pos, (k, _) -> pos.takeIf { k !in job.done } },
                        words = text != null && text.index !in job.done,
                        retry = retry, target = target, waiting = waiting,
                    ),
                ),
            )
        }
    }

    /** When the service stops keeping what was just sent */
    private suspend fun keptUntil(app: App, from: Long): Long = from + app.retentionMs()

    companion object {
        const val JOB = "job"
        const val ERROR = "error"
        const val RETRY = "retry"
        const val UPGRADE = "upgrade"
        const val WHY = "why"
        const val REJOIN = "rejoin"
        const val SEQS = "seqs"
        const val DONE = "done"
        const val PROBLEMS = "problems"
        const val BIG = "big"
        /** What did not go, for the card: file names (empty where there is none) and the short reasons, side by side */
        const val CARD_NAMES = "card_names"
        const val CARD_WHYS = "card_whys"
        const val K = "k"
        const val N = "n"
        const val TAG = "send"
        /** This run was started by a connection coming back */
        const val AUTO = "auto"
        /** It found no connection and will go by itself */
        const val WAITS = "waits"
        private const val QUIET_BYTES = 5L shl 20
        private val sending = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        fun isSending(id: String) = id in sending
        fun busy() = sending.isNotEmpty()
        private val underway = MutableStateFlow(0)
        private val percents = MutableStateFlow(emptyMap<String, Int>())
        /** How far each drop on its way has got, in percent of its bytes; one without files, or done in a moment, is not here */
        val uploaded: StateFlow<Map<String, Int>> get() = percents
        /** How many drops the person started are on their way. Not the ones that wait for a connection: those are tried again quietly */
        val going: StateFlow<Int> get() = underway
        /** Drops whose progress note the person swiped off: it is not put up again for this run */
        private val away = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        fun putAway(id: String) { if (id in sending) away.add(id) }
    }
}

/** Says how many bytes were read from it, as they are read */
private class Counted(from: java.io.InputStream, private val read: (Long) -> Unit) : java.io.FilterInputStream(from) {
    override fun read(): Int = super.read().also { if (it >= 0) read(1L) }
    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) read(it.toLong()) }
}
