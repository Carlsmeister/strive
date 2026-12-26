package se.carlsmeister.strive.workout

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import se.carlsmeister.strive.ui.GlassMenu
import se.carlsmeister.strive.ui.MenuRow
import se.carlsmeister.strive.ui.MenuTitle
import se.carlsmeister.strive.ui.TextPrompt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.Rest
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.ShapeFull
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.theme.calm
import se.carlsmeister.strive.theme.glass
import se.carlsmeister.strive.theme.win
import se.carlsmeister.strive.ui.Accent
import se.carlsmeister.strive.ui.edge
import se.carlsmeister.strive.ui.panel
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.close
import strive.shared.generated.resources.custom_time
import strive.shared.generated.resources.free_rest
import strive.shared.generated.resources.notif_off
import strive.shared.generated.resources.rest
import strive.shared.generated.resources.rest_hint
import strive.shared.generated.resources.rest_longer
import strive.shared.generated.resources.rest_over
import strive.shared.generated.resources.rest_over_set
import strive.shared.generated.resources.rest_replaces
import strive.shared.generated.resources.rest_shorter
import strive.shared.generated.resources.rest_start
import strive.shared.generated.resources.skip

/**
 * The T5 rest card in glass (WO-06, MO-rest; Q7, Q17, K2): a ring that drains in amber, the time left, − and + by 15 s and Skip; teal and
 * pulsing for the last three seconds, lime once the rest is over. It only draws [rest]: [Resting] starts it, ends it and rings. A tap
 * beside its buttons stops at the card; [leaving], it takes no taps and lets them through to the rows under it. The Live Activity is
 * `StriveLive`'s (ADR 0013).
 */
