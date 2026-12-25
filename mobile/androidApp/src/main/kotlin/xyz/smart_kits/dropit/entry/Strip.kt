package xyz.smart_kits.dropit.entry

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import android.window.TrustedPresentationThresholds
import androidx.core.view.ViewCompat
import xyz.smart_kits.dropit.R
import xyz.smart_kits.dropit.app
import xyz.smart_kits.dropit.shared.NOTE_MAX
import xyz.smart_kits.dropit.shared.noteToSend
import xyz.smart_kits.dropit.shared.noteTooLong
import xyz.smart_kits.dropit.shared.rememberNote
import xyz.smart_kits.dropit.work.Notes
import java.util.function.Consumer
import kotlin.math.abs

/**
 * A small strip over the app the person is in: what was shared goes in a moment (a line runs down), and an icon to write a note beside
 * it. There is nothing to call it off with: sharing took two taps, it goes only to the person's own devices, and a button for that beside
 * the icon was one more thing to decide each time. Left alone, it goes, and the strip says so and leaves. Tapping the icon stops the clock and opens a line to write in, in place;
 * what is written goes with what was shared, in the one send. See [Hold] for the wait itself.
 *
 * Where dropit may draw over others it is a window of its own and not a screen, so the system does not pause the app underneath; it takes
 * the keyboard only while the person writes. Everything here runs on the main thread.
 */
object Strip {
    private val main = Handler(Looper.getMainLooper())
    private var up: Overlaid? = null

    /**
     * False when it can't be shown: not allowed, or the person is in the middle of writing in it. [seen] is told once whether it is really
     * in sight: an app may have the system hide other apps' windows over it (Files does, and bank and wallet apps), and then nothing fails, it is just not
     * there. When it is not, it is gone from here, and the caller shows the wait another way. Before Android 15 the system does not say, and
     * the answer is always yes.
     */
    fun show(context: Context, jobId: String, what: String, holdMs: Long, seen: (Boolean) -> Unit = {}): Boolean {
        if (!Overlay.canDraw(context) || up?.strip?.writing == true) return false
        up?.strip?.close()
        val o = Overlaid(context.applicationContext, jobId, what, holdMs, seen)
        if (!o.open()) return false
        up = o; upFor = jobId
        return true
    }

    @Volatile private var upFor: String? = null
    /** Whether the strip up now is this drop's (asked from any thread) */
    fun showing(jobId: String) = upFor == jobId

    /** It has gone. [said]: the same words as elsewhere ("Sent #131"); [brief]: they are only that, read at a glance */
    fun sent(jobId: String, said: String, brief: Boolean) = on(jobId) { it.sent(said, brief) }

    /** It did not go, or waits for a connection. A notification says why, so this makes room for it; where those are off, it says so itself, with [next] to do about it (see [Notes.next]) */
    fun stopped(jobId: String, title: Int, why: String, next: () -> Pair<String, () -> Boolean>? = { null }) =
        on(jobId) { if (Notes(it.root.context).allowed) it.close() else it.stopped(title, why, next()) }

    /** It was called off from its progress note: there is nothing on its way to speak of */
    fun calledOff(jobId: String) = on(jobId) { it.close() }

    private fun on(jobId: String, f: (StripView) -> Unit) { main.post { up?.strip?.takeIf { it.jobId == jobId }?.let(f) } }

    private class Overlaid(app: Context, jobId: String, what: String, holdMs: Long, private var seen: ((Boolean) -> Unit)?) : StripHost {
        private val wm = app.getSystemService(WindowManager::class.java)
        private val wide = app.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        private val dp = app.resources.displayMetrics.density
        private val params = WindowManager.LayoutParams(
            minOf((360 * dp).toInt(), app.resources.displayMetrics.widthPixels - (20 * dp).toInt()), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, QUIET, PixelFormat.TRANSLUCENT,
        ).apply {
            // At the bottom, where the thumb is; at the top on a phone held sideways (a video's controls and the keyboard are at the bottom)
            gravity = (if (wide) Gravity.TOP else Gravity.BOTTOM) or Gravity.CENTER_HORIZONTAL
            y = ((if (wide) 10 else 34) * dp).toInt()
            @Suppress("DEPRECATION")
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
            clearOfBars()
        }
        val strip = StripView(app, jobId, what, holdMs, this)

