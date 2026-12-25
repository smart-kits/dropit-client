package xyz.smart_kits.dropit.receive

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import xyz.smart_kits.dropit.App
import xyz.smart_kits.dropit.R
import xyz.smart_kits.dropit.app
import xyz.smart_kits.dropit.shared.LOCKED_NOTICE
import xyz.smart_kits.dropit.shared.Notice
import xyz.smart_kits.dropit.shared.NoticeAction
import xyz.smart_kits.dropit.shared.canOpenLink
import xyz.smart_kits.dropit.ui.MainActivity
import xyz.smart_kits.dropit.ui.copy

/**
 * What arrived, drawn as notifications. On the lock screen all it says is "dropit · something new"; the
 * content shows once the phone is unlocked. What each one does is decided by the shared `noticeFor`.
 */
class Arrivals(private val context: Context) {
    private val nm = NotificationManagerCompat.from(context)

    val allowed: Boolean
        get() = nm.areNotificationsEnabled() && (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    @SuppressLint("MissingPermission")
    fun show(notice: Notice) {
        if (!allowed) return
        val words = context.app.strings
        // Which device it came from, as the list in the app says it, and that an AI wrote it: as the title where the content has none of its own
        val letter = context.app.letters.all.value.firstOrNull { it.id == notice.id }
        val device = letter?.by?.let { by -> context.app.peers.state.value.peers?.firstOrNull { it.id == by }?.name }
        val sender = listOfNotNull(device, "AI".takeIf { letter?.ai == true }).joinToString(" · ").ifEmpty { null }
        val own = notice.title ?: notice.summary?.let(words::render)
        val title = own ?: sender ?: context.getString(R.string.app_name)
        val body = notice.body ?: notice.from?.let(words::render) ?: sender?.takeIf { own != null }
        val text = listOfNotNull(body, notice.from?.takeIf { notice.body != null }?.let(words::render)).joinToString("\n").ifEmpty { null }
        val id = notice.id.hashCode()
        val b = NotificationCompat.Builder(context, App.CHANNEL_RECEIVE)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(title)
            .setContentText(text?.lineSequence()?.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, App.CHANNEL_RECEIVE)
                    .setSmallIcon(R.drawable.ic_tile)
                    .setContentTitle(words.render(LOCKED_NOTICE))
                    .build(),
            )
        // The first action is also what a tap does; with none, a tap opens dropit
        val first = notice.actions.firstOrNull()
        b.setContentIntent(if (notice.opensApp || first == null) openApp() else tapFor(first, notice))
        for (a in notice.actions) b.addAction(0, label(a), tapFor(a, notice))
        nm.notify(id, b.build())
    }

    private fun label(a: NoticeAction) = context.getString(when (a) {
        NoticeAction.COPY -> R.string.copy
        NoticeAction.OPEN -> R.string.open
        NoticeAction.SHARE -> R.string.share
        NoticeAction.DOWNLOAD -> R.string.dl_download
    })

    private fun letterText(notice: Notice): String? = context.app.letters.all.value.firstOrNull { it.id == notice.id }?.text

