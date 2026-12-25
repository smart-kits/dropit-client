package xyz.smart_kits.dropit.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/** When the send block moves under the writing */
class ComposeRowTest {
    private val phone = 180f      // the column beside the block on a phone held upright
    private val across = 560f     // the same phone on its side

    @Test fun `what the box shows at its usual height stays beside the block`() {
        for (lines in 0..LINES_BESIDE) assertFalse(blockUnder(phone, 40) { lines })
    }

    @Test fun `one line more and the block goes under`() = assertTrue(blockUnder(phone, 60) { LINES_BESIDE + 1 })

    @Test fun `a wide column keeps the block beside it, so on its side the button stays above the keyboard`() {
        assertFalse(blockUnder(across, 5_000) { 40 })
    }

    @Test fun `a very long text is not laid out to be counted`() = assertTrue(blockUnder(phone, 1_000_000) { fail("counted") })
}
