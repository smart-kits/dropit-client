package xyz.smart_kits.dropit.entry

import android.app.Notification
import android.app.Service
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import xyz.smart_kits.dropit.App
import xyz.smart_kits.dropit.R
import xyz.smart_kits.dropit.app
import xyz.smart_kits.dropit.work.Inbound
import xyz.smart_kits.dropit.work.Notes
import xyz.smart_kits.dropit.work.Outbox
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Takes in what another app handed over, so that dropit's own (invisible) screen can close at once: a screen of ours on top, even one
 * that draws nothing, makes the system pause the app under it, and a video there stops for as long as the copying takes.
 *
 * The permission to read the other app's files ends with that screen. It is handed on to this service with the intent that starts it, and
 * holds until the service stops; the service stops once everything is copied and the send is in the system's hands. If the process is
 * ended before that, the system starts the service again with the same intent.
 */
class IntakeService : Service() {
    private val work = Executors.newCachedThreadPool { r -> Thread(r, "dropit-intake") }
    private var active = 0
    private var last = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        last = startId
        val on = runCatching {
            ServiceCompat.startForeground(this, NOTE, note(), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        }.isSuccess
        if (!on) android.util.Log.i("dropit", "intake without a foreground notice")     // started again by the system from behind: it copies all the same
        val id = intent?.getStringExtra(JOB)
        if (id == null) { stopIfDone(); return START_NOT_STICKY }
        val inbound = given.remove(id) ?: Inbound(
            text = intent.getStringExtra(TEXT), title = intent.getStringExtra(TITLE),
            streams = IntentCompat.getParcelableArrayListExtra(intent, STREAMS, Uri::class.java).orEmpty().map(Uri::toString),
        )
        active++
        work.execute {
            try {
                val outbox = Outbox(this)
                // Started again after everything was copied: only the send is left to hand over
                if (outbox.load(id) == null) outbox.hold(inbound, id = id, shared = true)
                // Copied while the person may still write a note beside it. After the process was ended there is no wait left: it goes
                sendHeld(outbox, id)
            } catch (e: Exception) {
                android.util.Log.w("dropit", "intake", e)
                Notes(this).failed(id, getString(R.string.intake_failed), retry = false)
            } finally {
                mainExecutor().execute { active--; stopIfDone() }
            }
        }
        return START_REDELIVER_INTENT
    }

    private fun mainExecutor() = ContextCompat.getMainExecutor(this)

    private fun stopIfDone() { if (active == 0) { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf(last) } }

    // The day's allowance for this kind of service is used up (Android 15): what is copied by now goes on; the rest is said to have failed
    override fun onTimeout(startId: Int, fgsType: Int) { stopSelf() }

    override fun onDestroy() { work.shutdown(); super.onDestroy() }

    /** Only seen when copying takes long: the system waits ten seconds before showing it */
    private fun note(): Notification = NotificationCompat.Builder(this, App.CHANNEL_SEND)
        .setSmallIcon(R.drawable.ic_tile)
        .setContentTitle(getString(R.string.intake_copying))
        .setProgress(0, 0, true)
        .setSilent(true).setOngoing(true)
        .build()

    companion object {
        private const val JOB = "job"
        private const val TEXT = "text"
        private const val TITLE = "title"
        private const val STREAMS = "streams"
        private val NOTE = "intake".hashCode()
        /** Longer words than this stay out of the intent (what the system carries is limited); they are only lost if the process ends in between */
        private const val TEXT_MAX = 100_000

        private val given = ConcurrentHashMap<String, Inbound>()

        /** Only the rest: it is copied already, and waits to go. False when the system will not */
        fun resume(context: Context, id: String): Boolean = runCatching {
            ContextCompat.startForegroundService(context, Intent(context, IntakeService::class.java).putExtra(JOB, id))
        }.isSuccess

        /** Hand it over. The drop's id; null when the system will not (then whoever has it copies it itself, with its screen still open) */
        fun take(context: Context, inbound: Inbound): String? {
            val id = UUID.randomUUID().toString()
            val uris = inbound.streams.map(Uri::parse)
            val i = Intent(context, IntakeService::class.java).putExtra(JOB, id).putExtra(TITLE, inbound.title)
                .putExtra(TEXT, inbound.text?.takeIf { it.length <= TEXT_MAX })
            if (uris.isNotEmpty()) {
                i.putParcelableArrayListExtra(STREAMS, ArrayList(uris))
                i.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            given[id] = inbound
            context.openHold(id)
            return try {
                ContextCompat.startForegroundService(context, i)
                id
            } catch (e: Exception) {
                // Refused: a file whose provider lets no one hand the permission on, or a service that may not start now
                given.remove(id)
                Hold.forget(id)
                android.util.Log.i("dropit", "intake in the screen: ${e::class.simpleName}")
                null
            }
        }
    }
}
