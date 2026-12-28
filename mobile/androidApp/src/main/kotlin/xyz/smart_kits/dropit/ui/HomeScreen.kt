package xyz.smart_kits.dropit.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.smart_kits.dropit.BuildConfig
import xyz.smart_kits.dropit.Me
import xyz.smart_kits.dropit.R
import xyz.smart_kits.dropit.app
import xyz.smart_kits.dropit.shared.DELIVERY_LOOKS_MS
import xyz.smart_kits.dropit.shared.buttonName
import xyz.smart_kits.dropit.shared.keptDefault
import xyz.smart_kits.dropit.shared.DELIVERY_WATCH_MS
import xyz.smart_kits.dropit.shared.FileState
import xyz.smart_kits.dropit.shared.deliveryOf
import xyz.smart_kits.dropit.shared.filesWaiting
import xyz.smart_kits.dropit.shared.canChoose
import xyz.smart_kits.dropit.shared.canOpenLink
import xyz.smart_kits.dropit.shared.state
import xyz.smart_kits.dropit.receive.Downloader
import xyz.smart_kits.dropit.shared.Letter
import xyz.smart_kits.dropit.shared.LetterFile
import xyz.smart_kits.dropit.shared.LetterShape
import xyz.smart_kits.dropit.shared.ResendAvail
import xyz.smart_kits.dropit.shared.Targets
import xyz.smart_kits.dropit.shared.resendAvail
import xyz.smart_kits.dropit.work.Resend
import xyz.smart_kits.dropit.shared.Plans
import xyz.smart_kits.dropit.shared.Pick
import xyz.smart_kits.dropit.shared.TargetWords
import xyz.smart_kits.dropit.ui.kit.Dest
import xyz.smart_kits.dropit.shared.UpgradeFrom
import xyz.smart_kits.dropit.shared.fileSize
import xyz.smart_kits.dropit.shared.seqRange
import xyz.smart_kits.dropit.shared.shortUrl
import xyz.smart_kits.dropit.ui.kit.Btn
import xyz.smart_kits.dropit.ui.kit.Envelope
import xyz.smart_kits.dropit.ui.kit.Glyph
import xyz.smart_kits.dropit.ui.kit.Icons
import xyz.smart_kits.dropit.ui.kit.LinkAction
import xyz.smart_kits.dropit.ui.kit.Postmark
import xyz.smart_kits.dropit.ui.kit.ErrorLine
import xyz.smart_kits.dropit.ui.kit.Returned
import xyz.smart_kits.dropit.ui.kit.SectionHead
import xyz.smart_kits.dropit.ui.kit.SplitSend
import xyz.smart_kits.dropit.ui.kit.reducedMotion
import xyz.smart_kits.dropit.ui.kit.Tag
import xyz.smart_kits.dropit.ui.kit.Tip
import xyz.smart_kits.dropit.ui.kit.Txt
import xyz.smart_kits.dropit.ui.kit.dashed
import xyz.smart_kits.dropit.ui.theme.ink
import xyz.smart_kits.dropit.ui.theme.label
import xyz.smart_kits.dropit.ui.theme.mono
import xyz.smart_kits.dropit.ui.theme.sans
import xyz.smart_kits.dropit.work.InApp
import xyz.smart_kits.dropit.work.Inbound
import xyz.smart_kits.dropit.work.Outbox
import xyz.smart_kits.dropit.work.SendWorker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** How the last send from this screen ended: said in the envelope until the next edit or send */
private sealed interface Outcome {
    /** [near]: the day's items or the space are close, said once beside the result (see Moments) */
    data class Sent(val line: String, val extra: List<String>, val near: NearView? = null, val problems: List<String> = emptyList(), val big: Boolean = false, val went: Targets? = null, val clock: String = "", val kept: Boolean = false) : Outcome
    /** No connection: it is in the Sent list and goes by itself */
    data class Waits(val line: String) : Outcome
    data class Failed(val reasons: List<String>, val upgrade: String?, val why: String?) : Outcome
}

private fun Context.describe(uri: Uri): Picked {
    var name: String? = null
    var size: Long? = null
    runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                name = c.getString(0)
                if (!c.isNull(1)) size = c.getLong(1)
            }
        }
    }
    return Picked(uri, name ?: uri.lastPathSegment ?: "?", size)
}

