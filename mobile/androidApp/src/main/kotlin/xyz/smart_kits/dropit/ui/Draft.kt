package xyz.smart_kits.dropit.ui

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList

internal data class Picked(val uri: Uri, val name: String, val size: Long?)

/** What is attached outlives the screen being made again: the phone may close dropit to give the camera app its memory */
private val PickedSaver = listSaver<SnapshotStateList<Picked>, String>(
    save = { list -> list.flatMap { listOf(it.uri.toString(), it.name, it.size?.toString().orEmpty()) } },
    restore = { flat -> flat.chunked(3).map { (uri, name, size) -> Picked(Uri.parse(uri), name, size.toLongOrNull()) }.toMutableStateList() },
)

/**
 * What is being written on the home screen and not sent yet. Held above the screens, so it is still there after another screen was
 * looked at — and after this phone was found to be removed from the account and joined again.
 */
class Draft internal constructor(val text: TextFieldState, internal val files: SnapshotStateList<Picked>) {
    val isEmpty: Boolean get() = text.text.isBlank() && files.isEmpty()

    /** Photos taken for it go with it */
    fun clear(ctx: Context) {
        text.clearText()
        files.forEach { Shots.drop(ctx, it.uri) }
        files.clear()
    }
}

@Composable
internal fun rememberDraft(): Draft {
    val text = rememberTextFieldState()
    val files = rememberSaveable(saver = PickedSaver) { mutableStateListOf<Picked>() }
    return remember(text, files) { Draft(text, files) }
}