        fun open(): Boolean = runCatching { wm.addView(strip.root, params) }.isSuccess.also { if (it) { strip.begin(); look() } }

        private val inSight = Consumer<Boolean> { if (it) tell(true) }
        private val unseen = Runnable { if (seen != null) { val say = seen; seen = null; strip.close(); say?.invoke(false) } }

        private fun tell(yes: Boolean) { main.removeCallbacks(unseen); val say = seen; seen = null; say?.invoke(yes) }

        private fun look() {
            if (Build.VERSION.SDK_INT < 35) return tell(true)
            main.postDelayed(unseen, UNSEEN_MS)
            strip.root.post {     // the window has its token once it is attached
                val token = strip.root.windowToken ?: return@post
                runCatching { wm.registerTrustedPresentationListener(token, TrustedPresentationThresholds(.5f, IN_SIGHT, 1), { main.post(it) }, inSight) }
                    .onFailure { tell(true) }
            }
        }

        override val atTop = wide

        override fun typing(on: Boolean) {
            params.flags = if (on) TYPING else QUIET
            runCatching { wm.updateViewLayout(strip.root, params) }
        }

        override fun closed() {
            main.removeCallbacks(unseen)
            if (Build.VERSION.SDK_INT >= 35) runCatching { wm.unregisterTrustedPresentationListener(inSight) }
            runCatching { wm.removeView(strip.root) }
            if (up === this) { up = null; upFor = null }
        }
    }

    /** Not in sight after this long: it is being hidden. Drawing it takes about a tenth of a second */
    private const val UNSEEN_MS = 400L
    /**
     * How much of it has to show to count as in sight. Only a sliver: hidden by the system is nothing at all, and something of the system's own may lie
     * over most of it for a while, such as "Copied to clipboard", which is still up when the floating button is tapped right after copying
     */
    private const val IN_SIGHT = .05f

    /** Touches outside go to the app underneath in both; the second also leaves it the keyboard */
    private const val TYPING = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
    private const val QUIET = TYPING or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
}

/** The window a strip is in: over other apps, or a small screen of ours */
interface StripHost {
    fun typing(on: Boolean)
    fun closed()
    /** At the top of the screen: it is pushed away upwards, else downwards */
    val atTop: Boolean get() = false
    /** Only a screen of ours cares: the wait is over, it goes */
    fun ended() {}
}

/** Above the navigation bar, and above the keyboard while there is one */
private fun WindowManager.LayoutParams.clearOfBars() {
    if (Build.VERSION.SDK_INT < 30) return
    fitInsetsTypes = WindowInsets.Type.systemBars() or WindowInsets.Type.ime()
    fitInsetsSides = WindowInsets.Side.all()     // none, in an activity's window, unless said
}

/** Put a strip in an activity's own window, no larger than the strip: for where dropit may not draw over other apps */
fun Activity.stripWindow(root: View) {
    val dp = resources.displayMetrics.density
    window.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
    window.setLayout(minOf((360 * dp).toInt(), resources.displayMetrics.widthPixels - (20 * dp).toInt()), ViewGroup.LayoutParams.WRAP_CONTENT)
    window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    @Suppress("DEPRECATION")
    window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    setFinishOnTouchOutside(false)
    setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    // After the content: making the window's frame resets what an activity's window keeps clear of
    window.attributes = window.attributes.apply { y = (34 * dp).toInt(); clearOfBars() }
}