/**
 * Joined: the envelope to send from on top, then what arrived and what this phone sent, newest first.
 * Sending never closes anything: the envelope empties and is ready for the next thing.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    resumed: Int, written: Draft, offer: ClipOffer?, onOfferDone: (ClipOffer) -> Unit, onSignedOut: () -> Unit, go: (Screen) -> Unit,
    /** The home-screen icon's "Take a photo": the camera opens at once, and [onCameraOpened] says it was seen to */
    cameraAsked: Boolean = false, onCameraOpened: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = ink
    val draft = written.text
    val files = written.files
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0 to 0) }
    val going by SendWorker.going.collectAsState()
    // Of a big file on its way, also one started before this screen was opened; of several, the one with the longest way to go
    val uploaded = SendWorker.uploaded.collectAsState().value.values.minOrNull()
    var outcome by remember { mutableStateOf<Outcome?>(null) }
    // The send block turns green for a moment after a send (what it said: "Sent #71")
    var justSent by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(justSent) { if (justSent != null) { delay(1_500); justSent = null } }
    var me by remember { mutableStateOf<Me?>(null) }
    // A free account, with paying on offer: the places that meet a limit can offer the way past it (its checkout, naming what that plan gives for exactly that limit)
    val upgradeOffered = BuildConfig.PAYMENTS && ctx.app.plans.offering && me?.paid == false
    val letters by ctx.app.letters.all.collectAsState()
    // Only the renewal and managing a subscription go through here; every other way to upgrade opens the plans page
    val buy = rememberBuy()
    val moments = ctx.app.moments
    // What was sent since the account was last asked, so the notes about a day's items or the space being close are right without asking after every send
    var sentSince by remember { mutableStateOf(0) }
    var sentBytes by remember { mutableStateOf(0L) }
    // Chosen again whenever the account's answer changes or a card is put away
    var cardTick by remember { mutableStateOf(0) }
    val momentsNow = remember(me, cardTick, resumed) { System.currentTimeMillis() }
    // A limit that was just met says so in the envelope, which comes before every note
    val wallShowing = (outcome as? Outcome.Failed)?.upgrade != null
    val promo = if (upgradeOffered) ctx.app.plans.catalog.value?.promoAt(momentsNow) else null
    val card = remember(me, cardTick, wallShowing, momentsNow, promo) { me?.let { moments.homeCard(it, momentsNow, wallShowing, promo) } }
    // The pill moves only under pressure, and then only a few times (see PlanChip)
    val pressing = remember(me, card, outcome, sentSince, momentsNow) { me?.let { moments.pressure(it, ctx.app.store.meAt, momentsNow, card, sentSince) } == true }
    // Clearing the list: a long press picks a letter, then taps pick more; the heading says how many and offers all / clear.
    // Clearing takes effect at once and can be undone for a few seconds, so there is no "are you sure"
    var picked by remember { mutableStateOf(setOf<String>()) }
    var undo by remember { mutableStateOf<List<Letter>?>(null) }
    val selecting = picked.isNotEmpty()
    LaunchedEffect(letters) { picked = picked.filter { id -> letters.any { it.id == id } }.toSet() }
    BackHandler(enabled = selecting) { picked = emptySet() }
    LaunchedEffect(undo) {
        val shown = undo ?: return@LaunchedEffect
        delay(6000)
        if (undo === shown) {
            undo = null
            ctx.app.letters.release()
            // One that had not gone does not go after this
            shown.filter { it.failure != null }.forEach { xyz.smart_kits.dropit.work.Outbox(ctx).cancel(it.id) }
        }
    }

    // What was known shows at once; then the service's answer, each time the screen comes back (devices and
    // plan change elsewhere: another device joins, a payment goes through)
    LaunchedEffect(resumed) {
        if (me == null) me = ctx.app.account.me(stale = true)
        me?.let { moments.observe(it, System.currentTimeMillis()) }
        cardTick++
        me = ctx.app.account.me(fresh = true)
        sentSince = 0; sentBytes = 0
        me?.let { moments.observe(it, System.currentTimeMillis()) }
        cardTick++
        if (!ctx.app.account.signedIn) onSignedOut()
    }
    // Why the camera did not open, until the next edit
    var shotNote by remember { mutableStateOf<String?>(null) }
    // How the last send went stays until the next edit, then goes: it is about what was there
    var settled by remember { mutableStateOf("" to 0) }
    LaunchedEffect(draft.text, files.size) {
        shotNote = null
        if (outcome != null && !busy && (draft.text.toString() to files.size) != settled) { outcome = null; justSent = null }
    }
    // "Goes when there is a connection" is true only while something still waits; once it went by itself, the sent list says so
    LaunchedEffect(letters) { if (outcome is Outcome.Waits && letters.none { it.mine && it.failure?.waiting == true }) outcome = null }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        files += uris.map(ctx::describe)
    }

    // A photo and a line about it, sent as one: the camera button takes the picture, then the keyboard is up for the words. What
    // was being taken is saved, as the answer may come to a screen that was made again
    val hasCamera = remember { Shots.possible(ctx) }
    val writing = remember { FocusRequester() }
    var shooting by rememberSaveable { mutableStateOf<String?>(null) }
    val shoot = rememberLauncherForActivityResult(Shots.Take()) { ok ->
        val uri = shooting?.let(Uri::parse)
        shooting = null
        if (uri != null) {
            if (ok && Shots.taken(ctx, uri)) {
                files += ctx.describe(uri)
                runCatching { writing.requestFocus() }
            } else Shots.drop(ctx, uri)
        }
    }
    fun openCamera() {
        val uri = runCatching { Shots.next(ctx) }.getOrNull()
        shooting = uri?.toString()
        try {
            shoot.launch(uri ?: throw ActivityNotFoundException())
        } catch (e: ActivityNotFoundException) {
            shooting = null; shotNote = ctx.getString(R.string.camera_none)
        } catch (e: SecurityException) {
            shooting = null; shotNote = ctx.getString(R.string.camera_refused)
        }
    }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) openCamera() else shotNote = ctx.getString(R.string.camera_refused)
    }
    fun takePhoto() {
        shotNote = null
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) openCamera()
        else askCamera.launch(Manifest.permission.CAMERA)
    }
    LaunchedEffect(cameraAsked) { if (cameraAsked) { onCameraOpened(); if (!busy) takePhoto() } }
    fun removeFile(f: Picked) { files.remove(f); Shots.drop(ctx, f.uri) }

    /**
     * Hold, hand to the background, and say here how it went. [sent] runs once it is in. [to]: the devices chosen for this one send;
     * without it, this phone's default (everyone unless the person chose some).
     */
    fun send(inbound: Inbound, to: Targets? = null, sent: () -> Unit) {
        if (inbound.isEmpty || busy) return
        busy = true; outcome = null; progress = 0 to 0
        val meant = to ?: ctx.app.peers.defaultTargets()
        scope.launch {
            val outbox = Outbox(ctx)
            var held: String? = null
            val info = try {
                // Not broken off half-way: from here on it either is on its way or was never held
                withContext(NonCancellable + Dispatchers.IO) { held = outbox.hold(inbound, meant).id.also { InApp.add(it); outbox.start(it) } }
                WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow(held!!)
                    .onEach { list -> list.firstOrNull()?.progress?.let { p -> progress = p.getInt(SendWorker.K, 0) to p.getInt(SendWorker.N, 0) } }
                    .first { list -> list.firstOrNull()?.state?.isFinished == true }.first()
            } catch (e: CancellationException) {
                // The screen went away while it was going: it goes on by itself, so it is not still being written. (This phone was removed
                // meanwhile: it can't go, and what was written stays)
                if (held != null && ctx.app.account.signedIn) sent()
                throw e
            } finally {
                held?.let(InApp::remove)      // the screen went away first: the result is a notification again
            }
            busy = false
            val out = info.outputData
            if (info.state == WorkInfo.State.SUCCEEDED) {
                val said = out.getString(SendWorker.DONE).orEmpty().lines()
                val seqs = out.getLongArray(SendWorker.SEQS)?.toList().orEmpty()
                // On the button: just that it went, or that it had already gone. The numbers are in the receipt under the block
                val again = said.firstOrNull() == ctx.getString(R.string.sent_again, seqRange(seqs))
                justSent = ctx.getString(if (again) R.string.sent_again_short else R.string.sent_short)
                val problems = out.getString(SendWorker.PROBLEMS).orEmpty().lines().filter { it.isNotBlank() }
                val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                val bytesSent = files.sumOf { it.size ?: 0L }
                outcome = Outcome.Sent(ctx.getString(R.string.sent_at, seqRange(seqs), clock), said.drop(1), problems = problems, big = out.getBoolean(SendWorker.BIG, false), went = meant.takeUnless { again }, clock = clock)
                sent()
                settled = draft.text.toString() to files.size
                sentSince += seqs.size; sentBytes += bytesSent
                var latest = ctx.app.account.me()
                // Close to a limit (or the space more than half used, where the kept answer may be an hour old and what other devices sent
                // is not counted here) by what was sent since the last answer: ask for the real numbers once, so the line beside the result is right
                if (latest != null && !latest.paid && (itemsWorthAsking(latest, ctx.app.store.meAt, System.currentTimeMillis(), sentSince + letters.filter { !it.mine && it.at > ctx.app.store.meAt }.sumOf { it.seqs.size }) || spaceNear(latest, sentBytes) || spaceHalf(latest, sentBytes))) {
                    val fresh = ctx.app.account.me(fresh = true)
                    if (fresh != null) { latest = fresh; sentSince = 0; sentBytes = 0 }
                }
                me = latest
                // One note at a time: the cards at the top come first
                if (latest != null && moments.homeCard(latest, System.currentTimeMillis()) == null) {
                    val near = moments.takeNear(latest, ctx.app.store.meAt, System.currentTimeMillis(), sentSince, sentBytes)
                    val cur = outcome
                    if (near != null && cur is Outcome.Sent) outcome = cur.copy(near = near)
                }
            } else if (out.getBoolean(SendWorker.WAITS, false)) {
                // It is held and goes by itself, so the envelope empties as after any send
                outcome = Outcome.Waits(out.getString(SendWorker.ERROR).orEmpty())
                sent()
                settled = draft.text.toString() to files.size
            } else {
                // Kept as written, to try again: press the stamp once more
                outcome = Outcome.Failed(
                    (out.getString(SendWorker.ERROR) ?: ctx.getString(R.string.send_failed)).lines(),
                    out.getString(SendWorker.UPGRADE), out.getString(SendWorker.WHY),
                )
                settled = draft.text.toString() to files.size
                if (!ctx.app.account.signedIn) onSignedOut()
            }
        }
    }

    val ops = remember { LetterOps(ctx, scope) }
    // Received and Sent are two lists; which one shows is remembered across a turn of the screen, not across launches
    var showSent by rememberSaveable { mutableStateOf(false) }
    val received = remember(letters) { letters.filter { !it.mine } }
    val sent = remember(letters) { letters.filter { it.mine } }
    val shown = if (showSent) sent else received
    var sheetId by remember { mutableStateOf<String?>(null) }
    val now = remember(letters, resumed) { System.currentTimeMillis() }
    // The first file that expired says once what a phone left closed costs on the free plan; it stays up while this screen does
    val keptPeriod = me?.createdAt?.toString() ?: "account"
    var keptNoteId by remember { mutableStateOf<String?>(null) }
    val firstExpired = if (me?.paid == false && !selecting) shown.firstOrNull { it.upgradeWhy(now, ops) == "kept" }?.id else null
    LaunchedEffect(firstExpired) {
        if (keptNoteId == null && firstExpired != null && moments.keptNoteDue(keptPeriod)) { keptNoteId = firstExpired; moments.markKeptNote(keptPeriod) }
    }
    // The dot on the Sent tab: something was sent since that list was last looked at (one time kept on this phone)
    var sentSeen by remember { mutableLongStateOf(ctx.app.store.sentSeenAt.takeIf { it != 0L } ?: System.currentTimeMillis().also { ctx.app.store.sentSeenAt = it }) }
    LaunchedEffect(showSent, sent.size) {
        if (showSent) { val t = System.currentTimeMillis(); sentSeen = t; ctx.app.store.sentSeenAt = t }
    }
    val sentDot = !showSent && sent.any { it.at > sentSeen }

    // Pulling the list down asks the service for what is new
    var pulling by remember { mutableStateOf(false) }
    var pullLine by remember { mutableStateOf<String?>(null) }
    fun pullList() {
        if (pulling) return
        pulling = true
        val had = letters.mapTo(HashSet()) { it.id }
        scope.launch {
            val r = ctx.app.receiving.pullNow("manual")
            pulling = false
            // What another pull brought in the meantime (a push, coming back to the app) is new to the person as well: never "nothing" beside it
            val n = maxOf(r.count, ctx.app.letters.all.value.count { !it.mine && it.id !in had })
            pullLine = when {
                r.failed -> ctx.getString(R.string.pull_failed)
                n == 0 -> ctx.getString(R.string.pull_none)
                else -> ctx.getString(R.string.pull_n, n)
            }
            delay(3000)
            pullLine = null
        }
    }
    /** Say something under the tabs for a few seconds */
    fun flash(text: String) {
        scope.launch { pullLine = text; delay(3000); if (pullLine == text) pullLine = null }
    }
    fun clear(ids: Set<String>) {
        undo = ctx.app.letters.remove(ids)
        picked = emptySet()
        sheetId = null
    }
    val pickedLetters = letters.filter { it.id in picked }

    // Who it goes to. The devices are asked for when there is a reason (another device exists, the panel opens, the sent list shows), not on a timer
    val peers = ctx.app.peers
    val peerState by peers.state.collectAsState()
    val defaultTo by peers.defaultTo.collectAsState()
    val receivers = peers.receivers(peerState.peers)
    val selfId = ctx.app.store.deviceId
    var sheet by remember { mutableStateOf<SheetMode?>(null) }
    var sheetBusy by remember { mutableStateOf(false) }
    var sheetError by remember { mutableStateOf<String?>(null) }
    val newest = sent.filter { it.failure == null }.maxByOrNull { it.at }
    LaunchedEffect(resumed, me?.devicesUsed) {
        // Coming back while the last thing sent had not arrived: that is what the person comes to see
        val open = newest != null && deliveryOf(newest, peerState.peers, selfId)?.complete == false
        if ((me?.devicesUsed ?: 0) > 1) peers.refresh(maxAgeMs = if (open) 10_000 else 300_000)
    }
    // Something came from a device this phone has not heard of yet: its name is asked for once
    LaunchedEffect(received.firstOrNull()?.id) {
        val by = received.firstOrNull()?.by
        if (by != null && peerState.peers.orEmpty().none { it.id == by }) peers.refresh(maxAgeMs = 60_000)
    }
    LaunchedEffect(showSent) { if (showSent && (me?.devicesUsed ?: 0) > 1) peers.refresh(maxAgeMs = 60_000) }
    LaunchedEffect(sheet) { if (sheet != null) peers.refresh(maxAgeMs = 15_000) }
    // Just sent: look a few times whether it has arrived, so its line turns to "has it" while the person is still here. Only with this
    // screen in front, and no more once everyone has it or the last look is over: never a timer that goes on
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(newest?.id, newest?.seqs) {
        val l = newest ?: return@LaunchedEffect
        if (System.currentTimeMillis() - l.at > DELIVERY_WATCH_MS) return@LaunchedEffect
        var waited = 0L
        for (look in DELIVERY_LOOKS_MS) {
            delay(look - waited)
            waited = look
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) continue
            if (deliveryOf(l, peers.state.value.peers, selfId)?.complete == true) break
            peers.refresh()
        }
    }
    ops.onResend = { l ->
        when (resendAvail(l, System.currentTimeMillis(), receivers.size)) {
            ResendAvail.OK -> { sheetError = null; sheet = SheetMode.Resend(l) }
            ResendAvail.EXPIRED -> ops.note(l.id, R.string.st_resend_expired)
            ResendAvail.NONE -> {}
        }
    }
    val pullState = rememberPullToRefreshState()

    Box(Modifier.fillMaxSize().background(c.ground)) {
    PullToRefreshBox(
        isRefreshing = pulling, onRefresh = { if (!selecting) pullList() }, state = pullState,
        modifier = Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
        // No floating capsule: what pulling shows is a row between the tabs and the list (see below), where the list itself opens up
        indicator = {},
    ) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = if (selecting) 110.dp else 28.dp),
    ) {
        if (!selecting) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Brand()
                // What the account is, in a line next to the name; a free account with paying on offer has the pill instead, in the same place
                val offering = BuildConfig.PAYMENTS && ctx.app.plans.offering && me?.paid == false
                val holdsPill = BuildConfig.PAYMENTS && ctx.app.plans.offering && (me == null || me?.paid == false)
                Spacer(Modifier.width(8.dp))
                when {
                    holdsPill -> Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        val m = me
                        if (m == null) {
                            // Until the plan is known the pill's place is held, so it does not pop in and push things
                            Box(Modifier.size(width = 84.dp, height = 34.dp).clip(RoundedCornerShape(17.dp)).border(1.5.dp, c.line, RoundedCornerShape(17.dp)))
                        } else if (offering) {
                            // Where an upgrade starts with nothing pressing: it says what lifetime costs (when the service lists it) and opens the
                            // plans. It moves only while something is close (see Moments.pressure), and only a few times
                            val prices = pricesOf(ctx.app.plans.catalog.value, open = true)
                            val label = prices.life?.let { stringResource(R.string.mo_pill_life, it) } ?: stringResource(R.string.action_upgrade)
                            PlanChip(label, moving = pressing, action = stringResource(R.string.chip_upgrade_label)) { go(Screen.Plans(from = UpgradeFrom.PILL)) }
                        }
                    }
                    me == null -> Spacer(Modifier.weight(1f))
                    // Paid, or free with no upgrade on offer (a store build): the same line, and it opens the plan and usage page. A small
                    // arrow says it can be pressed; the touch area is 48 dp high though the pill looks 32
                    else -> me?.let {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            PlanLine(
                                stringResource(R.string.plan_line, stringResource(if (it.paid) R.string.label_paid else R.string.label_free), peers.count(peerState, it.devicesUsed, ctx.app.store.meAt), it.devicesLimit),
                                action = stringResource(R.string.label_plan),
                            ) { go(Screen.Plans(from = UpgradeFrom.PILL)) }
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))     // the pill and the gear are two targets: far enough apart that one finger picks one
                LinkAction({ go(Screen.Settings) }, Modifier.offset(x = 10.dp), icon = Icons.Gear, name = stringResource(R.string.label_settings), iconSize = 26.dp, minSize = 48.dp)
            }
            buy.error?.let { ErrorLine(errorText(it), Modifier.padding(bottom = 10.dp)) }
            // One note at the top at a time, in this order: a limit met / the paid plan ending / the trial / a limit close (the card, see
            // Moments), then what changed about the devices, then what was just copied, then setup left undone. The rest wait until
            // the one showing is put away, so the envelope is never pushed down the screen by a pile of them
            val peersNote by ctx.app.peers.note.collectAsState()
            val cardShown = card != null && me != null
            val noteShown = !cardShown && targetsNoteText(peersNote) != null
            val offerShown = !cardShown && !noteShown && offer != null
            card?.let { k ->
                me?.let { m ->
                    HomeMomentCard(k, m, momentsNow, onDismiss = { moments.dismiss(k); cardTick++ }, go = go, buy = buy, modifier = Modifier.padding(bottom = 10.dp))
                }
            }
            if (noteShown) TargetsNote(peersNote)

            SetupTips(resumed, show = !cardShown && !noteShown && !offerShown)

            // Copied something before opening dropit: one tap sends it. A quiet slip; the stamp stays the main button
            if (offerShown && offer != null) {
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(3.dp)).background(c.paper).border(1.dp, c.line, RoundedCornerShape(3.dp))
                        .padding(start = 12.dp, end = 6.dp, top = 9.dp, bottom = 2.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Glyph(Icons.Copy, c.dim, size = 14.dp)
                        Txt(stringResource(R.string.label_clip_new).uppercase(), label(13.sp, tracking = .06.em), c.dim)
                    }
                    Txt(offer.preview, sans(14.sp, lineHeight = 20.sp), c.ink, Modifier.padding(top = 3.dp, end = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        LinkAction({ onOfferDone(offer) }, text = stringResource(R.string.dismiss))
                        Spacer(Modifier.width(4.dp))
                        // A sensitive one has no one-tap send: its words are not even here to send
                        if (!offer.sensitive) Btn(stringResource(R.string.send_this), {
                            val o = offer
                            // Gone once it is in; if it fails it stays, with the reason in the envelope, to try again
                            send(Inbound(text = o.text, streams = listOfNotNull(o.uri?.toString()))) { onOfferDone(o) }
                        }, small = true, enabled = !busy)
                    }
                }
            }

            Envelope(Modifier.fillMaxWidth(), transit = busy, padding = androidx.compose.foundation.layout.PaddingValues(10.dp)) {
                val nothing = draft.text.isBlank() && files.isEmpty()
                fun sendNow(to: Targets?) {
                    // Sent: the envelope empties, ready for the next one
                    send(Inbound(text = draft.text.toString(), streams = files.map { it.uri.toString() }, shots = files.filter { Shots.isShot(ctx, it.uri) }.map { it.uri.toString() }.toSet()), to) {
                        written.clear(ctx)
                    }
                }
                // The place to write (108 dp high at least, up to about six lines and then it scrolls inside) and the send block beside it, the
                // same height. Written past what that shows, in a column this narrow, the block goes under it and the writing has the whole width
                val pickNow = Pick.forSending(receivers, defaultTo)
                val choice = Targets.of(defaultTo, receivers)
                // For the moment the button is green it says where this one went, not where the next one goes. Several devices: how many, the
                // line under the block has their names
                val said = (outcome as? Outcome.Sent)?.went?.takeIf { justSent != null }
                val ids = said?.ids ?: if (pickNow.isAll) emptyList() else choice.ids
                val dest = if (!canChoose(receivers)) null else Dest(
                    when {
                        ids.isEmpty() -> TargetWords.All
                        ids.size == 1 && (said ?: choice).names.size == 1 -> TargetWords.Names(buttonName((said ?: choice).names[0], receivers))
                        else -> TargetWords.Count(ids.size)
                    },
                    ids.size.takeIf { it > 0 } ?: receivers.size,
                )
                ComposeRow(draft, 8.dp, Modifier.fillMaxWidth(), field = {
                    BasicTextField(
                        state = draft,
                        modifier = Modifier.fillMaxWidth().focusRequester(writing).contentReceiver(
                            // A picture pasted or dropped in from the keyboard becomes a file to send
                            ReceiveContentListener { content ->
                                if (!content.hasMediaType(MediaType.Image)) content
                                else content.consume { item -> item.uri?.let { files += ctx.describe(it); true } ?: false }
                            },
                        ),
                        textStyle = sans(15.sp, lineHeight = 22.5.sp).copy(color = c.ink),
                        cursorBrush = SolidColor(c.red),
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 6),
                        decorator = { field ->
                            Row(Modifier.fillMaxWidth().dashed(c.line).heightIn(min = 108.dp).padding(start = 12.dp), verticalAlignment = Alignment.Top) {
                                Box(Modifier.weight(1f).padding(vertical = 15.dp)) {
                                    if (draft.text.isEmpty()) Txt(stringResource(R.string.compose_hint), sans(15.sp, lineHeight = 22.5.sp), c.dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    field()
                                }
                                // Attaching sits inside the place to write, at its bottom corner, where the eye already is; the camera above it, so
                                // the writing keeps its width
                                Column(Modifier.align(Alignment.Bottom)) {
                                    if (hasCamera) LinkAction({ takePhoto() }, icon = Icons.Camera, name = stringResource(R.string.take_photo), iconSize = 22.dp, minSize = 48.dp, enabled = !busy)
                                    LinkAction({ pick.launch(arrayOf("*/*")) }, icon = Icons.Clip, name = stringResource(R.string.attach), iconSize = 22.dp, minSize = 48.dp, enabled = !busy)
                                }
                            }
                        },
                    )
                }, button = { under ->
                    SplitSend(
                        busy, dest,
                        onSend = { sendNow(null) },
                        onChoose = { sheetError = null; sheet = SheetMode.Send },
                        sentText = justSent,
                        progress = if (busy) (if (uploaded != null) uploaded / 100f else if (progress.second > 1) progress.first.coerceAtLeast(0).toFloat() / progress.second else -1f) else null,
                        wide = under,
                    )
                })
                // The panel for this one send (see TargetSheet): the default is ticked; nothing goes until its button is pressed
                if (sheet == SheetMode.Send) TargetSheet(
                    SheetMode.Send, peerState, receivers, defaultTo, busy = false, error = null,
                    nothingToSend = nothing,
                    onSubmit = { targets -> sheet = null; sendNow(targets) },
                    onOpenDefault = { go(Screen.Devices) },
                    onRetryLoad = { scope.launch { peers.refresh() } },
                    onDismiss = { sheet = null },
                )
                if (files.isNotEmpty()) {
                    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (f in files.toList()) {
                            Row(
                                Modifier.clip(RoundedCornerShape(6.dp)).background(c.paper).border(1.dp, c.line, RoundedCornerShape(6.dp)).padding(start = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Txt(f.name, sans(12.sp), c.ink, Modifier.widthIn(max = 150.dp), maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                                f.size?.let { Txt(fileSize(it), mono(11.sp), c.dim, Modifier.padding(start = 6.dp)) }
                                LinkAction({ removeFile(f) }, icon = Icons.X, name = stringResource(R.string.remove_file, f.name), enabled = !busy)
                            }
                        }
                    }
                }
                shotNote?.let { Txt(it, sans(12.sp, lineHeight = 17.sp), c.dim, Modifier.padding(top = 6.dp)) }
                val line = when {
                    busy && progress.second > 1 -> stringResource(R.string.sending_n, progress.first.coerceAtLeast(1), progress.second) + (uploaded?.let { " $it%" } ?: "")
                    uploaded != null -> stringResource(R.string.sending_pct, uploaded)
                    // Also one this screen did not start, or left and came back to: a big file takes long enough to look again
                    busy || going > 0 -> stringResource(R.string.sending)
                    else -> null
                }
                line?.let { Txt(it, sans(12.sp), c.dim, Modifier.padding(top = 6.dp)) }
                if (line == null && !nothing && dest != null && !pickNow.isAll && choice.ids.size > 1) Txt(stringResource(R.string.goes_to, targetNames(choice)), sans(12.sp, lineHeight = 17.sp), c.dim, Modifier.padding(top = 6.dp))
                when (val o = outcome) {
                    is Outcome.Sent -> {
                        val went = o.went?.takeIf { dest != null }
                        Txt(if (went != null) stringResource(R.string.went_to, targetNames(went), o.clock) else o.line, sans(12.sp, FontWeight.SemiBold, lineHeight = 17.sp), c.navy, Modifier.padding(top = 6.dp))
                        // It went somewhere else than the default: where the next one goes, and one press that keeps this choice (on this phone only)
                        // The answer keeps the height of the line it replaces, so the list below does not move under the finger
                        if (o.kept) Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) { Txt(stringResource(R.string.default_kept), sans(12.sp, lineHeight = 17.sp), c.dim, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                        else if (went != null && went.ids.toSet() != choice.ids.toSet()) Row(verticalAlignment = Alignment.CenterVertically) {
                            // Long names take two lines beside the link, never a line of their own: the height stays what it is after the press
                            Txt(stringResource(R.string.next_goes_to, targetNames(choice)), sans(12.sp, lineHeight = 17.sp), c.dim, Modifier.weight(1f, fill = false), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            LinkAction({
                                val ids = keptDefault(went, receivers)
                                if (ids == null) scope.launch { peers.refresh() } else { peers.setDefault(ids); outcome = o.copy(kept = true) }
                            }, text = stringResource(R.string.make_default), color = c.navy, minSize = 48.dp)
                        }
                        for (x in o.extra) Txt(x, sans(12.sp, lineHeight = 17.sp), c.dim)
                        // What did not go is not part of the receipt above: its own red card, with the way past a size limit when there is one
                        if (o.problems.isNotEmpty()) NotSent(o.problems, big = o.big && upgradeOffered, onUpgrade = { go(Screen.Plans("file_size", UpgradeFrom.WALL)) }, opening = false, Modifier.padding(top = 10.dp))
                        o.near?.let { NearNote(it, momentsNow, go, Modifier.padding(top = 2.dp)) }
                    }
                    // Not while it goes after all: one line says how it stands
                    is Outcome.Waits -> if (line == null) Txt(o.line, sans(12.sp, FontWeight.SemiBold, lineHeight = 17.sp), c.navy, Modifier.padding(top = 6.dp))
                    is Outcome.Failed -> {
                        Returned(o.reasons, Modifier.padding(top = 12.dp))
                        if (o.upgrade != null && o.why == "file_size" && BuildConfig.PAYMENTS && LocalContext.current.app.plans.offering) {
                            Txt(stringResource(R.string.too_large_paid, ctx.app.plans.paid.fileMB), sans(13.sp, lineHeight = 19.sp), c.dim, Modifier.padding(top = 8.dp))
                        }
                        // What was written is still here, with one thing to do. Where the devices it was addressed to are gone, that is sending it to
                        // everyone (the default is everyone by then, so "Try again" beside it would do the same); else it is "Try again". A limit a paid plan lifts has its own button below
                        if (o.upgrade == null) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (o.why == "target") Btn(stringResource(R.string.action_send_all), { sendNow(Targets.ALL) }, Modifier.weight(1f), solid = true, enabled = !busy)
                            else Btn(stringResource(R.string.action_retry), { sendNow(null) }, Modifier.weight(1f), enabled = !busy)
                        }
                        if (o.upgrade != null && BuildConfig.PAYMENTS && LocalContext.current.app.plans.offering) {
                            Btn(upgradeWord(o.why), { go(Screen.Plans(o.why, UpgradeFrom.WALL)) }, Modifier.fillMaxWidth().padding(top = 10.dp), solid = true)
                        }
                    }
                    null -> {}
                }
            }

        }

        if (selecting) {
            SelectHeader(picked.size, picked.size >= shown.size, onExit = { picked = emptySet() }, onAll = { picked = shown.map { it.id }.toSet() })
        } else {
            ListTabs(showSent, received.size, sent.size, sentDot, { showSent = it }, Modifier.padding(top = 14.dp))
            // Between the tabs and the list: pulling opens this row (an arrow, then a spinner while it asks), and the answer stays in it for a few seconds
            val pullF = pullState.distanceFraction
            if (pulling || pullF > 0f) {
                val ready = pullF >= 1f
                Row(
                    Modifier.fillMaxWidth().height(if (pulling) 40.dp else (40.dp * pullF.coerceAtMost(1.2f))).clipToBounds(),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (pulling) xyz.smart_kits.dropit.ui.kit.Spinner(c.navy, 16.dp) else Glyph(Icons.Up, c.navy, Modifier.rotate(if (ready) 0f else 180f), size = 16.dp)
                    Spacer(Modifier.width(8.dp))
                    Txt(
                        stringResource(when { pulling -> R.string.pulling; ready -> R.string.pull_release; else -> R.string.pull_hint }),
                        sans(12.5.sp, FontWeight.SemiBold), c.navy, maxLines = 1,
                    )
                }
            } else {
                pullLine?.let { Txt(it, sans(12.5.sp), c.dim, Modifier.fillMaxWidth().padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, align = TextAlign.Center) }
            }
        }
        // Files wait for a tap (each one counts against the day's downloads): how many there are, and all of them at once
        if (!selecting && !showSent) {
            val waiting = filesWaiting(received, now, ops.saving)
            if (waiting > 0 && android.os.Build.VERSION.SDK_INT >= 29) Row(   // saving needs Android 10
                Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Txt(pluralStringResource(R.plurals.files_waiting, waiting, waiting), sans(12.5.sp, FontWeight.SemiBold), c.ink, Modifier.weight(1f), maxLines = 2)
                LinkAction({ ops.saveAll(received) }, text = stringResource(R.string.files_get_all), color = c.navy, minSize = 48.dp)
            }
        }
        if (shown.isEmpty()) {
            ListEmpty(showSent, alone = (me?.devicesUsed ?: 0) <= 1, onAddDevice = { go(Screen.AddDevice) })
        } else {
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (l in shown) key(l.id) {
                    LetterRow(
                        l, now, ops, upgrade = if (upgradeOffered) { why -> go(Screen.Plans(why, UpgradeFrom.WALL)) } else null,
                        keptNote = l.id == keptNoteId,
                        picked = if (selecting) l.id in picked else null,
                        devices = peerState, selfId = selfId,
                        onOpen = { sheetId = l.id },
                        onPick = { picked = if (l.id in picked) picked - l.id else picked + l.id },
                        onClear = { clear(setOf(l.id)) },
                    )
                }
            }
        }
    }
    }
    if (selecting) {
        SelectDock(
            canCopy = pickedLetters.any { it.text != null },
            canSave = pickedLetters.any { l -> !l.mine && l.files.any { it.state(now) == FileState.AVAILABLE } },
            canShare = pickedLetters.any { l -> l.text != null || (!l.mine && l.files.any { it.state(now) != FileState.EXPIRED }) },
            onCopy = { ops.copyTexts(pickedLetters); picked = emptySet() },
            onSave = {
                pickedLetters.filter { l -> !l.mine && l.files.any { it.state(now) == FileState.AVAILABLE } }.forEach(ops::saveAll)
                picked = emptySet()
            },
            onShare = { ops.share(pickedLetters); picked = emptySet() },
            onClear = { clear(picked) },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        )
    }
    undo?.let { gone ->
        UndoToast(
            gone.size, gone.sumOf { l -> if (l.mine) 0 else l.files.count { it.state(now) == FileState.AVAILABLE } },
            onUndo = { ctx.app.letters.restore(gone); undo = null },
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
        )
    }
    letters.firstOrNull { it.id == sheetId }?.let { l ->
        LetterSheet(l, now, ops, resendAvail(l, now, receivers.size), onDismiss = { sheetId = null }, onClear = { clear(setOf(l.id)) })
    }
    // Sending a letter again: nothing is ticked, each device says where it stands
    (sheet as? SheetMode.Resend)?.let { mode ->
        TargetSheet(
            mode, peerState, receivers, defaultTo, busy = sheetBusy, error = sheetError, nothingToSend = false,
            onSubmit = { targets ->
                sheetBusy = true; sheetError = null
                scope.launch {
                    when (val r = Resend(ctx).run(mode.letter, targets)) {
                        is Resend.Result.Done -> {
                            sheet = null
                            // The new letter is at the top of the list of what was sent
                            showSent = true
                            flash(ctx.getString(if (r.already) R.string.resend_already else R.string.resend_done, targetText(ctx, targets)))
                        }
                        is Resend.Result.Failed -> sheetError = r.text
                    }
                    sheetBusy = false
                    me = ctx.app.account.me()
                }
            },
            onOpenDefault = {},
            onRetryLoad = { scope.launch { peers.refresh() } },
            onDismiss = { if (!sheetBusy) sheet = null },
        )
    }
    }
}