    private fun tapFor(a: NoticeAction, notice: Notice): PendingIntent {
        val text = letterText(notice)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val code = (notice.id + a.name).hashCode()
        return when {
            // The text itself does not ride in the intent: a long one (up to a megabyte) is over what a PendingIntent can carry, and
            // the notification would not even be posted. The receiver finds it by the letter's id.
            a == NoticeAction.COPY && text != null -> PendingIntent.getBroadcast(
                context, code, Intent(context, ReceiveActions::class.java).setAction(ReceiveActions.COPY).putExtra(ReceiveActions.LETTER, notice.id).putExtra(ReceiveActions.NOTE, notice.id.hashCode()), flags)
            // One file: saved from here, without opening dropit; the result is shown in this notification's place (see DownloadWorker)
            a == NoticeAction.DOWNLOAD -> PendingIntent.getBroadcast(
                context, code, Intent(context, ReceiveActions::class.java).setAction(ReceiveActions.DOWNLOAD).putExtra(ReceiveActions.LETTER, notice.id).putExtra(ReceiveActions.NOTE, notice.id.hashCode()), flags)
            // Only an http(s) address is opened from here, whatever the sender called it: anything else opens the app instead
            a == NoticeAction.OPEN && text != null && text.length <= SHORT_TEXT && canOpenLink(text) -> PendingIntent.getActivity(
                context, code, Intent(Intent.ACTION_VIEW, Uri.parse(text.trim())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
            a == NoticeAction.SHARE && text != null && text.length <= SHORT_TEXT -> PendingIntent.getActivity(
                context, code,
                Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
            else -> openApp()
        }
    }

    /** Is this letter's notice still there? */
    fun showing(letterId: String): Boolean = runCatching {
        context.getSystemService(android.app.NotificationManager::class.java).activeNotifications.any { it.id == letterId.hashCode() && it.tag == null }
    }.getOrDefault(false)

    /** How far a download is, in the place of the notice it was started from; [downloadResult] takes its place. Gone by itself if the download is cut off */
    @SuppressLint("MissingPermission")
    fun downloadProgress(letterId: String, name: String, percent: Int) {
        if (!allowed) return
        nm.notify(
            letterId.hashCode(),
            NotificationCompat.Builder(context, App.CHANNEL_RECEIVE)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle(context.getString(R.string.dl_saving, name))
                .setProgress(100, percent, false)
                .setContentIntent(openApp())
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setTimeoutAfter(120_000)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(
                    NotificationCompat.Builder(context, App.CHANNEL_RECEIVE).setSmallIcon(R.drawable.ic_tile).setContentTitle(context.app.strings.render(LOCKED_NOTICE)).build(),
                )
                .build(),
        )
    }

    /**
     * A line about a download in the place of the notice it came from: saved (a tap opens the file), or why it was not. [savedUri] is
     * where the file is on the phone; without it a tap opens dropit.
     */
    @SuppressLint("MissingPermission")
    fun downloadResult(letterId: String, text: String, savedUri: String? = null, mime: String? = null) {
        if (!allowed) return
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val tap = if (savedUri != null) PendingIntent.getActivity(
            context, letterId.hashCode(),
            Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(savedUri), mime ?: "*/*").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION), flags,
        ) else openApp()
        nm.notify(
            letterId.hashCode(),
            NotificationCompat.Builder(context, App.CHANNEL_RECEIVE)
                .setSmallIcon(R.drawable.ic_tile)
                .setContentTitle(text)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(
                    NotificationCompat.Builder(context, App.CHANNEL_RECEIVE).setSmallIcon(R.drawable.ic_tile).setContentTitle(context.app.strings.render(LOCKED_NOTICE)).build(),
                )
                .build(),
        )
    }

    private fun openApp() = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** Copy from a notification: writing the clipboard is allowed in the background, no window needed */
/** Longer than this is not put in an intent for the system to carry (sharing it, opening it): the notification just opens the app */
private const val SHORT_TEXT = 50_000

class ReceiveActions : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == DOWNLOAD) {
            intent.getStringExtra(LETTER)?.let { DownloadWorker.enqueue(context, it) }
            return
        }
        if (intent.action != COPY) return
        val text = context.app.letters.all.value.firstOrNull { it.id == intent.getStringExtra(LETTER) }?.text ?: return
        // Too long for the clipboard (the system refuses it): the notification stays, and says to copy it in the app
        if (!context.copy(text)) {
            Toast.makeText(context, R.string.copy_too_long, Toast.LENGTH_LONG).show()
            return
        }
        NotificationManagerCompat.from(context).cancel(intent.getIntExtra(NOTE, 0))
        Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val COPY = "xyz.smart_kits.dropit.COPY"
        const val DOWNLOAD = "xyz.smart_kits.dropit.DOWNLOAD"
        const val LETTER = "letter"
        const val NOTE = "note"
    }
}
