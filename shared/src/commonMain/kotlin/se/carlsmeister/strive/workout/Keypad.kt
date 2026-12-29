package se.carlsmeister.strive.workout

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.library.kilos
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.ShapeFull
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.theme.glass
import se.carlsmeister.strive.theme.settle
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.digits_key
import strive.shared.generated.resources.hide
import strive.shared.generated.resources.plate_add
import strive.shared.generated.resources.plate_missing
import strive.shared.generated.resources.plate_remove
import strive.shared.generated.resources.plates_empty
import strive.shared.generated.resources.plates_key

/** The glass panel a dock stands in: its grabber, which [close] names, its [title] and its [content]. */
@Composable
internal fun DockPanel(title: String, close: String, haze: HazeState, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val space = StriveTheme.spacing
    // The grabber drags the dock down; let go past a third of the way, or flick, and it closes.
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var height by remember { mutableStateOf(1f) }
    val dragState = rememberDraggableState { delta -> scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) } }

    Column(
        Modifier.fillMaxWidth()
            .onSizeChanged { height = it.height.toFloat() }
            .graphicsLayer { translationY = drag.value }
            .glass(haze, StriveTheme.glass, thick = true, shape = DockShape)
            // Taps on the dock itself stay in it; a tap outside closes it, as Back does. Not clickable, which would merge the dock into one
            // element for VoiceOver and hide the grabber's Stäng behind an empty action.
            .pointerInput(Unit) { detectTapGestures { } }
            .navigationBarsPadding()
            .padding(horizontal = space.s16).padding(bottom = space.s16)
            .animateContentSize(if (StriveTheme.reduceMotion) Motion.fade() else Motion.settle()),
        verticalArrangement = Arrangement.spacedBy(space.s12),
    ) {
        // `.dk-title`'s margin-top: -6px sits the title 6 under the grabber, inside the dock's 12 gap.
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(space.s12 - 6.dp)) {
            Box(
                Modifier.size(StriveTheme.sizes.touch, space.s24)
                    .draggable(dragState, Orientation.Vertical, onDragStopped = { velocity ->
                        if (drag.value > height / 3 || velocity > 1000f) onClose() else drag.animateTo(0f, Motion.settle())
                    })
                    // VoiceOver cannot drag a grabber; it gets Stäng as the grabber's action instead.
                    .semantics { contentDescription = close; onClick { onClose(); true } },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(36.dp, 5.dp).background(MaterialTheme.colorScheme.outline, ShapeFull)) }
            Text(
                title, Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelMedium.board(), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
        }
        content()
    }
}

/** What a screen reader says for the keys whose signs do not say it; a null leaves the key as it is in the workout. */
internal data class KeyWords(val separator: String?, val delete: String, val lower: String?, val raise: String?)

/**
 * K3 (#17 choice 2): small actions on top, digits on glass keys. With [plateKeys] (the weight of an exercise with a bar), Plates swaps the
 * digits for the unit's plate keys, ⌫ and Empty, and 123 swaps them back (#48, WO-05-plates); a plate not in the [gym] is greyed.
 */
@Composable
internal fun Keypad(
    separator: Char?, onKey: (Char) -> Unit, onStep: (Int) -> Unit, onHide: () -> Unit, words: KeyWords? = null,
    plateKeys: List<Double>? = null, gym: List<Double> = emptyList(), unit: String = "", plateMode: Boolean = false, onPlateMode: (Boolean) -> Unit = {},
    onPlate: (Double) -> Unit = {}, onPlateBack: () -> Unit = {}, onEmpty: () -> Unit = {},
) {
    val space = StriveTheme.spacing
    val type = MaterialTheme.typography
    val swedish = Locale.current.language == "sv"
    Column(verticalArrangement = Arrangement.spacedBy(space.s8)) {
        Row(horizontalArrangement = Arrangement.spacedBy(space.s8), verticalAlignment = Alignment.CenterVertically) {
            // `.kk.small`: at least 88 wide.
            val small = Modifier.widthIn(min = StriveTheme.sizes.touch * 2)
            Key(stringResource(Res.string.hide), small, style = type.labelMedium, onClick = onHide)
            if (plateKeys != null) {
                Key(stringResource(if (plateMode) Res.string.digits_key else Res.string.plates_key), small, style = type.labelMedium) { onPlateMode(!plateMode) }
            }
            Spacer(Modifier.weight(1f))
            Key("−", Modifier.width(StriveTheme.sizes.touch + space.s16), tinted = true, description = words?.lower) { onStep(-1) }
            Key("+", Modifier.width(StriveTheme.sizes.touch + space.s16), tinted = true, description = words?.raise) { onStep(1) }
        }
        if (plateKeys != null && plateMode) {
            // `.kp .digits.plates`: four columns, the plates heaviest first then ⌫ (null), and Empty across all four.
            for (row in (plateKeys + null).chunked(4)) {
                Row(horizontalArrangement = Arrangement.spacedBy(space.s8)) {
                    for (p in row) {
                        if (p == null) Key("⌫", Modifier.weight(1f), style = type.titleMedium, glass = true, description = stringResource(Res.string.plate_remove), onClick = onPlateBack)
                        else {
                            val text = kilos(p, swedish)
                            val has = p in gym
                            Key(
                                text, Modifier.weight(1f), style = type.titleMedium.board(), glass = true, enabled = has,
                                description = stringResource(if (has) Res.string.plate_add else Res.string.plate_missing, text, unit),
                            ) { onPlate(p) }
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Key(stringResource(Res.string.plates_empty), Modifier.fillMaxWidth(), style = type.titleMedium, glass = true, onClick = onEmpty)
        } else {
            val rows = listOf("123", "456", "789", "${separator ?: ' '}0⌫")
            for (row in rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(space.s8)) {
                    for (k in row) {
                        val said = when (k) {
                            separator -> words?.separator
                            '⌫' -> words?.delete
                            else -> null
                        }
                        if (k == ' ') Spacer(Modifier.weight(1f))
                        else Key(k.toString(), Modifier.weight(1f), glass = true, description = said) { onKey(k) }
                    }
                }
            }
        }
    }
}

/** A keypad key; [glass] is `.kp .digits .kk`: thick glass, edged by a hairline in the material's edge colour. A key not [enabled] is greyed. */
@Composable
private fun Key(
    label: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleLarge,
    tinted: Boolean = false,
    glass: Boolean = false,
    enabled: Boolean = true,
    description: String? = null,
    onClick: () -> Unit,
) = Box(
    modifier.height(StriveTheme.sizes.touch).then(if (enabled) Modifier else Modifier.alpha(StriveTheme.states.disabledOpacity))
        .then(
            if (glass) Modifier.border(StriveTheme.borders.hairline, StriveTheme.glass.edge, ShapeFull).background(StriveTheme.glass.thick, ShapeFull)
            else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.shapes.medium),
        )
        .clickable(enabled = enabled, onClick = onClick)
        .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
        .testTag("key-$label"),
    contentAlignment = Alignment.Center,
) {
    Text(label, style = style, color = if (tinted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
}