/** What the upgrade button says, by what was hit: what the paid plan gives for exactly that */
@Composable
internal fun upgradeWord(why: String?): String {
    val paid = LocalContext.current.app.plans.paid   // the service's numbers when it has answered
    return when (why) {
        "per_day" -> stringResource(R.string.up_per_day, paid.perDay)
        "file_size" -> stringResource(R.string.up_file_size, paid.fileMB)
        "space" -> stringResource(R.string.up_space, Plans.space(paid.spaceMB))
        "queue" -> stringResource(R.string.up_queue, paid.queue)
        "devices" -> stringResource(R.string.up_devices, paid.devices)
        "realtime" -> stringResource(R.string.up_realtime)
        "uploads" -> stringResource(R.string.up_uploads)
        "downloads" -> stringResource(R.string.up_downloads, paid.downloads)
        "busy" -> stringResource(R.string.up_busy)
        "kept" -> stringResource(R.string.up_kept, paid.days)
        else -> stringResource(R.string.up_generic)
    }
}

/** Lines of writing the box shows at its usual height; one more and the send block moves under it */
internal const val LINES_BESIDE = 3
/** A column of writing at least this wide is comfortable beside the block however long it gets (a phone on its side, a tablet), in dp */
internal const val WIDE_ENOUGH_DP = 320f
/** Longer than this is many lines in any column narrower than that: not worth laying out to count them */
private const val SURELY_LONG = 400

