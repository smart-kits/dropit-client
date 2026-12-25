package xyz.smart_kits.dropit.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The note written while something is being sent */
class NoteTest {
    @Test fun `the note used last comes first and is kept once`() {
        assertEquals(listOf("b", "a"), rememberNote(listOf("a", "b"), "  b "))
        assertEquals(listOf("a"), rememberNote(listOf("a"), "  "))
        assertEquals(NOTES_KEPT, (1..9).fold(emptyList<String>()) { l, n -> rememberNote(l, "$n") }.size)
    }

    @Test fun `nothing written is no note and a long one is refused, counted in bytes`() {
        assertNull(noteToSend(null))
        assertNull(noteToSend(" \n"))
        assertEquals("a\nb", noteToSend(" a\r\nb "))
        assertTrue(noteTooLong("字".repeat(400)) && !noteTooLong("字".repeat(300)))
        assertNull(noteToSend("字".repeat(400)))
    }

    @Test fun `the note goes once, in the same send, with the first item`() {
        val shared = planBatch("https://a.com/p", listOf(FileInfo("a.png", "image/png", 9)), shared = true, note = "  list the steps ")
        assertEquals(ASK_NONE, (shared.items[0] as Item.Text).meta?.ask)
        assertEquals("list the steps", (shared.items[0] as Item.Text).meta?.note)
        assertNull((shared.items[1] as Item.File).note)
        val files = planBatch(null, listOf(FileInfo("a.png", "image/png", 9), FileInfo("b.png", "image/png", 9)), note = "table")
        assertEquals(listOf("table", null), files.items.map { (it as Item.File).note })
        assertNull((planBatch("write me a plan", emptyList()).items[0] as Item.Text).meta?.ask, "typed into dropit: the person's own words")
        assertTrue(Requests.ingestText("text", "x", (shared.items[0] as Item.Text).meta, 1).body!!.toString().contains("\"ask\":\"none\",\"note\":\"list the steps\""))
    }

    @Test fun `the note beside a file is not in the address`() {
        val file = Requests.ingestFile("a.png", "image/png", null, null, ask = ASK_NONE, note = "整理 a")
        assertTrue("ask=none" in file.target && "note" !in file.target)
        assertEquals(listOf("x-dropit-note" to "%E6%95%B4%E7%90%86%20a"), file.headers)
        assertTrue(Requests.ingestFile("a.png", "image/png", null, null).headers.isEmpty())
        assertFalse("ask=" in Requests.ingestFile("a.png", "image/png", null, null).target)
    }
}
