package xyz.smart_kits.dropit

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import xyz.smart_kits.dropit.entry.ClipboardActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import xyz.smart_kits.dropit.receive.Arrivals
import xyz.smart_kits.dropit.receive.Downloader
import xyz.smart_kits.dropit.receive.Receiving
import xyz.smart_kits.dropit.receive.online
import xyz.smart_kits.dropit.shared.DropitClient
import xyz.smart_kits.dropit.shared.keepsWaiting
import xyz.smart_kits.dropit.shared.Strings
import xyz.smart_kits.dropit.shared.keepMs
import xyz.smart_kits.dropit.ui.Moments
import xyz.smart_kits.dropit.ui.StoreMemory
import xyz.smart_kits.dropit.update.Updater
import xyz.smart_kits.dropit.work.Outbox
import java.util.Locale

class App : Application() {
    lateinit var store: Store
        private set
    lateinit var client: DropitClient
        private set
    lateinit var account: Account
        private set
    lateinit var plans: PlansRepo
        private set
    lateinit var peers: Peers
        private set
    lateinit var downloader: Downloader
        private set
    lateinit var letters: LetterBox
        private set
    lateinit var receiving: Receiving
        private set
    lateinit var arrivals: Arrivals
        private set
    lateinit var updater: Updater
        private set

    /** dropit's own screen is in front: what it shows is not said in a notification as well */
    @Volatile var inFront = false

    /** What the notes about the plan have already said (see Moments) */
    val moments: Moments by lazy { Moments(StoreMemory(store)) }

    /** For what has to go on after the screen is gone: telling the service this phone's push address, catching up */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val strings: Strings get() = Strings.forLanguage(Locale.getDefault().toLanguageTag())

    /**
     * Whether the person let dropit run without battery limits. HyperOS's "no restrictions" puts the app on
     * this list (checked 10-11); without it, HyperOS pauses dropit half a second after it leaves the screen.
     */
    val runsInBackground: Boolean
        get() = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    /**
     * Whether something of dropit has to stay on screen until a send has gone. Only on the makers whose system freezes an app half a second
     * after it leaves the screen, foreground service or not (seen on HyperOS), and only until the person lifts that. Everywhere else the
     * send goes on behind the app it came from, and nothing of ours is ever on top of it.
     */
    val cardNeeded: Boolean
        get() = android.os.Build.MANUFACTURER.lowercase() in FREEZING_MAKERS && !runsInBackground

    /**
     * Ask for that, in as few taps as this build allows: the system's one-tap dialog where the build may
     * ask (it needs a permission store builds leave out), else this app's settings page.
     */
    fun askRunInBackground(from: android.content.Context) {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        val page = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        val mayAsk = checkSelfPermission(android.Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS) == PackageManager.PERMISSION_GRANTED
        runCatching { from.startActivity(if (mayAsk) direct else page) }.onFailure { runCatching { from.startActivity(page) } }
    }

    /**
     * Open a connection to the service ahead of a send, while the person is still choosing or writing (a new connection takes seconds on a
     * bad network). Called from where something is about to be sent: the share sheet, the clipboard entry, the screen coming forward.
     * Not from start-up or a push, and not when no one has joined yet. Nothing waits for it.
     */
    fun warm() {
        if (account.signedIn) scope.launch { runCatching { client.warm() } }
    }

    /** How long something shared stays before it goes: as set, or as long as the person asked the system for (reading aloud, slower hands) */
    fun holdMs(): Long {
        val set = store.holdSeconds * 1000
        if (android.os.Build.VERSION.SDK_INT < 29) return set.toLong()
        val a11y = getSystemService(android.view.accessibility.AccessibilityManager::class.java) ?: return set.toLong()
        return a11y.getRecommendedTimeoutMillis(set, android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS).toLong()
    }

    /** Send what was handed over before joining (see Intake) */
    fun sendWaiting() {
        val ids = store.takeWaiting()
        // Off the main thread: handing a job to the system waits for it to have written it down
        scope.launch { ids.forEach { Outbox(this@App).start(it) } }
    }

    /**
     * There is a connection: what waits for one goes now, instead of when the system gets round to it (which can be a while on phones that
     * hold back apps in the background). Called when dropit comes to the front and when the receiving connection is made.
     */
    fun sendHeld() {
        if (!account.signedIn) return
        scope.launch {
            stopWaiting { !keepsWaiting(it.at, System.currentTimeMillis()) }
            val ids = letters.all.value.filter { it.failure?.waiting == true }.map { it.id }
            if (ids.isNotEmpty() && online()) { val outbox = Outbox(this@App); ids.forEach { runCatching { outbox.start(it) } } }
        }
    }