/** Whether the send block goes under the writing: the column beside it is narrow, and what is written has outgrown it */
internal fun blockUnder(columnDp: Float, length: Int, lines: () -> Int): Boolean =
    columnDp < WIDE_ENOUGH_DP && (length > SURELY_LONG || lines() > LINES_BESIDE)

/**
 * The writing box and the send block: side by side, the block as tall as the box; or, once the writing has outgrown the narrow column that
 * leaves it ([blockUnder]), the block across the whole width under it. Which one is always worked out from the narrow column, so it does
 * not go back and forth when the box gets wider. Both stay the same two parts, so the keyboard stays up through the change.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComposeRow(
    draft: androidx.compose.foundation.text.input.TextFieldState, gap: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier,
    field: @Composable () -> Unit, button: @Composable (under: Boolean) -> Unit,
) = androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    // What the box keeps for itself: the space before the writing and the two buttons at its end
    val column = maxWidth - xyz.smart_kits.dropit.ui.kit.sendBlockWidth() - gap - 60.dp
    val style = sans(15.sp, lineHeight = 22.5.sp)
    val text = draft.text
    val lines = remember(text.toString(), column, density, style) {
        if (column.value >= WIDE_ENOUGH_DP || text.length > SURELY_LONG) 0
        else measurer.measure(text.toString(), style, constraints = androidx.compose.ui.unit.Constraints(maxWidth = with(density) { column.roundToPx() }.coerceAtLeast(1))).lineCount
    }
    val under = blockUnder(column.value, text.length) { lines }
    // Under the box the block could end up behind the keyboard: the two are brought into view together when it moves there or the keyboard comes up
    val whole = remember { BringIntoViewRequester() }
    val typing = WindowInsets.isImeVisible
    LaunchedEffect(under, typing, lines.coerceAtMost(6)) { if (under && typing) { delay(300); whole.bringIntoView() } }
    val bar = 52.dp + 12.dp * (density.fontScale - 1f).coerceIn(0f, 1f)
    androidx.compose.ui.layout.Layout(content = { field(); button(under) }, modifier = Modifier.fillMaxWidth().bringIntoViewRequester(whole)) { ms, c ->
        val g = gap.roundToPx()
        val w = c.maxWidth
        if (under) {
            val f = ms[0].measure(androidx.compose.ui.unit.Constraints(w, w))
            val b = ms[1].measure(androidx.compose.ui.unit.Constraints.fixed(w, bar.roundToPx()))
            return@Layout layout(w, f.height + g + b.height) { f.place(0, 0); b.place(0, f.height + g) }
        }
        // The block's width is its own; the box has the rest
        val bw = ms[1].maxIntrinsicWidth(0)
        val fw = (w - bw - g).coerceAtLeast(0)
        val f = ms[0].measure(androidx.compose.ui.unit.Constraints(fw, fw))
        val h = f.height
        val b = ms[1].measure(androidx.compose.ui.unit.Constraints(minWidth = 0, maxWidth = bw.coerceAtLeast(0), minHeight = h, maxHeight = h))
        layout(w, h) { f.place(0, 0); b.place(w - b.width, 0) }
    }
}

/** What of a send did not go (files over the limit, unreadable ones), apart from the receipt of what did: a red card of its own */
@Composable
private fun NotSent(lines: List<String>, big: Boolean, onUpgrade: () -> Unit, opening: Boolean, modifier: Modifier = Modifier) {
    val c = ink
    val shape = RoundedCornerShape(10.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(c.red.copy(alpha = .08f)).border(1.dp, c.red.copy(alpha = .5f), shape).padding(12.dp)) {
        for (x in lines) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            Glyph(Icons.Alert, c.red, Modifier.padding(top = 2.dp), size = 16.dp)
            Txt(x, sans(13.sp, lineHeight = 19.sp), c.ink, Modifier.weight(1f))
        }
        if (big) {
            Txt(stringResource(R.string.too_large_paid, LocalContext.current.app.plans.paid.fileMB), sans(12.5.sp, lineHeight = 18.sp), c.dim, Modifier.padding(top = 8.dp))
            Btn(upgradeWord("file_size"), onUpgrade, Modifier.fillMaxWidth().padding(top = 8.dp), solid = true, loading = opening)
        }
    }
}

