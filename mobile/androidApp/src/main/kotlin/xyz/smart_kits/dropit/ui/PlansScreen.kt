package xyz.smart_kits.dropit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import xyz.smart_kits.dropit.BuildConfig
import xyz.smart_kits.dropit.Me
import xyz.smart_kits.dropit.R
import xyz.smart_kits.dropit.app
import xyz.smart_kits.dropit.shared.PlanLimits
import xyz.smart_kits.dropit.shared.fileSize
import xyz.smart_kits.dropit.shared.mb
import xyz.smart_kits.dropit.shared.Plans
import xyz.smart_kits.dropit.shared.SOURCE_URL
import xyz.smart_kits.dropit.ui.kit.Cta
import xyz.smart_kits.dropit.ui.kit.ErrorLine
import xyz.smart_kits.dropit.ui.kit.Icons
import xyz.smart_kits.dropit.ui.kit.LinkAction
import xyz.smart_kits.dropit.ui.kit.Meter
import xyz.smart_kits.dropit.ui.kit.Panel
import xyz.smart_kits.dropit.ui.kit.PanelRow
import xyz.smart_kits.dropit.ui.kit.PanelDivider
import xyz.smart_kits.dropit.ui.kit.Txt
import xyz.smart_kits.dropit.ui.theme.ink
import xyz.smart_kits.dropit.ui.theme.label
import xyz.smart_kits.dropit.ui.theme.sans
import java.text.DateFormat
import java.util.Date

/**
 * What the account uses and what each plan gives: one plain table, and — in the build from the website —
 * the lifetime plan as one card, with one big button at the bottom that opens the checkout in the browser. Arrived at from a limit that was just hit
 * ([why]), the top says which one and that row stands out.
 */