    /** These drops don't go by themselves any more: each card says "not sent", with a way to send it by hand while its copies are here */
    fun stopWaiting(which: (xyz.smart_kits.dropit.shared.Letter) -> Boolean = { true }) {
        val outbox = Outbox(this)
        letters.all.value.filter { it.failure?.waiting == true && which(it) }.forEach { l ->
            val job = outbox.load(l.id)
            if (job != null) runCatching { outbox.save(job.copy(waiting = false)) }
            letters.add(l.copy(failure = l.failure?.copy(waiting = false, retry = job != null, reason = strings.render(xyz.smart_kits.dropit.shared.Message("offline")))))
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        store.autoSaveSince      // counted from the first start of a version that saves by itself
        val http = HttpClient(OkHttp) {
            // A connection is the expensive part on a bad phone network (measured here: ~0.9 s round trip, a third of packets lost, so
            // opening one takes 5–8 s): it is kept and used again. A small heartbeat keeps it alive and notices a dead one in seconds
            // instead of at the read timeout. Ordinary requests have their own deadline in the client; the socket limit is for files
            engine {
                config {
                    pingInterval(30, java.util.concurrent.TimeUnit.SECONDS)
                }
            }
            install(HttpTimeout) {
                connectTimeoutMillis = 12_000
                socketTimeoutMillis = 60_000
            }
        }
        client = DropitClient(http, store, BuildConfig.ENDPOINTS.split(','), trace = { if (BuildConfig.DEBUG) android.util.Log.i("dropit-net", it) })
        account = Account(this, store, client, onOtherAccount = { letters.clear(); peers.reset() }, onUnsureAccount = { stopWaiting() })
        plans = PlansRepo(store, client)
        peers = Peers(store, client)
        letters = LetterBox(this)
        arrivals = Arrivals(this)
        downloader = Downloader(this, client, letters)
        receiving = Receiving(this, store, client, letters, arrivals) {
            // How long the service keeps things on this account's plan (its own numbers when it has said them). From what is already kept
            // of the account line, however old: this is asked in the middle of a pull, and the answer is not worth a request there. Not
            // known: the received files get no end written on them
            keepMs(account.me(stale = true)?.paid, plans.free.days, plans.paid.days)
        }
        receiving.init()
        updater = Updater(this, store)
        // Removed from another device with dropit closed: nothing arrives from then on, so that is said once. A send that finds it out has its own note
        scope.launch { store.lost.collect { why -> if (!inFront && !xyz.smart_kits.dropit.work.SendWorker.busy()) xyz.smart_kits.dropit.work.Notes(this@App).signedOut(strings.render(xyz.smart_kits.dropit.shared.Message(why))) } }
        createChannels()
        addShortcuts()
        xyz.smart_kits.dropit.entry.Overlay.resume(this)   // the floating button, if it was switched on (off by default)
        Outbox(this).sweep()
        xyz.smart_kits.dropit.ui.Shots.sweep(this)
        // What is on sale and for how much: asked for again when what is kept is more than an hour old
        scope.launch { plans.refresh() }
        // Each start: the service is told the push address if it changed; if the last check could not be made (no network,
        // the service could not send), it is made again now. What is waiting is NOT fetched here: this runs for every process
        // start, including the one a push wakes — and a quiet pull here would take what that push is about to announce.
        // The screen fetches it when it opens (MainActivity.onResume), whatever became of the push address.
        if (account.signedIn) {
            scope.launch {
                if (store.receiveOn && store.receiveState == null) receiving.enable()
                else {
                    receiving.register()
                    // On a connection: keeps it going after the app's process was started again (not from a push or a send: those only need the process)
                    receiving.resumeLive()
                    // Refused because the trial ended: the account may have been upgraded since (the answer is kept for an hour, so this is rarely a request)
                    if (store.receiveState == "refused:realtimeOver") receiving.onAccount(account.me()?.wsAvailable)
                }
            }
        }
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SEND, getString(R.string.channel_send), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = getString(R.string.channel_send_desc)
                setSound(null, null)
            },
        )
        // High, so that it comes down over the app the person is in (that is where the note is written); without a sound or a buzz of its own
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ASK, getString(R.string.channel_ask), NotificationManager.IMPORTANCE_HIGH).apply {
                description = getString(R.string.channel_ask_desc)
                setSound(null, null)
                enableVibration(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RECEIVE, getString(R.string.channel_receive), NotificationManager.IMPORTANCE_HIGH).apply {
                description = getString(R.string.channel_receive_desc)
            },
        )
    }

    /**
     * Long-press the home-screen icon → "Send clipboard" or "Take a photo"; and "My devices" for the share sheet's top row,
     * where the system has one: tapping it sends straight away. Dynamic shortcuts work for any build's package.
     */
    private fun addShortcuts() {
        val clipboard = ShortcutInfoCompat.Builder(this, "send_clipboard")
            .setShortLabel(getString(R.string.send_clipboard))
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_clipboard))
            .setIntent(Intent(this, ClipboardActivity::class.java).setAction(Intent.ACTION_VIEW))
            .build()
        val photo = if (!xyz.smart_kits.dropit.ui.Shots.possible(this)) null else ShortcutInfoCompat.Builder(this, "take_photo")
            .setShortLabel(getString(R.string.take_photo))
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_camera))
            .setIntent(
                Intent(this, xyz.smart_kits.dropit.ui.MainActivity::class.java).setAction(Intent.ACTION_VIEW)
                    .putExtra(xyz.smart_kits.dropit.ui.MainActivity.SHOW, xyz.smart_kits.dropit.ui.MainActivity.SHOW_CAMERA),
            )
            .build()
        val share = ShortcutInfoCompat.Builder(this, "my_devices")
            .setShortLabel(getString(R.string.shortcut_devices))
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_devices))
            .setIntent(Intent(this, xyz.smart_kits.dropit.ui.MainActivity::class.java).setAction(Intent.ACTION_VIEW))
            .setCategories(setOf("xyz.smart_kits.dropit.category.SHARE"))
            .setLongLived(true)
            .build()
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(this, listOfNotNull(clipboard, photo, share)) }
    }

    companion object {
        const val CHANNEL_SEND = "send"
        const val CHANNEL_RECEIVE = "receive"
        const val CHANNEL_ASK = "ask"
        private val FREEZING_MAKERS = setOf("xiaomi", "redmi", "poco")
    }
}

val android.content.Context.app: App get() = applicationContext as App