/** Something about the default devices that the person has not been told yet: some were removed, or all of them were */
@Composable
private fun TargetsNote(note: String?) {
    val ctx = LocalContext.current
    val text = targetsNoteText(note) ?: return
    Tip(text, Modifier.padding(bottom = 10.dp), onDismiss = { ctx.app.peers.noteRead() })
}

/** The words for what changed about the devices a send goes to; null when there is nothing to say */
@Composable
private fun targetsNoteText(n: String?): String? = when {
    n == null -> null
    n == "reset" -> stringResource(R.string.dt_note_reset)
    n.startsWith("removed:") -> n.removePrefix("removed:").toIntOrNull().let { k -> pluralStringResource(R.plurals.dt_note_removed, k ?: 1, k ?: 1) }
    else -> null
}

/**
 * Setup left undone, one line each, under the header: gone once done, or once waved away. The system does
 * not let an app change these itself.
 */
@Composable
private fun SetupTips(resumed: Int, show: Boolean = true) {
    val ctx = LocalContext.current
    val store = ctx.app.store
    var tileAdded by remember(resumed) { mutableStateOf(store.tileAdded) }
    var tileManual by remember { mutableStateOf(android.os.Build.VERSION.SDK_INT < 33) }
    var tileHidden by remember { mutableStateOf(store.tipHidden("tile")) }
    // Checked again each time the screen comes back: the person may have just changed it in settings
    val background = remember(resumed) { ctx.app.runsInBackground }
    var backgroundHidden by remember { mutableStateOf(store.tipHidden("background")) }

    // One at a time: the quick-settings tile first, then running in the background
    val tileTip = show && !tileAdded && !tileHidden
    if (tileTip) {
        Tip(
            stringResource(if (tileManual) R.string.tip_tile_manual else R.string.tip_tile), Modifier.padding(bottom = 10.dp),
            action = if (tileManual) null else stringResource(R.string.tip_tile_add),
            onAction = {
                ctx.requestTile { answer ->
                    when (answer) {
                        TileAsk.ADDED -> { store.tileAdded = true; tileAdded = true }
                        // Said no, or the system would not ask: the by-hand steps show, and the line can be waved away
                        TileAsk.DECLINED, TileAsk.UNAVAILABLE -> tileManual = true
                    }
                }
            },
            onDismiss = { store.hideTip("tile"); tileHidden = true },
        )
    }
    // The phones that freeze apps off screen: there the setting is what lets a share go without waiting. Elsewhere it is in the settings only
    val backgroundTip = show && !tileTip && !background && !backgroundHidden && ctx.app.cardNeeded
    if (backgroundTip) {
        Tip(
            stringResource(R.string.tip_background), Modifier.padding(bottom = 10.dp),
            action = stringResource(R.string.tip_background_allow), onAction = { ctx.app.askRunInBackground(ctx) },
            onDismiss = { store.hideTip("background"); backgroundHidden = true },
        )
    }
    // Writes requests in notifications: they can be written over the app itself, where this build may have the permission for it
    var overlayHidden by remember { mutableStateOf(store.tipHidden("overlay")) }
    val overlayTip = remember(resumed) { store.askedFromNote && xyz.smart_kits.dropit.entry.Overlay.available && !xyz.smart_kits.dropit.entry.Overlay.canDraw(ctx) }
    if (show && !tileTip && !backgroundTip && overlayTip && !overlayHidden) {
        Tip(
            stringResource(R.string.tip_overlay), Modifier.padding(bottom = 10.dp),
            action = stringResource(R.string.tip_overlay_allow), onAction = { runCatching { ctx.startActivity(xyz.smart_kits.dropit.entry.Overlay.permissionIntent(ctx)) } },
            onDismiss = { store.hideTip("overlay"); overlayHidden = true },
        )
    }
}