@Composable
fun PlansScreen(resumed: Int, why: String?, from: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = ink
    var me by remember { mutableStateOf<Me?>(null) }
    val buyer = rememberBuy()
    val error = buyer.error
    val opening = buyer.opening
    // What is on sale and for how much comes from the service; reading it here redraws this screen when it changes
    val plans = ctx.app.plans
    val cat = plans.catalog.value
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(resumed) { plans.refresh(); asked = true }
    val slowPlans = xyz.smart_kits.dropit.ui.kit.rememberSlow(cat == null && !asked)
    // Back from paying in the browser: the plan is asked for again, and the page changes by itself
    LaunchedEffect(resumed) {
        if (me == null) me = ctx.app.account.me(stale = true)
        me = ctx.app.account.me(fresh = true)
    }
    val paid = me?.paid == true
    // Only lifetime is on sale; the button at the bottom buys it
    val life = cat?.offer("life")
    val canBuy = BuildConfig.PAYMENTS && !paid && cat != null && cat.canBuy && life != null

    PageWithBar(
        stringResource(if (why != null && !paid) R.string.label_upgrade else R.string.label_plan), onBack,
        // 12-01 (user): no separate buy bar at the bottom any more — the lifetime card itself is the button (see PlanOption)
        bar = {},
    ) {
        if (why == null || paid) {
            Txt(stringResource(R.string.plan_head), label(30.sp, tracking = .01.em, lineHeight = 34.sp), c.ink, Modifier.padding(start = 2.dp, top = 6.dp))
            Txt(stringResource(R.string.plan_tagline), sans(15.sp, lineHeight = 21.sp), c.dim, Modifier.padding(start = 2.dp, top = 2.dp, bottom = 14.dp))
        }
        if (why != null && !paid) {
            val f = plans.free
            val p = plans.paid
            val (head, sub) = when (why) {
                "per_day" -> stringResource(R.string.why_per_day, f.perDay) to stringResource(R.string.why_per_day_sub, p.perDay)
                "file_size" -> stringResource(R.string.why_file_size, f.fileMB) to stringResource(R.string.why_file_size_sub, p.fileMB)
                "space" -> stringResource(R.string.why_space, Plans.space(f.spaceMB)) to stringResource(R.string.why_space_sub, Plans.space(p.spaceMB))
                "queue" -> stringResource(R.string.why_queue) to stringResource(R.string.why_queue_sub, p.queue)
                "devices" -> stringResource(R.string.why_devices, f.devices) to stringResource(R.string.why_devices_sub, p.devices)
                // Free real-time delivery is always on; the one time it stops is a busy day, until midnight UTC
                "realtime" -> stringResource(R.string.why_realtime) to stringResource(R.string.why_realtime_sub)
                "uploads" -> stringResource(R.string.why_uploads) to stringResource(R.string.why_uploads_sub)
                "downloads" -> stringResource(R.string.why_downloads, f.downloads) to stringResource(R.string.why_downloads_sub, p.downloads)
                "busy" -> stringResource(R.string.why_busy) to stringResource(R.string.why_busy_sub)
                "kept" -> stringResource(R.string.why_kept) to stringResource(R.string.why_kept_sub, pluralStringResource(R.plurals.plan_days, f.days, f.days), pluralStringResource(R.plurals.plan_days, p.days, p.days))
                else -> null to null
            }
            if (head != null) {
                Panel(Modifier.padding(bottom = 14.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Txt(head, sans(15.sp, FontWeight.SemiBold), c.ink)
                        Txt(sub!!, sans(13.sp, lineHeight = 18.sp), c.dim, Modifier.padding(top = 2.dp))
                    }
                }
            }
        } else {
            me?.let {
                Panel(Modifier.padding(bottom = 12.dp)) {
                    PanelRow(
                        stringResource(R.string.plan_space), sub = stringResource(R.string.plan_space_used, fileSize(it.bytesUsed), mb(it.bytesLimit)),
                        extra = { Meter(if (it.bytesLimit > 0) it.bytesUsed.toFloat() / it.bytesLimit else 0f) },
                    )
                }
                if (paid) {
                    val line = if (it.lifetime) stringResource(R.string.plan_paid_life)
                    else stringResource(R.string.plan_paid_until, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it.paidUntil ?: 0L)))
                    Txt(line, sans(13.sp, FontWeight.SemiBold), c.navy, Modifier.padding(bottom = 12.dp))
                }
            }
        }


        // Prices and paying only in the build from the website; a store build says what the limits are and stops
        if (BuildConfig.PAYMENTS && !paid) {
            if (cat == null && !asked) {
                // Not answered yet: what is coming has its place, instead of a line that says nothing is known
                xyz.smart_kits.dropit.ui.kit.LoadingRows(slowPlans, Modifier.padding(bottom = 14.dp), rows = 3)
            } else if (!canBuy) {
                // The service has not said what is on sale (nothing kept and it can't be reached), or says it is closed: no price tags, one line says so
                Txt(
                    stringResource(if (cat == null) R.string.buy_unknown else R.string.buy_closed),
                    sans(13.sp, lineHeight = 18.5.sp), c.dim, Modifier.padding(start = 4.dp, bottom = 14.dp),
                )
            } else {
                // Lifetime: the early-bird chip, then a red "limited-time surprise deal" line (the user's copy, 12-01);
                // no other price anywhere (no crossed-out price, no "will go up to")
                val price = Plans.money(life!!.cents, life.currency)
                PlanOption(
                    stringResource(R.string.tile_life_name), stringResource(R.string.tile_life_note), price,
                    chip = stringResource(R.string.plan_chip_early),
                    deal = stringResource(R.string.plan_deal_line),
                    action = stringResource(R.string.plan_buy_now),   // the price is already on the card; the bar says what a tap does
                    note = stringResource(R.string.buy_note),
                    loading = opening == "life",
                    onBuy = { buyer.start(from, why, "life") },
                )
                // Something to go by before paying, apart from the card so that a tap on it never buys
                LinkAction(
                    { ctx.openLink(SOURCE_URL) }, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp),
                    text = stringResource(R.string.buy_source), icon = Icons.Code, color = c.navy, minSize = 48.dp,
                )
                // A checkout that did not open says why right here, under the card, not at the bottom of the page out of sight
                error?.let { ErrorLine(errorText(it), Modifier.padding(bottom = 14.dp)) }
            }
        }

        PlanTable(plans.free, plans.paid, mine = if (paid) 2 else 1, bold = why.takeIf { !paid })

        // Only when there is no card above to put it under (paid, closed): the checkout error is shown with the card otherwise
        if (!canBuy) error?.let { ErrorLine(errorText(it), Modifier.padding(top = 12.dp)) }
    }
}

/**
 * The plan on sale as a card that is itself the buy button (12-01, user: "seen it, tap it, pay"): its name and what it comes to, the price
 * with the red deal line at the right, and a red bar along the bottom that says what tapping does — so it reads as something to press,
 * not a price tag. The whole card takes the tap, a pressed card darkens, and while the checkout is on its way the bar shows a spinner.
 * [chip]: a small blue tab on its edge (the early-bird sticker). There is one plan, so it is not a choice and has no selection mark.
 */