/** What the strip shows, whichever window it is in */
class StripView(app: Context, val jobId: String, private val what: String, private val holdMs: Long, private val host: StripHost) {
    private val main = Handler(Looper.getMainLooper())
    private val dark = (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private val ctx = ContextThemeWrapper(app, if (dark) android.R.style.Theme_DeviceDefault else android.R.style.Theme_DeviceDefault_Light)
    private val dp = app.resources.displayMetrics.density
    private val ink = if (dark) 0xFFE8EAEE.toInt() else 0xFF1B1E24.toInt()
    private val dim = if (dark) 0xFFC5C9D0.toInt() else 0xFF5B616B.toInt()
    private val blue = if (dark) 0xFFA9C2F8.toInt() else 0xFF173A78.toInt()
    private val wash = if (dark) 0xFF262B35.toInt() else 0xFFEAF0FB.toInt()
    private val red = if (dark) 0xFFFF6B78.toInt() else 0xFFC8102E.toInt()
    private var gone = false
    /** Still before the send: what is on the strip can change it */
    private var holding = true
    /** Said while the person was writing: shown when they are done */
    private var said: String? = null
    private var saidMs = SENT_MS
    private var draft = ""

    var writing = false
        private set

    private val hide = Runnable { close() }
    private val over = Runnable { going() }
    private var run: ValueAnimator? = null

    val root: LinearLayout = object : LinearLayout(ctx) {
        // Pushed aside from anywhere on it, its buttons included; in the line to write in, a finger moves the words and the cursor
        override fun onInterceptTouchEvent(e: MotionEvent): Boolean = push.follow(e, on = !inField(e))
        @SuppressLint("ClickableViewAccessibility")     // Back, and "Put away" for a screen reader, do the same
        override fun onTouchEvent(e: MotionEvent): Boolean { push.follow(e, on = true); return true }

        override fun onAttachedToWindow() { super.onAttachedToWindow(); requestApplyInsets() }

        // Back, before Android 13: only the writing is put away ([back] has the later ones)
        override fun dispatchKeyEvent(e: KeyEvent): Boolean {
            if (writing && e.keyCode == KeyEvent.KEYCODE_BACK) {
                if (e.action == KeyEvent.ACTION_UP) leave()
                return true
            }
            return super.dispatchKeyEvent(e)
        }
    }.apply {
        orientation = LinearLayout.VERTICAL
        elevation = 6 * dp
        clipToOutline = true
        background = GradientDrawable().apply {
            cornerRadius = 20 * dp
            setColor(if (dark) 0xFF1B1E24.toInt() else 0xFFFFFFFF.toInt())
            setStroke(px(1), if (dark) 0xFF3A3F49.toInt() else 0xFFD9DDE3.toInt())
        }
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        if (Build.VERSION.SDK_INT >= 30) setOnApplyWindowInsetsListener { v, i -> keyboard(i.isVisible(WindowInsets.Type.ime())); v.onApplyWindowInsets(i) }
    }

    private fun inField(e: MotionEvent): Boolean {
        val f = field ?: return false
        val at = IntArray(2).also(f::getLocationOnScreen)
        return e.rawX >= at[0] && e.rawX < at[0] + f.width && e.rawY >= at[1] && e.rawY < at[1] + f.height
    }

    /** A finger pushing the strip to a side, or off the edge it is at. Far or fast enough, it is put away; else it comes back */
    private val push = object {
        private var x = 0f
        private var y = 0f
        private var on = false
        private var moving = false
        private var speed: VelocityTracker? = null

        private fun away(dy: Float) = if (host.atTop) -dy else dy

        /** True once it is a push and not a tap */
        fun follow(e: MotionEvent, on: Boolean): Boolean {
            val dx = e.rawX - x; val dy = e.rawY - y
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x = e.rawX; y = e.rawY; moving = false; this.on = on
                    speed?.recycle(); speed = VelocityTracker.obtain()
                }
                MotionEvent.ACTION_MOVE -> if (this.on) {
                    val slop = ViewConfiguration.get(ctx).scaledTouchSlop
                    if (!moving && maxOf(abs(dx), away(dy)) > slop) moving = true
                    if (moving) {
                        val sideways = abs(dx) > away(dy)
                        root.translationX = if (sideways) dx else 0f
                        root.translationY = if (sideways) 0f else dy
                        root.alpha = 1 - (maxOf(abs(dx), away(dy)) / (200 * dp)).coerceIn(0f, .8f)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val v = speed
                    v?.addMovement(e); v?.computeCurrentVelocity(1000)
                    val far = maxOf(abs(dx) / 72, away(dy) / 40) > dp
                    val fast = v != null && maxOf(abs(dx), away(dy)) > 16 * dp && maxOf(abs(v.xVelocity), away(v.yVelocity)) > 600 * dp
                    val was = moving
                    v?.recycle(); speed = null; moving = false
                    if (was && e.actionMasked == MotionEvent.ACTION_UP && (far || fast)) putAway()
                    else if (was) root.animate().translationX(0f).translationY(0f).alpha(1f).setDuration(120).start()
                    return was
                }
            }
            if (e.actionMasked != MotionEvent.ACTION_UP) speed?.addMovement(MotionEvent.obtain(e).also { it.setLocation(e.rawX, e.rawY) })
            return moving
        }
    }