private fun Context.fileUri(f: LetterFile): Uri? = f.saved?.let(Uri::parse)

/** True when something took it */
internal fun Context.openSaved(f: LetterFile): Boolean {
    val uri = fileUri(f) ?: return false
    return runCatching {
        startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, f.mime ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}

/**
 * Saved files to another app: one as it is, several as a set (with their words alongside, when the drop had any).
 * The type is the files' own when they agree, their kind (all pictures) when only the kind does, else anything.
 */
internal fun Context.shareFiles(files: List<LetterFile>, text: String? = null): Boolean {
    val uris = files.mapNotNull(::fileUri)
    if (uris.isEmpty()) return false
    val mimes = files.map { it.mime ?: "*/*" }.distinct()
    val type = when {
        mimes.size == 1 -> mimes[0]
        mimes.map { it.substringBefore('/') }.distinct().size == 1 -> mimes[0].substringBefore('/') + "/*"
        else -> "*/*"
    }
    val send = (if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris)))
        .setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if (text != null) send.putExtra(Intent.EXTRA_TEXT, text)
    return runCatching { startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
}

/** The picture itself on the clipboard, to paste into another app */
internal fun Context.copyImage(f: LetterFile): Boolean {
    val uri = fileUri(f) ?: return false
    if (!app.downloader.stillThere(f.saved!!)) return false
    if (!runCatching { getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newUri(contentResolver, "dropit", uri)) }.isSuccess) return false
    app.store.clipSeen = System.currentTimeMillis()
    return true
}

