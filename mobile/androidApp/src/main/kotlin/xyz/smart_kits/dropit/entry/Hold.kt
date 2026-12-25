package xyz.smart_kits.dropit.entry

import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap

/**
 * The moment between sharing something and it going out: time to write a note beside it. Only the send waits here, on a thread of its
 * own; nothing on screen does. It always ends in the send, and by itself, so what shows it (a strip, a notification) can fail or be ended
 * without anything being lost. While the person writes it stays open, but not for ever: then it goes without a note.
 */
class HoldGate(private val ms: Long, private val now: () -> Long = SystemClock::elapsedRealtime) {
    private val lock = Object()
    private var until = now() + ms
    private var over = false
    private var note: String? = null
    /** Written, then put away without sending: it goes along when the wait is over */
    private var kept: String? = null

    /** Whether it is over; the clock running out is an end like the others, and the first end stays */
    private fun over(): Boolean {
        if (!over && now() >= until) { over = true; note = kept }
        return over
    }

    private fun change(f: () -> Unit): Boolean = synchronized(lock) {
        if (over()) false else { f(); lock.notifyAll(); true }
    }

    /** The person began to write. False: too late, it is going already */
    fun write() = change { until = now() + WRITING_MS; kept = null }
    /** They put the writing away: the wait starts again, with what was written by then */
    fun rest(note: String? = null) = change { until = now() + ms; kept = note }
    fun go(words: String?) = change { over = true; note = words ?: kept }

    /** Blocks until it is over: what was written beside it, or null */
    fun await(): String? = synchronized(lock) {
        while (!over()) lock.wait((until - now()).coerceAtLeast(1))
        note
    }

    private companion object { const val WRITING_MS = 10 * 60_000L }
}

/** The waits going on, by drop. One that is not here (never opened, or over) is over: whatever is asked of it answers false */
object Hold {
    private val gates = ConcurrentHashMap<String, HoldGate>()

    fun open(jobId: String, ms: Long) { gates[jobId] = HoldGate(ms) }
    fun write(jobId: String) = gates[jobId]?.write() == true
    fun rest(jobId: String, note: String? = null) = gates[jobId]?.rest(note) == true
    fun go(jobId: String, note: String? = null) = gates[jobId]?.go(note) == true
    /** Never began: whoever was to copy it could not */
    fun forget(jobId: String) { gates.remove(jobId) }

    fun await(jobId: String): String? {
        val gate = gates[jobId] ?: return null
        return gate.await().also { gates.remove(jobId) }
    }
}