    /** Out of the way. It is not taken back by that: what is waiting goes now, and writing goes back to the wait, with its words */
    private fun putAway() {
        if (gone) return
        if (writing) {
            root.translationX = 0f; root.translationY = 0f; root.alpha = 1f
            return leave()
        }
        if (!holding) return close()
        remember()
        Hold.go(jobId)
        close()
        host.ended()
    }

    /** The same for a screen reader, where nothing can be pushed */
    private fun <V : View> V.canBePutAway(): V = apply { ViewCompat.addAccessibilityAction(this, ctx.getString(R.string.strip_away)) { _, _ -> putAway(); true } }

    private var keys = false
    private val keysGone = Runnable { if (writing && root.hasWindowFocus()) leave() }

    /**
     * The keyboard put down (Android 11 and later tell) is the end of writing. Not when it is only away for a moment, for another one or for a
     * question of its own (may it use the microphone), which has the focus meanwhile.
     */
    private fun keyboard(up: Boolean) {
        if (up == keys) return
        keys = up
        main.removeCallbacks(keysGone)
        if (!up && writing) main.postDelayed(keysGone, KEYS_GONE_MS)
    }

    /** Back, on Android 13 and later */
    private val back: Any? = if (Build.VERSION.SDK_INT >= 33) OnBackInvokedCallback { if (writing) leave() } else null