/**
 * True when something took the address. Only http(s) addresses are opened ([canOpenLink]): what another device called a link, or an
 * address the service gave back, is looked at before it is handed to the system. [httpsOnly]: for an address the service hands back to
 * be opened (a checkout), which is secure or nothing.
 */
internal fun Context.openLink(url: String, httpsOnly: Boolean = false): Boolean {
    if (!canOpenLink(url, httpsOnly)) return false
    return runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
}

/**
 * Put words on the clipboard. False when the system would not take them (a very long text does not fit through to the clipboard
 * service): the caller says so, and no state is changed.
 */
internal fun Context.copy(text: String): Boolean {
    if (!runCatching { getSystemService(ClipboardManager::class.java).setPrimaryClip(sensitiveClip(text)) }.isSuccess) return false
    // What dropit itself put there is not offered back as "new on your clipboard"
    app.store.clipSeen = System.currentTimeMillis()
    return true
}

internal fun Context.shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Whether the app that put this on the clipboard said it is sensitive (a password, a code): Android 13 and newer carry the mark */
internal fun android.content.ClipDescription.isSensitive(): Boolean =
    android.os.Build.VERSION.SDK_INT >= 33 && runCatching { extras?.getBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, false) }.getOrNull() == true

/** Text for the clipboard that the system keeps out of its on-screen preview (Android 13 and newer): what arrived is the person's own, not for the screen to show */
internal fun sensitiveClip(text: String): ClipData = ClipData.newPlainText("dropit", text).also { clip ->
    if (android.os.Build.VERSION.SDK_INT >= 33) clip.description.extras = android.os.PersistableBundle().apply { putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true) }
}

