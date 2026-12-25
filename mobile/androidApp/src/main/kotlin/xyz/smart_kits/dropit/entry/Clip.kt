package xyz.smart_kits.dropit.entry

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import xyz.smart_kits.dropit.R
import xyz.smart_kits.dropit.app
import xyz.smart_kits.dropit.shared.ClipStep
import xyz.smart_kits.dropit.shared.clipStep
import xyz.smart_kits.dropit.shared.intakeUriOk
import xyz.smart_kits.dropit.ui.isSensitive
import xyz.smart_kits.dropit.work.Inbound

/**
 * What is on the clipboard, to be sent: a picture as the picture, anything else as text; empty when there is nothing. Null when the app that
 * put it there marked it sensitive (a password, a code): it is not sent without the person's own hand, and that is said here.
 * Only readable by an app that has the focus (Android 10+): called from a window that does.
 */
fun Context.clipToSend(): Inbound? {
    val clip = getSystemService(ClipboardManager::class.java).primaryClip
    val item = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
    // What kind it is comes from the clip itself, not from asking the app that put it there (which could take as long as it likes)
    val isText = clip?.description?.let { d -> (0 until d.mimeTypeCount).any { d.getMimeType(it).startsWith("text/") } } == true
    // Only an address served by another app is read ([Outbox] checks it again): a `file` address on the clipboard is not followed,
    // and is not sent as words either, whatever coerceToText would make of it
    val uri = item?.uri?.takeIf { !isText }
    val allowed = uri != null && intakeUriOk(uri.scheme, uri.authority, packageName)
    val sensitive = clip?.description?.isSensitive() == true
    val words = if (uri != null) null else item?.coerceToText(this)?.toString()
    // Sent from here: opening dropit afterwards does not offer it again (a sensitive one is not sent, so it still is offered, hidden)
    if (!sensitive) clip?.description?.timestamp?.let { app.store.clipSeen = maxOf(app.store.clipSeen, it) }
    return when (clipStep(hasContent = allowed || !words.isNullOrBlank(), sensitive = sensitive)) {
        ClipStep.SENSITIVE -> { Toast.makeText(this, R.string.clipboard_sensitive, Toast.LENGTH_LONG).show(); null }
        else -> if (allowed) Inbound(streams = listOf(uri!!.toString())) else Inbound(text = words)
    }
}
