package se.carlsmeister.strive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import se.carlsmeister.strive.theme.ShapeFull
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme

/** A row's title colour: `.row`, `.row.act` (teal) or `.row.dang` (red). */
internal enum class RowTone { Plain, Action, Danger }

/**
 * `.row`: the title left; a [value] (`.val`) and a [chevron] right; a [leading] glyph in a 30 dp tile (`.row.lead`). [centered] is
 * `.row.center`. [pullDown] is `.val.teal` with `ic-updown`: the value opens a pull-down (WO-12). [chip] draws the value as a `.chip`: a
 * tap changes it (WO-21's times).
 */
@Composable
internal fun ListRow(
    text: String,
    modifier: Modifier = Modifier,
    leading: ImageVector? = null,
    value: String? = null,
    chevron: Boolean = false,
    tone: RowTone = RowTone.Plain,
    centered: Boolean = false,
    pullDown: Boolean = false,
    chip: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val space = StriveTheme.spacing
    Row(
        modifier.listRow(onClick),
        horizontalArrangement = Arrangement.spacedBy(space.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Box(Modifier.size(30.dp).background(colors.surfaceContainerHigh, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                Icon(leading, contentDescription = null, Modifier.size(18.dp), tint = colors.onSurface)
            }
        }
        val ink = when (tone) {
            RowTone.Plain -> colors.onSurface
            RowTone.Action -> colors.primary
            RowTone.Danger -> colors.error
        }
        // `.row` sets `font:`, which resets `.strive`'s tabular-nums; `.val` inherits the reset.
        val style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = null)
        Text(text, Modifier.weight(1f), color = ink, style = style, textAlign = if (centered) TextAlign.Center else null)
        if (value != null || chevron) {
            Row(horizontalArrangement = Arrangement.spacedBy(space.s4), verticalAlignment = Alignment.CenterVertically) {
                if (value != null && chip) Box(
                    Modifier.heightIn(min = 36.dp).background(colors.surfaceContainerHigh, ShapeFull).padding(horizontal = space.s16),
                    contentAlignment = Alignment.Center,
                ) { Text(value, color = colors.onSurface, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = null), maxLines = 1, softWrap = false) }
                else if (value != null) Text(value, color = if (pullDown) colors.primary else colors.onSurfaceVariant, style = style, maxLines = 1, softWrap = false)
                if (pullDown) Icon(StriveIcons.Updown, contentDescription = null, Modifier.size(16.dp), tint = colors.primary)
                // Alone, it is `.chev`: `vertical-align: middle` in `.row`'s 22 px line box, which the card paints 2 pt low. `.val` centres it.
                val drop = if (value == null) 2.dp else 0.dp
                if (chevron) Icon(StriveIcons.ChevR, contentDescription = null, Modifier.offset(y = drop).size(16.dp), tint = colors.onSurfaceVariant)
            }
        }
    }
}

/**
 * `.row`'s box, a button when it has an [onClick]; [label] is what a screen reader says a tap does. A pressed row turns
 * surface-container-highest, with no ripple and no scale (the Lists README). [padding] is `.row`'s own unless another row's rule sets it.
 */
@Composable
internal fun Modifier.listRow(
    onClick: (() -> Unit)?, label: String? = null,
    padding: PaddingValues = PaddingValues(horizontal = StriveTheme.spacing.s16, vertical = StriveTheme.spacing.s12),
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    return fillMaxWidth()
        .then(if (onClick != null) Modifier.clickable(source, indication = null, onClickLabel = label, role = Role.Button, onClick = onClick) else Modifier)
        .background(if (pressed) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
        .heightIn(min = StriveTheme.sizes.touch).padding(padding)
}

/**
 * `.list` (rule A): a long list is one block, a 0.5 dp hairline between rows from [hairlineInset] to the end (56 dp under
 * leading tiles). [tiles] is `.list.tiles`, for a short list you start or edit: rows 4 dp apart, round only at the ends.
 */
@Composable
internal fun ListBlock(rows: List<@Composable () -> Unit>, modifier: Modifier = Modifier, tiles: Boolean = false, hairlineInset: Dp = 16.dp) {
    val colors = MaterialTheme.colorScheme
    val shapes = MaterialTheme.shapes
    if (tiles) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s4)) {
            rows.forEachIndexed { i, row ->
                val top = if (i == 0) shapes.large else shapes.extraSmall
                val bottom = if (i == rows.lastIndex) shapes.large else shapes.extraSmall
                val shape = shapes.extraSmall.copy(top.topStart, top.topEnd, bottom.bottomEnd, bottom.bottomStart)
                Box(Modifier.clip(shape).background(colors.surface)) { row() }
            }
        }
    } else {
        val hairline = StriveTheme.borders.hairline
        Column(modifier.clip(shapes.large).background(colors.surface)) {
            rows.forEachIndexed { i, row ->
                // `.row + .row::after`: over the row, so a pressed row keeps its line.
                val line = if (i == 0) Modifier else Modifier.drawWithContent {
                    drawContent()
                    drawRect(colors.outlineVariant, Offset(hairlineInset.toPx(), 0f), Size(size.width - hairlineInset.toPx(), hairline.toPx()))
                }
                Box(line) { row() }
            }
        }
    }
}

/** `.group`: lists under a title (`h4`), 8 dp apart, and a [footnote] (`.foot`) under them. */
@Composable
internal fun ListGroup(title: String, modifier: Modifier = Modifier, footnote: String? = null, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s8)) {
        Text(
            title, Modifier.padding(horizontal = StriveTheme.spacing.s16).semantics { heading() },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = null),
        )
        content()
        if (footnote != null) Text(
            footnote, Modifier.padding(horizontal = StriveTheme.spacing.s16),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = null),
        )
    }
}