/** The plan and device count at the top of the home screen, as a quiet pill with an arrow: it opens the plan and usage page */
@Composable
private fun PlanLine(text: String, action: String, onClick: () -> Unit) {
    val c = ink
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClickLabel = action, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.clip(shape).background(c.tile).defaultMinSize(minHeight = 32.dp).padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Txt(text, sans(12.5.sp, FontWeight.SemiBold).copy(fontFeatureSettings = "tnum"), c.navy, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Glyph(Icons.Chevron, c.navy, size = 14.dp)
        }
    }
}

/**
 * The way to upgrade at the top of the home screen: a pill in the brand blue that says what the first step costs, with a small arrow, and
 * opens the plans. It is still. Only while something is close ([moving]: the trial's card is up, the day's items are nearly used, a limit
 * was just met) the arrow rises a few times and stops; with the system's animations turned off it never moves. The pill looks 34 dp high
 * but its touch area is 48.
 */
@Composable
private fun PlanChip(text: String, moving: Boolean, action: String?, onClick: () -> Unit) {
    val c = ink
    val shape = RoundedCornerShape(17.dp)
    val still = reducedMotion()
    val rise = remember { Animatable(0f) }
    LaunchedEffect(moving, still) {
        if (moving && !still) {
            repeat(3) {
                rise.animateTo(-2.5f, tween(325, easing = FastOutSlowInEasing))
                rise.animateTo(2f, tween(325, easing = FastOutSlowInEasing))
            }
        }
        rise.animateTo(0f, tween(180))
    }
    Box(
        Modifier.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClickLabel = action, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.clip(shape).border(1.5.dp, c.navy, shape).defaultMinSize(minHeight = 34.dp).padding(start = 13.dp, end = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Txt(text, sans(13.sp, FontWeight.SemiBold), c.navy, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Glyph(Icons.Up, c.navy, Modifier.offset(y = rise.value.dp), size = 16.dp)
        }
    }
}
