package xyz.smart_kits.dropit.entry

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import xyz.smart_kits.dropit.BuildConfig
import xyz.smart_kits.dropit.R
import xyz.smart_kits.dropit.app
import xyz.smart_kits.dropit.ui.MainActivity
import kotlin.math.abs

/**
 * The floating button — off unless the person turns it on, and only in builds that have it ([Overlay.available]; the
 * store build has neither the permission nor this window). One tap sends the clipboard, the same as the tile, without any screen of ours
 * coming up: the button takes the focus for the moment it needs to read the clipboard, and gives it back. It is a foreground service, so
 * the system does not take it away with the rest of the app.
 *
 * Tried on one phone (a Galaxy S22 with Android 16): the clipboard reads from here, and a video underneath goes on playing. What other
 * makers' own "floating windows" switch does is not known.
 */
object Overlay {
    enum class State {
        /** This build does not have it */
        UNAVAILABLE,
        OFF,
        /** Switched on, but the person has not allowed drawing over other apps: [permissionIntent] leads to where to do that */
        NEEDS_PERMISSION,
        ON,
    }

    val available: Boolean get() = BuildConfig.OVERLAY

    fun canDraw(context: Context): Boolean = available && Settings.canDrawOverlays(context)

    /**
     * The system page where this app is allowed to draw over others (some makers send it to a page of their own). To be opened from a screen of
     * ours and not as a task of its own: with the phone's Settings open already, that only brings up whatever page of it was left there
     */
    fun permissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))

    fun state(context: Context): State = when {
        !available -> State.UNAVAILABLE
        !context.app.store.overlayBall -> State.OFF
        !Settings.canDrawOverlays(context) -> State.NEEDS_PERMISSION
        else -> State.ON
    }

    /** The switch: remembers the choice, shows or removes the button, and says where that left things (NEEDS_PERMISSION: send the person to [permissionIntent]) */
    fun setEnabled(context: Context, on: Boolean): State {
        if (!available) return State.UNAVAILABLE
        context.app.store.overlayBall = on
        if (on && canDraw(context)) show(context) else hide(context)
        return state(context)
    }

    /** At the app's start, and when coming back from the permission page: the button is there when it is switched on and allowed */
    fun resume(context: Context) {
        if (available && context.app.store.overlayBall && canDraw(context)) show(context)
    }

    // May be refused from the background (then it waits for the app to be opened)
    private fun show(context: Context) { runCatching { ContextCompat.startForegroundService(context, Intent(context, OverlayBall::class.java)) } }
    private fun hide(context: Context) { runCatching { context.stopService(Intent(context, OverlayBall::class.java)) } }
}

/** The window itself: a small round button the finger can drag, over other apps */
class OverlayBall : Service() {
    private var ball: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Asked for as a foreground service, so it says so first, whatever comes after
        val on = runCatching { ServiceCompat.startForeground(this, NOTE, note(), if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0) }
        if (on.isFailure) android.util.Log.w("dropit", "the button is not a foreground service: ${on.exceptionOrNull()?.javaClass?.simpleName}")
        if (!Overlay.canDraw(this) || !app.store.overlayBall) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (ball == null) ball = draw()
        return START_STICKY
    }

    override fun onDestroy() {
        ball?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        ball = null
        super.onDestroy()
    }

    /** The notice the system asks for: the quietest there is. A tap opens dropit, where the button is switched off */
    private fun note(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.set_ball), NotificationManager.IMPORTANCE_MIN).apply { setSound(null, null); enableVibration(false); setShowBadge(false) },
        )
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_tile).setContentTitle(getString(R.string.ball_on))
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true).setSilent(true).setShowWhen(false).setPriority(NotificationCompat.PRIORITY_MIN).setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .build()
    }

    private val main = Handler(Looper.getMainLooper())
    /** Waiting for the focus that reading the clipboard takes */
    private var reading = false

    private fun focusable(v: View, params: WindowManager.LayoutParams, on: Boolean) {
        val f = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        params.flags = if (on) params.flags and f.inv() else params.flags or f
        runCatching { getSystemService(WindowManager::class.java).updateViewLayout(v, params) }
    }

    /** The way with a screen of ours: for a phone that freezes apps that are not on screen, not joined yet, or when the focus does not come */
    private fun byScreen() = startActivity(Intent(this, ClipboardActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    private fun tapped(v: View, params: WindowManager.LayoutParams) {
        app.warm()
        if (app.cardNeeded || !app.account.signedIn) return byScreen()
        if (reading) return
        reading = true
        focusable(v, params, true)
        main.postDelayed({ if (reading) { reading = false; focusable(v, params, false); byScreen() } }, 700)
    }

    private fun focused(v: View, params: WindowManager.LayoutParams) {
        if (!reading) return
        reading = false
        val inbound = clipToSend()
        focusable(v, params, false)
        when {
            inbound == null -> {}
            inbound.isEmpty -> Toast.makeText(this, R.string.clipboard_empty, Toast.LENGTH_LONG).show()
            !handOver(inbound) -> byScreen()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun draw(): View? {
        val dp = resources.displayMetrics.density
        val size = (48 * dp).toInt()
        lateinit var params: WindowManager.LayoutParams
        val view = object : ImageView(this) {
            override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) focused(this, params) }
        }.apply {
            setImageResource(R.drawable.ic_tile)
            setColorFilter(Color.WHITE)
            val pad = (11 * dp).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xE61B2A4A.toInt()) }
            contentDescription = getString(R.string.ball_label)
        }
        // No focus (the keyboard and the app underneath carry on as they were), except for the moment a tap reads the clipboard
        params = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START
            val at = app.store.overlayBallAt ?: (0 to (200 * dp).toInt())
            // Turned since, or a smaller screen: still on it
            x = at.first.coerceIn(0, (resources.displayMetrics.widthPixels - size).coerceAtLeast(0))
            y = at.second.coerceIn(0, (resources.displayMetrics.heightPixels - size).coerceAtLeast(0))
        }
        val wm = getSystemService(WindowManager::class.java)
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - downX) > 8 * dp || abs(e.rawY - downY) > 8 * dp) moved = true
                    if (moved) {
                        params.x = startX + (e.rawX - downX).toInt(); params.y = startY + (e.rawY - downY).toInt()
                        runCatching { wm.updateViewLayout(v, params) }
                    }
                }
                MotionEvent.ACTION_UP -> if (moved) app.store.overlayBallAt = params.x to params.y else tapped(v, params)
            }
            true
        }
        return runCatching { wm.addView(view, params); view }.getOrNull()
    }

    private companion object {
        const val CHANNEL = "ball"
        const val NOTE = 7302
    }
}
