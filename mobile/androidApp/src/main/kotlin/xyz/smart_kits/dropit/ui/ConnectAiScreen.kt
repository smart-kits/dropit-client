package xyz.smart_kits.dropit.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import xyz.smart_kits.dropit.R
import xyz.smart_kits.dropit.app
import xyz.smart_kits.dropit.shared.ASK_NONE
import xyz.smart_kits.dropit.shared.CONNECT_URL
import xyz.smart_kits.dropit.shared.DEFAULT_ENDPOINT
import xyz.smart_kits.dropit.shared.Meta
import xyz.smart_kits.dropit.shared.Requests
import xyz.smart_kits.dropit.ui.kit.ErrorLine
import xyz.smart_kits.dropit.ui.kit.Glyph
import xyz.smart_kits.dropit.ui.kit.Icons
import xyz.smart_kits.dropit.ui.kit.LinkAction
import xyz.smart_kits.dropit.ui.kit.Panel
import xyz.smart_kits.dropit.ui.kit.PanelDivider
import xyz.smart_kits.dropit.ui.kit.Txt
import xyz.smart_kits.dropit.ui.theme.ink
import xyz.smart_kits.dropit.ui.theme.mono
import xyz.smart_kits.dropit.ui.theme.sans

/** On the website: the installer for Claude desktop, and the guide an AI follows to set dropit up by itself */
private const val DESKTOP = "$DEFAULT_ENDPOINT/#ai-desktop"
private const val GUIDE = "$DEFAULT_ENDPOINT/ai-setup.txt"

/** How to add dropit to each AI app, saying first who can use that way. The one that also works on this phone comes first. What has to be typed can be sent to the computer. */
@Composable
fun ConnectAiScreen(onBack: () -> Unit) {
    Page(stringResource(R.string.label_connect_ai), onBack) {
        val say = stringResource(R.string.ai_say, stringResource(R.string.ai_say_example))
        val first = stringResource(R.string.ai_first)
        Panel(Modifier.padding(top = 8.dp)) {
            Way(stringResource(R.string.ai_claude_name), stringResource(R.string.ai_claude_sum), unfolded = true) {
                Notes(stringResource(R.string.ai_claude_who))
                Steps(stringResource(R.string.ai_claude_1), stringResource(R.string.ai_claude_2), stringResource(R.string.ai_claude_3))
                ToType(CONNECT_URL)
                Notes(say, stringResource(R.string.ai_cloud_note, "Anthropic"), stringResource(R.string.ai_claude_grey))
            }
            PanelDivider()
            Way(stringResource(R.string.ai_desktop_name), stringResource(R.string.ai_desktop_sum)) {
                Notes(stringResource(R.string.ai_desktop_who))
                Steps(stringResource(R.string.ai_desktop_1), stringResource(R.string.ai_desktop_2))
                ToType(DESKTOP)
                Notes(say, first, stringResource(R.string.ai_desktop_no))
            }
            PanelDivider()
            Way(stringResource(R.string.ai_apps_name), stringResource(R.string.ai_apps_sum)) {
                Notes(stringResource(R.string.ai_apps_who))
                Steps(stringResource(R.string.ai_apps_1), stringResource(R.string.ai_apps_2), stringResource(R.string.ai_apps_3))
                ToType(stringResource(R.string.ai_apps_tell, GUIDE))
                Notes(say, first, stringResource(R.string.ai_apps_node))
            }
            PanelDivider()
            Way(stringResource(R.string.ai_gpt_name), stringResource(R.string.ai_gpt_sum)) {
                Notes(stringResource(R.string.ai_gpt_who))
                Steps(stringResource(R.string.ai_gpt_1), stringResource(R.string.ai_gpt_2), stringResource(R.string.ai_gpt_3))
                ToType(CONNECT_URL)
                Notes(say, stringResource(R.string.ai_cloud_note, "OpenAI"))
            }
            PanelDivider()
            Way(stringResource(R.string.ai_auto_name), stringResource(R.string.ai_auto_sum)) {
                Notes(stringResource(R.string.ai_auto_who))
                Steps(stringResource(R.string.ai_auto_1), stringResource(R.string.ai_auto_2))
                ToType(stringResource(R.string.ai_auto_tell))
                Notes(stringResource(R.string.ai_auto_note))
            }
        }
    }
}

/** One way, folded except the first: what it is and what it is for; open, how it is set up */
@Composable
private fun Way(name: String, sum: String, unfolded: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val c = ink
    var open by rememberSaveable { mutableStateOf(unfolded) }
    val state = stringResource(if (open) R.string.state_open else R.string.state_folded)
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }.semantics { stateDescription = state }.heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Txt(name, sans(15.sp, FontWeight.Medium, lineHeight = 20.sp), c.ink)
                Txt(sum, sans(12.5.sp, lineHeight = 17.5.sp), c.dim, Modifier.padding(top = 1.dp))
            }
            Glyph(Icons.ChevronDown, c.dim, Modifier.rotate(if (open) 180f else 0f), size = 18.dp)
        }
        if (open) Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun Steps(vararg steps: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        steps.forEachIndexed { i, s ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Txt("${i + 1}", mono(13.sp, FontWeight.Bold), ink.dim, Modifier.widthIn(min = 10.dp).padding(top = 2.dp))
                Txt(s, sans(14.sp, lineHeight = 21.sp), ink.ink, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Notes(vararg notes: String) { for (n in notes) Txt(n, sans(12.5.sp, lineHeight = 18.5.sp), ink.dim) }

/** What has to be typed on the computer: to copy, or sent there the way anything else is */
@Composable
private fun ToType(text: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = ink
    var copied by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    val state by ctx.app.peers.state.collectAsState()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.ground).padding(start = 14.dp, end = 6.dp, top = 12.dp)) {
        androidx.compose.foundation.text.selection.SelectionContainer { Txt(text, mono(13.5.sp), c.ink, Modifier.padding(end = 8.dp)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.End)) {
            if (ctx.app.peers.receivers(state.peers).isNotEmpty()) LinkAction(
                {
                    if (!sending && !sent) {
                        sending = true; error = null
                        scope.launch {
                            val to = ctx.app.peers.defaultTo.value.ifEmpty { null }
                            try { ctx.app.client.send(Requests.ingestText("text", text, Meta(ask = ASK_NONE), System.currentTimeMillis(), to)); sent = true } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { error = e }
                            sending = false
                        }
                    }
                },
                text = stringResource(if (sent) R.string.ai_sent_over else R.string.ai_send_over), color = if (sent) c.dim else c.navy, minSize = 48.dp,
            )
            LinkAction({ copied = ctx.copy(text) }, text = stringResource(if (copied) R.string.copied else R.string.copy), color = c.navy, minSize = 48.dp)
        }
        error?.let { ErrorLine(errorText(it), Modifier.padding(bottom = 10.dp)) }
    }
}