    private fun listenForBack(on: Boolean) {
        if (Build.VERSION.SDK_INT < 33) return
        val d = root.findOnBackInvokedDispatcher() ?: return
        if (on) d.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, back as OnBackInvokedCallback) else d.unregisterOnBackInvokedCallback(back as OnBackInvokedCallback)
    }

    private fun px(n: Int) = (n * dp).toInt()

    /** What has been written so far, or null */
    fun written(): String? = noteToSend(field?.text?.toString() ?: draft)

    /** Not waited for any longer: it goes now */
    fun letGo() { Hold.go(jobId); going() }

    /** The clock starts ([Hold] has its own, which decides) */
    fun begin() = rest()

    /** Straight to the line to write in: the icon was tapped somewhere else (a notification) */
    fun beginWriting() = write()

    fun close() {
        if (gone) return
        gone = true
        stopClock()
        main.removeCallbacks(hide)
        main.removeCallbacks(keysGone)
        host.closed()
    }

    fun sent(line: String, brief: Boolean) {
        said = line; saidMs = if (brief) SENT_MS else READ_MS
        if (writing) return
        holding = false
        say(line)
        after(saidMs)
    }

    fun stopped(title: Int, why: String, next: Pair<String, () -> Boolean>?) {
        if (writing) return
        holding = false
        say(ctx.getString(title), why, next?.let { (name, act) ->
            name to {
                // On its way again: what becomes of it is said here, as the first time
                if (runCatching(act).getOrDefault(false)) { say(ctx.getString(R.string.sending)); after(SENDING_MS) } else close()
            }
        })
        after(STOPPED_MS)
    }

    private fun after(ms: Long) { main.removeCallbacks(hide); main.postDelayed(hide, ms) }

    private fun words(text: String, color: Int, size: Float = 14.5f, bold: Boolean = false) = TextView(ctx).apply {
        this.text = text; setTextColor(color); textSize = size
        if (bold) typeface = Typeface.DEFAULT_BOLD
        maxLines = 1; ellipsize = TextUtils.TruncateAt.END
    }

    private fun button(text: String, color: Int = blue, onClick: () -> Unit) = words(text, color, bold = true).apply {
        gravity = Gravity.CENTER
        minHeight = px(44); minWidth = px(44)
        setPadding(px(10), 0, px(10), 0)
        isClickable = true; isFocusable = true
        setOnClickListener { onClick() }
    }

    private fun row(vararg parts: Pair<View, Float>) = LinearLayout(ctx).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(px(14), px(4), px(6), px(4))
        for ((v, weight) in parts) if (v is ImageView) addView(v) else addView(v, LinearLayout.LayoutParams(if (weight > 0) 0 else ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, weight))
    }

    /** What there is to do on the strip, the note and then its Send: a mark on a round wash, so it is found at a glance */
    private fun icon(image: Int, says: Int, onClick: () -> Unit) = ImageView(ctx).apply {
        setImageResource(image)
        imageTintList = ColorStateList.valueOf(blue)
        contentDescription = ctx.getString(says)
        layoutParams = LinearLayout.LayoutParams(px(44), px(44)).apply { rightMargin = px(2) }
        if (Build.VERSION.SDK_INT >= 26) tooltipText = contentDescription
        setPadding(px(11), px(11), px(11), px(11))
        background = RippleDrawable(ColorStateList.valueOf(0x33808080), GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(wash) }, null)
        isClickable = true; isFocusable = true
        setOnClickListener { onClick() }
    }

    /** It goes in a moment: what, the icon, and a line that runs down */
    private fun rest() {
        root.removeAllViews()
        val text = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, px(5), px(8), px(5))
            addView(words(ctx.getString(R.string.hold_title), ink, bold = true))
            // Written before and put away: it goes along, and is seen to
            addView(when {
                noteTooLong(draft) -> words(tooLong(), red, size = 12.5f)
                written() != null -> words(ctx.getString(R.string.note_kept, written()), dim, size = 12.5f)
                else -> words(what, dim, size = 12.5f)
            })
        }.canBePutAway()
        root.addView(row(text to 1f, icon(R.drawable.ic_note, R.string.note_add, ::write) to 0f).apply { setPadding(px(14), px(4), px(12), px(4)) })
        val line = View(ctx).apply { setBackgroundColor(blue); pivotX = 0f }
        root.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(3)))
        // Not stopped by "no animations": it is the time that is left, not decoration
        stopClock()
        run = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = holdMs; interpolator = LinearInterpolator()
            addUpdateListener { line.scaleX = it.animatedValue as Float }
            start()
        }
        main.postDelayed(over, holdMs)
    }

    private fun stopClock() { run?.cancel(); run = null; main.removeCallbacks(over) }

    /** [next]: the one thing to do about it. All of the strip is its button, not only its name at the end */
    private fun say(line: String, more: String? = null, next: Pair<String, () -> Unit>? = null) {
        stopClock()
        root.removeAllViews()
        val said = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = px(44)
            if (more != null) setPadding(0, px(5), 0, px(5))
            addView(words(line, ink, bold = true))
            if (more != null) addView(words(more, dim, size = 12.5f).apply { maxLines = 3 })
        }
        if (next == null) return root.addView(row(said.canBePutAway() to 1f))
        said.isClickable = true
        said.setOnClickListener { next.second() }
        said.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        root.addView(row(said.canBePutAway() to 1f, button(next.first, onClick = next.second) to 0f))
    }

    /** The wait is over and nothing stopped it */
    private fun going() {
        if (gone || writing) return
        if (holding) remember()
        holding = false
        say(said ?: ctx.getString(R.string.sending))
        after(if (said == null) SENDING_MS else saidMs)
        host.ended()
    }

    private var field: EditText? = null
    private var problem: TextView? = null

    /** The strip opens into a line to write in. Only now does the window take the keyboard from the app underneath */
    private fun write() {
        if (holding && !Hold.write(jobId)) return going()
        writing = true
        stopClock()
        main.removeCallbacks(hide)
        root.removeAllViews()
        // What it is written about stays in sight
        root.addView(words(ctx.getString(R.string.note_beside, what), dim, size = 12.5f).apply { setPadding(px(14), px(11), px(14), 0) })
        val edit = EditText(ctx).canBePutAway().apply {
            hint = ctx.getString(R.string.note_hint)
            setText(draft); setSelection(text.length)
            setTextColor(ink); setHintTextColor(dim); textSize = 15.5f
            background = null
            setPadding(0, px(8), px(6), px(8))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            // A long note wraps, and the keyboard still has its Send
            setRawInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
            imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setHorizontallyScrolling(false); maxLines = 4
            setOnEditorActionListener { v, action, _ -> (action == EditorInfo.IME_ACTION_SEND).also { if (it) submit(v.text.toString()) } }
        }
        field = edit
        // What was written before: one tap sends with the same
        val before = ctx.app.store.notesBefore.take(2)
        root.addView(row(edit to 1f, icon(R.drawable.ic_send, R.string.note_send) { submit(edit.text.toString()) } to 0f).apply { setPadding(px(14), px(4), px(12), px(if (before.isEmpty()) 10 else 4)) })
        problem = words("", red, size = 12.5f).apply { visibility = View.GONE; setPadding(px(14), 0, px(14), px(8)) }.also(root::addView)
        if (before.isNotEmpty()) root.addView(LinearLayout(ctx).apply {
            // A phone held sideways has no room for these and a second line of words above the keyboard
            val chips = this
            edit.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                val tight = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE && edit.lineCount > 1
                val want = if (tight) View.GONE else View.VISIBLE
                if (chips.visibility != want) chips.post { chips.visibility = want }
            }
            setPadding(px(14), 0, px(8), px(10))
            for (w in before) addView(
                button(w) { submit(w) }.apply {
                    typeface = Typeface.DEFAULT; textSize = 13f
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    background = GradientDrawable().apply { cornerRadius = 12 * dp; setColor(wash) }
                },
                LinearLayout.LayoutParams(0, px(44), 1f).apply { rightMargin = px(6) },
            )
        })
        host.typing(true)
        listenForBack(true)
        edit.requestFocus()
        // The keyboard comes only to a window that has the focus, which it gets a moment after asking
        edit.postDelayed({ ctx.getSystemService(InputMethodManager::class.java).showSoftInput(edit, 0) }, 120)
    }

    /** Done writing, sent or not: the keyboard goes back to the app underneath */
    private fun quiet() {
        field?.let { ctx.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0) }
        field = null; problem = null
        writing = false
        listenForBack(false)
        host.typing(false)
    }

    /** Put away: the wait starts again, with what was written, so there is still time to go on writing */
    private fun leave() {
        draft = field?.text?.toString().orEmpty()
        quiet()
        if (!holding) return close()
        if (Hold.rest(jobId, written())) rest() else going()
    }

    private fun remember(note: String? = written()) { if (note != null) ctx.app.store.run { notesBefore = rememberNote(notesBefore, note) } }

    private fun tooLong() = ctx.getString(R.string.note_too_long, if (java.util.Locale.getDefault().language == "zh") NOTE_MAX / 3 else NOTE_MAX)

    private fun submit(text: String) {
        if (text.isBlank()) { draft = ""; quiet(); Hold.go(jobId); return going() }
        if (noteTooLong(text)) {
            problem?.apply { this.text = tooLong(); visibility = View.VISIBLE }
            return
        }
        val note = noteToSend(text)!!
        draft = ""
        quiet()
        if (holding && Hold.go(jobId, note)) { remember(note); return going() }
        // It had gone by then: there is nothing to put the note on any more
        holding = false
        say(ctx.getString(R.string.note_late))
        after(READ_MS)
        host.ended()
    }

    private companion object {
        /** Down for this long, the keyboard was put down */
        const val KEYS_GONE_MS = 350L
        /** Still going after this long: the system's own progress note tells the rest */
        const val SENDING_MS = 8_000L
        /** "Sent" is read at a glance; anything longer is given the time to read it */
        const val SENT_MS = 1_200L
        const val READ_MS = 1_800L
        /** Long enough to read why */
        const val STOPPED_MS = 6_000L
    }
}