@Composable
private fun PlanOption(
    name: String, sub: String, price: String, chip: String?, deal: String? = null,
    action: String? = null, note: String? = null, loading: Boolean = false, onBuy: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val c = ink
    val shape = RoundedCornerShape(16.dp)
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().shadow(1.dp, shape).clip(shape).background(c.paper)
                .border(2.dp, c.navy, shape)
                .then(if (onBuy != null) Modifier.clickable(enabled = !loading, role = Role.Button, onClickLabel = action, onClick = onBuy) else Modifier),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Txt(name, sans(16.sp, FontWeight.Bold, lineHeight = 21.sp), c.ink)
                    Txt(sub, sans(12.5.sp, lineHeight = 17.sp), c.dim, Modifier.padding(top = 2.dp))
                }
                // The price, with the deal line in red right under it, inside the card
                Column(horizontalAlignment = Alignment.End) {
                    Txt(price, label(26.sp, tracking = .01.em), c.ink, maxLines = 1)
                    deal?.let { Txt(it, sans(12.5.sp, FontWeight.Bold, lineHeight = 16.sp), c.red, Modifier.padding(top = 2.dp), maxLines = 1) }
                }
            }
            if (action != null && onBuy != null) {
                // The card's own button: the same red as every buy button, inside the frame, so the box reads as pressable at a glance
                Cta(action, onBuy, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), red = true, loading = loading)
                note?.let { Txt(it, sans(11.5.sp, lineHeight = 15.sp), c.dim, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) }
            }
        }
        if (chip != null) {
            Txt(
                chip, sans(11.5.sp, FontWeight.Bold, lineHeight = 14.sp), Color.White,
                Modifier.align(Alignment.TopStart).padding(horizontal = 14.dp).offset(y = (-9).dp)
                    .clip(RoundedCornerShape(7.dp)).background(c.navy).padding(horizontal = 9.dp, vertical = 5.dp),
                maxLines = 1,
            )
        }
    }
}

/** Free and Paid side by side, a row per limit. `mine`: which column is the account's; `bold`: the limit just hit */
@Composable
private fun PlanTable(f: PlanLimits, p: PlanLimits, mine: Int, bold: String?) {
    val c = ink
    @Composable
    fun days(n: Int) = pluralStringResource(R.plurals.plan_days, n, n)
    // The order that matters most first: real-time delivery, how long things are kept, the room, then the counts
    val rows = listOf(
        Triple("realtime", stringResource(R.string.plan_row_realtime), (f.realtimeTrialDays?.let { stringResource(R.string.plan_first_days, it) } ?: stringResource(R.string.plan_always)) to stringResource(R.string.plan_always)),
        Triple("kept", stringResource(R.string.plan_row_kept), days(f.days) to days(p.days)),
        Triple("space", stringResource(R.string.plan_row_space), Plans.space(f.spaceMB) to Plans.space(p.spaceMB)),
        Triple("file_size", stringResource(R.string.plan_row_file), "${f.fileMB} MB" to "${p.fileMB} MB"),
        Triple("devices", stringResource(R.string.plan_row_devices), f.devices.toString() to p.devices.toString()),
        Triple("per_day", stringResource(R.string.plan_row_per_day), f.perDay.toString() to p.perDay.toString()),
        Triple("downloads", stringResource(R.string.plan_row_downloads), f.downloads.toString() to p.downloads.toString()),
    )
    Panel {
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(.38f))
            for (col in 1..2) {
                Box(Modifier.weight(.31f).padding(horizontal = 10.dp, vertical = 12.dp)) {
                    Txt(stringResource(if (col == 1) R.string.label_free else R.string.label_paid), sans(13.sp, FontWeight.Bold), if (col == mine) c.navy else c.dim)
                }
            }
        }
        for ((key, name, values) in rows) {
            PanelDivider()
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(.38f).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                    Txt(name, sans(14.sp, lineHeight = 18.sp), c.ink)
                }
                for (col in 1..2) {
                    val hit = key == bold && col == 2
                    Box(Modifier.weight(.31f).padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                        Txt(
                            if (col == 1) values.first else values.second,
                            sans(14.sp, if (col == 2 || hit) FontWeight.Bold else FontWeight.Normal, lineHeight = 18.sp).copy(fontFeatureSettings = "tnum"),
                            if (col == 2) c.navy else c.ink,
                        )
                    }
                }
            }
        }
    }
}
