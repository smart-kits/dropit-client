package xyz.smart_kits.dropit.entry

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import xyz.smart_kits.dropit.R
import xyz.smart_kits.dropit.app
import xyz.smart_kits.dropit.shared.kindOf
import xyz.smart_kits.dropit.shared.takesIn
import xyz.smart_kits.dropit.ui.MainActivity
import xyz.smart_kits.dropit.work.Inbound
import xyz.smart_kits.dropit.work.Notes
import xyz.smart_kits.dropit.work.Outbox
import kotlin.concurrent.thread

private const val TAKEN = "dropit.taken"
private const val TAKEN_JOB = "job"

/**
 * For the start of an entry screen: whether this is the same screen made again (turned, folded, resized, or the process was ended and
 * the screen comes back), which already took in what it was given. The intent comes back with it, and taking it in again would send the
 * same thing twice. Then nothing is taken in: the card of the send, if it was being shown, is shown again for the same send, and
 * otherwise the screen closes (what was taken in is on its way, and says how it went in a notification).
 */
fun ComponentActivity.alreadyTaken(saved: Bundle?): Boolean {
    if (takesIn(restored = saved != null)) return false
    val job = savedStateRegistry.consumeRestoredStateForKey(TAKEN)?.getString(TAKEN_JOB)
    if (job != null && app.account.signedIn && app.cardNeeded) SendCard(this, job).show() else finish()
    return true
}

/** Handed to the service, and said so. False when the system will not have it that way: then whoever has it copies it itself */
fun android.content.Context.handOver(inbound: Inbound): Boolean {
    val id = IntakeService.take(this, inbound) ?: return false
    offer(id, inbound)
    return true
}

/** The wait before this drop goes begins (see [Hold]). Without the overlay, what shows it ends it on time, and this is a second longer: a screen or a notification takes a moment to come */
internal fun android.content.Context.openHold(id: String) = Hold.open(id, app.holdMs() + if (Overlay.canDraw(this)) 0 else 1_000)

/**
 * The person sees at once that it was taken, over the app they are in, with a moment to write a note beside it: on a strip
 * there, where dropit may draw one; else in a notification that comes down over that app. Where neither can be shown it goes at once.
 */
internal fun android.content.Context.offer(id: String, inbound: Inbound) {
    val what = whatIsShared(inbound)
    if (Strip.show(this, id, what, app.holdMs())) return
    val notes = Notes(this)
    if (notes.canHold) return notes.holding(id, what)
    Hold.go(id)
    Toast.makeText(applicationContext, R.string.taken, Toast.LENGTH_SHORT).show()
}

/** What it is, in a few words: "Link · example.com", "3 pictures", the first words of a text */
internal fun android.content.Context.whatIsShared(inbound: Inbound): String {
    val n = inbound.streams.size
    val files = when {
        n == 0 -> null
        inbound.mime?.startsWith("image/") == true -> resources.getQuantityString(R.plurals.card_n_photos, n, n)
        else -> resources.getQuantityString(R.plurals.card_n_files, n, n)
    }
    val text = inbound.text?.trim()?.takeIf { it.isNotEmpty() }
    val words = when {
        text == null -> null
        kindOf(text) == "url" -> getString(R.string.what_link, runCatching { android.net.Uri.parse(text).host }.getOrNull()?.removePrefix("www.") ?: text)
        else -> text.lineSequence().first { it.isNotBlank() }.trim()
    }
    return listOfNotNull(files, words).joinToString(" · ")
}

/** Waits until it may go, then hands it to the system with what was written beside it. Blocks: not for the main thread */
internal fun android.content.Context.sendHeld(outbox: Outbox, id: String) {
    val note = Hold.await(id)
    if (note != null) outbox.load(id)?.let { outbox.save(it.copy(note = note)) }
    Notes(this).cancel(id)       // the place to write it is gone from the shade before the result comes there
    outbox.start(id)
}

/**
 * Every way in ends here. The screen closes at once: a service takes over the copying and the sending ([IntakeService]), and the app
 * underneath is never held up. For a moment, over that app, a note can be written beside it; left alone, it goes.
 *
 * Without the permission to draw over other apps that moment is shown in this screen's own small window, which needs none; a touch anywhere
 * else puts it away at once (see [holdInWindow]).
 *
 * Two exceptions stay on screen while they copy: a phone that freezes apps as soon as they leave the screen ([App.cardNeeded]: a small
 * card until it is sent, see [SendCard]), and a file whose app lets no one hand its permission on.
 */