@Composable
internal fun RestCard(
    rest: Rest, look: RestLook, now: Long, haze: HazeState, onChange: (Int) -> Unit, onSkip: () -> Unit, modifier: Modifier, leaving: Boolean,
) {
    val left = rest.left(now)
    val colors = MaterialTheme.colorScheme
    val moments = StriveTheme.moments
    val shape = MaterialTheme.shapes.large
    val over = look.tone == RestTone.Over
    val ink = restInk(look.tone, counting = colors.onSurface)
    val pulse by kicked(left.takeIf { look.pulses }, RestPulseVelocity, Motion.calm())
    val pop by kicked(0.takeIf { look.pops }, RestPopVelocity, Motion.win())
    // The length moves on the spring, not the share: a second that ticks by meanwhile still steps the ring at once.
    val seconds by animateFloatAsState(rest.seconds.toFloat(), if (look.travels) Motion.calm() else snap())
    val counted = ((seconds - (rest.seconds - left)) / seconds).coerceIn(0f, 1f)
    val share = if (look.travels) lerp(counted, 1f, ink.lime) else if (over) 1f else counted
    Column(
        modifier.fillMaxWidth().padding(horizontal = StriveTheme.spacing.s16).graphicsLayer { scaleX = pulse; scaleY = pulse }
            .then(if (leaving) Modifier else Modifier.panel())
            // Border-box, as the bars: the hairline takes its room inside the card, and the lime edge is inset within it.
            .glass(haze, StriveTheme.glass, thick = true, shape = shape).padding(StriveTheme.borders.hairline)
            .then(if (ink.lime > 0f) Modifier.border(moments.edge, moments.edge(Accent.Lime).copy(alpha = ink.lime), shape) else Modifier)
            .padding(StriveTheme.spacing.s16).testTag("rest-card"),
        verticalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s12),
    ) {
        val label = "${look.title.text()} ${clock(left.toLong())}"
        Row(
            Modifier.semantics(mergeDescendants = true) { contentDescription = label },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s16),
        ) {
            RestDial(share, ink.ring, 6.4.dp, Modifier.size(StriveTheme.sizes.ringSmall).graphicsLayer { scaleX = pop; scaleY = pop })
            Column {
                Box {
                    val style = MaterialTheme.typography.titleSmall
                    // The title from before the end, which fades out as the ended one comes in.
                    var before by remember { mutableStateOf(look.title) }
                    if (!over) before = look.title
                    if (ink.lime < 1f) Text(before.text(), Modifier.alpha(1f - ink.lime), style = style, color = colors.onSurfaceVariant)
                    if (over) Text(look.title.text(), Modifier.graphicsLayer {
                        alpha = ink.lime
                        scaleX = pop
                        scaleY = pop
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }, style = style, color = colors.onSurfaceVariant)
                }
                Text(clock(left.toLong()), style = MaterialTheme.typography.displaySmall.board(), color = ink.digits)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s8)) {
            RoundKey("−", stringResource(Res.string.rest_shorter), { onChange(rest.seconds - 15) }.takeUnless { leaving })
            Text("15 s", style = MaterialTheme.typography.labelMedium.board(), color = colors.onSurfaceVariant)
            RoundKey("+", stringResource(Res.string.rest_longer), { onChange(rest.seconds + 15) }.takeUnless { leaving })
            Spacer(Modifier.weight(1f))
            Btn(onSkip.takeUnless { leaving }, Modifier.height(StriveTheme.sizes.touch), container = colors.surfaceContainerHighest, content = colors.primary, shape = ShapeFull) {
                Text(stringResource(Res.string.skip), Modifier.padding(horizontal = StriveTheme.spacing.s16), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun RestTitle.text(): String = when (this) {
    RestTitle.AfterSet -> stringResource(Res.string.rest)
    RestTitle.Free -> stringResource(Res.string.free_rest)
    is RestTitle.Over -> if (set == null) stringResource(Res.string.rest_over) else stringResource(Res.string.rest_over_set, set)
}

@Composable
private fun RoundKey(glyph: String, label: String, onClick: (() -> Unit)?) = Box(
    Modifier.size(StriveTheme.sizes.touch).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
        .then(if (onClick == null) Modifier else Modifier.clickable(onClickLabel = label, onClick = onClick)).semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { Text(glyph, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) }

/**
 * SH-08-notif-denied: the line over the rest card that says notifications are off. A tap opens Settings and ✕ puts it away. Without
 * them, as the card leaves, it lets taps through to the rows under it.
 */
@Composable
internal fun RestAlertsOff(haze: HazeState, onOpen: (() -> Unit)?, onClose: (() -> Unit)?) = Row(
    Modifier.padding(horizontal = StriveTheme.spacing.s16).fillMaxWidth().heightIn(min = StriveTheme.sizes.touch)
        .glass(haze, StriveTheme.glass, thick = true, shape = ShapeFull)
        .then(if (onOpen == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onOpen))
        .semantics { liveRegion = LiveRegionMode.Polite }.padding(start = StriveTheme.spacing.s16, end = StriveTheme.spacing.s4),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Icon(StriveIcons.Bell, contentDescription = null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(stringResource(Res.string.notif_off), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall.board())
    Btn(onClose, Modifier.size(StriveTheme.sizes.touch), container = Color.Transparent, shape = ShapeFull) {
        Icon(StriveIcons.X, contentDescription = stringResource(Res.string.close), Modifier.size(16.dp))
    }
}

/** F1's ⏱ in the title bar (WO-07): a free rest of 0:30, 1:00, 2:00 or 3:00, or a time of your own (Q17). [resting], the menu says it replaces that rest. */
@Composable
internal fun RestButton(resting: Boolean, onStart: (Int) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    // Held while the menu fades: the rest just chosen would add the line, and grow the menu, on its way out.
    var replaces by remember { mutableStateOf(resting) }
    if (menu) replaces = resting
    val label = stringResource(Res.string.free_rest)
    Box {
        Box(
            Modifier.size(StriveTheme.sizes.touch).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(onClickLabel = label) { menu = true }.semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { Glyph(Glyph.Timer, 20.dp, color = MaterialTheme.colorScheme.onSurface) }
        GlassMenu(menu, { menu = false }) {
            MenuTitle(label, weight = FontWeight.SemiBold)
            if (replaces) MenuTitle(stringResource(Res.string.rest_replaces), Modifier.padding(bottom = 6.dp))
            for (s in listOf(30, 60, 120, 180)) MenuRow(clock(s.toLong()), { menu = false; onStart(s) })
            MenuRow(stringResource(Res.string.custom_time), { menu = false; custom = true })
        }
    }
    if (custom) {
        TextPrompt(stringResource(Res.string.custom_time), "", ghost = false, clearable = false, onSave = { t ->
            custom = false
            restSeconds(t.filter { it.isDigit() || it == ':' })?.takeIf { it > 0 }?.let(onStart)
        }, onDismiss = { custom = false }, caption = stringResource(Res.string.rest_hint), confirm = stringResource(Res.string.rest_start))
    }
}