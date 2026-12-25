package xyz.smart_kits.dropit.entry

import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HoldTest {
    private var clock = 0L
    private fun gate(ms: Long = 2_000) = HoldGate(ms) { clock }

    @Test fun `left alone it goes, without a note`() {
        val g = gate()
        clock = 2_000
        assertNull(g.await())
        assertFalse(g.write(), "too late to write")
        assertFalse(g.go("late"), "too late to add to it")
        assertNull(g.await(), "the first end stays")
    }

    @Test fun `writing stops the clock and the note goes with it`() {
        val g = gate()
        clock = 1_999
        assertTrue(g.write())
        clock = 60_000
        assertTrue(g.go("list the steps"))
        assertEquals("list the steps", g.await())
        assertFalse(g.go("again"))
    }

    @Test fun `writing given up starts the wait again`() {
        val g = gate()
        assertTrue(g.write())
        clock = 30_000
        assertTrue(g.rest())
        clock = 31_999
        assertTrue(g.write(), "still waiting")
        assertTrue(g.rest())
        clock = 33_999
        assertNull(g.await())
        assertFalse(g.write(), "gone two seconds later")
    }

    @Test fun `what was written goes along when the writing is put away`() {
        val left = gate()
        left.write()
        assertTrue(left.rest("list the steps"))
        clock = 2_000
        assertEquals("list the steps", left.await(), "left alone")
        val pushed = gate()
        pushed.write(); pushed.rest("list the steps"); pushed.go(null)
        assertEquals("list the steps", pushed.await(), "sent at once")
        val cleared = gate()
        cleared.write(); cleared.rest("list the steps"); cleared.write(); cleared.go(null)
        assertNull(cleared.await(), "opened again and emptied")
    }

    @Test fun `writing left for good does not hold it for ever`() {
        val g = gate()
        g.write()
        clock = 10 * 60_000L
        assertNull(g.await())
    }

    @Test fun `whoever waits is woken by the note, not by the clock`() {
        val g = HoldGate(60_000) { System.nanoTime() / 1_000_000 }
        var end: String? = null
        val t = thread { end = g.await() }
        Thread.sleep(50)
        g.go("now")
        t.join(2_000)
        assertEquals("now", end)
    }
}