fun ComponentActivity.takeIn(inbound: Inbound, emptyMessage: Int = R.string.nothing_to_send) {
    if (inbound.isEmpty) {
        if (!app.account.signedIn) startActivity(android.content.Intent(this, MainActivity::class.java))
        else Toast.makeText(this, emptyMessage, Toast.LENGTH_LONG).show()
        finish()
        return
    }
    // Not joined yet: what was handed over is kept (copied now, while it can still be read) and goes out
    // as soon as the phone has joined, instead of being lost on the way to the join screen
    if (!app.account.signedIn) {
        thread(name = "dropit-intake") {
            val job = Outbox(this).hold(inbound, shared = true)
            app.store.addWaiting(job.id)
            runOnUiThread {
                startActivity(android.content.Intent(this, MainActivity::class.java))
                finish()
            }
        }
        return
    }
    val card = app.cardNeeded
    val windowed = card || !Overlay.canDraw(this) || overHider
    if (!windowed) IntakeService.take(this, inbound)?.let { return holdOver(it, inbound) }
    // The service copies, waits and sends; this screen only shows the wait
    if (!card) IntakeService.take(this, inbound)?.let { return holdInWindow(it, inbound, stay = false) }
    val id = java.util.UUID.randomUUID().toString()
    openHold(id)
    if (windowed) holdInWindow(id, inbound, stay = card) else offer(id, inbound)
    val outbox = Outbox(this)
    thread(name = "dropit-intake") {
        outbox.hold(inbound, id = id, shared = true)
        // Copied: from here the service can have it, and this screen need not stay for the wait
        if (!card && IntakeService.resume(this, id)) { if (!windowed) runOnUiThread { finish() }; return@thread }
        sendHeld(outbox, id)
        runOnUiThread {
            if (isFinishing) return@runOnUiThread
            if (!card) return@runOnUiThread finish()
            // Written down for the screen being made again: it shows the same card, and takes nothing in
            runCatching { savedStateRegistry.registerSavedStateProvider(TAKEN) { Bundle().apply { putString(TAKEN_JOB, id) } } }
            SendCard(this, id).show()
        }
    }
}

/** Shared from the system's Files, which has other apps' windows hidden, on a system that would not tell us so (see [Strip.show]) */
private val ComponentActivity.overHider: Boolean
    get() = android.os.Build.VERSION.SDK_INT < 35 && referrer?.host?.endsWith(".documentsui") == true

/**
 * The strip over the app, from a screen of ours that closes as soon as the strip is in sight (about a tenth of a second). Over an app that
 * has other apps' windows hidden it never is, and this screen, which is not one of those, shows the same strip itself.
 */
private fun ComponentActivity.holdOver(id: String, inbound: Inbound) {
    val shown = Strip.show(this, id, whatIsShared(inbound), app.holdMs()) { seen ->
        when {
            isFinishing -> {}
            seen -> finish()
            // The wait starts now, when there is something to see
            else -> { Hold.rest(id); holdInWindow(id, inbound, stay = false) }
        }
    }
    if (!shown) { offer(id, inbound); finish() }
}

/**
 * The strip in this screen's own window, which needs no permission. A screen of ours on top keeps the app under it from being the active
 * one, so it is there no longer than it has to: it goes when the wait is over, and the first touch anywhere else, which reaches that app
 * as if this were not there, ends the wait and sends. [stay]: on a phone that freezes apps that are not on screen, something of ours has to
 * stay until it has gone (the card comes next).
 */
private fun ComponentActivity.holdInWindow(id: String, inbound: Inbound, stay: Boolean) {
    if (!Overlay.canDraw(this)) app.store.askedFromNote = true      // the home screen says once what the permission is for
    val away = {
        if (!stay && !isFinishing) finish()
    }
    val strip = StripView(this, id, whatIsShared(inbound), app.holdMs(), object : StripHost {
        override fun typing(on: Boolean) {}
        override fun closed() = away()
        override fun ended() {
            if (stay) return
            Toast.makeText(applicationContext, R.string.taken, Toast.LENGTH_SHORT).show()
            away()
        }
    })
    stripWindow(strip.root)
    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
    // Told to the outermost view only: such a touch lands on none of the views inside, so the strip itself never hears of it here
    window.decorView.setOnTouchListener { _, e ->
        if (e.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE && !strip.writing) strip.letGo()
        false
    }
    strip.begin()
    lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
        // Left for something else: it does not wait for that, and what was written so far goes with it
        override fun onStop(owner: androidx.lifecycle.LifecycleOwner) {
            Hold.go(id, strip.written())
            if (!stay) strip.close()     // or its clock would say "on its way" over the next app, after a notification has said how it went
        }
    })
}
