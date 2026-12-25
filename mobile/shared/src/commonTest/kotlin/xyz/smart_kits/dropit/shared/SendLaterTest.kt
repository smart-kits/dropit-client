package xyz.smart_kits.dropit.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.jsonPrimitive

class SendLaterTest {
    private val now = 1_800_000_000_000L

    @Test fun `SL-1 a drop waits three days for a connection and no longer`() {
        assertTrue(keepsWaiting(now, now))
        assertTrue(keepsWaiting(now - 2 * 86_400_000L, now))
        assertFalse(keepsWaiting(now - SEND_WAIT_MS, now))
    }

    @Test fun `SL-2 only a drop whose card is still there goes by itself`() {
        assertEquals(LaterStep.GO, laterStep(waiting = true, inList = true, undoOpen = false))
        // Cancelled, or the phone left the account: nothing goes out
        assertEquals(LaterStep.DROP, laterStep(waiting = true, inList = false, undoOpen = false))
        // Cleared a second ago: it may still be put back
        assertEquals(LaterStep.HOLD, laterStep(waiting = true, inList = false, undoOpen = true))
    }

    @Test fun `SL-2b a drop that waited past its days does not go by itself`() {
        assertEquals(LaterStep.EXPIRED, laterStep(waiting = true, inList = true, undoOpen = false, inTime = false))
        assertEquals(LaterStep.DROP, laterStep(waiting = true, inList = false, undoOpen = false, inTime = false))
    }

    @Test fun `SL-2c a join is the same account only when both ends say so`() {
        assertEquals(true, sameAccount(true, "u_a", "u_a"))
        assertEquals(false, sameAccount(true, "u_a", "u_b"))
        assertEquals(false, sameAccount(false, "u_a", "u_a"))
        assertEquals(null, sameAccount(true, null, "u_a"))
        assertEquals(null, sameAccount(true, "u_a", null))
    }

    @Test fun `SL-3 a drop that stopped for another reason is not sent by itself`() {
        for (inList in listOf(true, false)) for (undo in listOf(true, false)) assertEquals(LaterStep.NOTHING, laterStep(false, inList, undo))
    }

    @Test fun `SL-4 the card of a waiting drop offers sending now and not sending at all`() {
        val l = Letter(id = "j", mine = true, at = now, kind = "text", text = "hi", failure = SendFailure("waits", words = true, waiting = true))
        assertEquals(LetterOffer(Act.RETRY_SEND), l.primary(now))
        assertEquals(listOf(Act.RETRY_SEND, Act.COPY, Act.SHARE, Act.CANCEL_SEND), l.menu(now).map { it.act })
    }

    @Test fun `SL-5 words carry the send's own number when it is given`() {
        assertEquals("j-t", Requests.ingestText("text", "hi", null, 5, once = "j-t").body!!["once"]!!.jsonPrimitive.content)
        assertFalse("once" in Requests.ingestText("text", "hi", null, 5).body!!)
    }
}
