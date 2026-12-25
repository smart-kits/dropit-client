package xyz.smart_kits.dropit.shared

// The note written beside something while it is being sent: it travels in the same send (`meta.note`), with the first item of a batch,
// and shows on it everywhere. Also how long something shared stays before it goes, which is the time there is to write one.

/** Shared from another app: its words are that app's, not the person's own (`meta.ask`) */
const val ASK_NONE = "none"

/** The most that can be written beside something shared (UTF-8 bytes), as the service counts it: it travels in the item's own `meta` */
const val NOTE_MAX = 1000

/** What was written beside something, as it is sent; null when nothing was. Null too when it is longer than the service takes: see [noteTooLong] */
fun noteToSend(written: String?): String? = written?.replace("\r\n", "\n")?.trim()?.takeIf { it.isNotEmpty() && !noteTooLong(it) }

fun noteTooLong(written: String): Boolean = written.trim().encodeToByteArray().size > NOTE_MAX

/** For how long something shared stays before it goes, in seconds: time to write a note beside it. The first is the default */
val HOLD_CHOICES = listOf(2, 3, 5, 10)

/** How many notes written before are kept, to be used again with one tap */
const val NOTES_KEPT = 5

/** The notes written before, newest first, without repeats */
fun rememberNote(kept: List<String>, note: String): List<String> {
    val w = note.trim()
    if (w.isEmpty()) return kept
    return (listOf(w) + kept.filter { it != w }).take(NOTES_KEPT)
}
