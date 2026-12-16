package xyz.smart_kits.dropit.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class AutoSaveTest {
    private fun letter(id: String, at: Long, vararg files: LetterFile, mine: Boolean = false) = Letter(id = id, mine = mine, at = at, files = files.toList())
    private fun file(seq: Long?, size: Long = 1000, saved: String? = null, expires: Long? = 10_000) = LetterFile("f$seq", size, "image/png", seq, saved, expires = expires)
    private fun pick(vararg letters: Letter) = autoSaveable(letters.toList(), since = 100, now = 5_000).map { it.second.seq }

    @Test fun `what came in after it was on is saved oldest first`() =
        assertEquals(listOf<Long?>(1, 2, 3), pick(letter("b", 300, file(3)), letter("a", 200, file(1), file(2))))

    @Test fun `what was already in the list is not fetched`() = assertEquals(emptyList(), pick(letter("a", 99, file(1))))

    @Test fun `a file over the limit waits for a tap`() =
        assertEquals(listOf<Long?>(1), pick(letter("a", 200, file(1, AUTO_SAVE_MAX), file(2, AUTO_SAVE_MAX + 1))))

    @Test fun `saved expired and sent from here are left alone`() =
        assertEquals(emptyList(), pick(letter("a", 200, file(1, saved = "content://x"), file(2, expires = 4_000), file(null)), letter("m", 200, file(3), mine = true)))
}
