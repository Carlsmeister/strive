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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.ZeroCornerSize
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import se.carlsmeister.strive.theme.ShapeFull
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme

/** A row's title colour: `.row`, `.row.act` (teal), `.row.dang` (red) or `.row.locked` (grey). */
internal enum class RowTone { Plain, Action, Danger, Locked }

/**
 * `.row`: the title left; a [value] (`.val`) and a [chevron] right; a [leading] glyph in a 30 dp tile (`.row.lead`). [centered] is
 * `.row.center`. [pullDown] is `.val.teal` with `ic-updown`: the value opens a pull-down (WO-12). [chip] draws the value as a `.chip`: a
 * tap changes it (WO-21's times). [glyph] follows the value in its own grey (EX-09, EX-10). [elastic] is for a long value: the title
 * wraps beside it, and past 220 dp, its chevron included, the value ends in an ellipsis. [leadingSize] is the [leading] glyph's own.
 * [line] is `.row small`, in grey under the title.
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
    glyph: ImageVector? = null,
    elastic: Boolean = false,
    leadingSize: Dp = 18.dp,
    line: String? = null,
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
                Icon(leading, contentDescription = null, Modifier.size(leadingSize), tint = colors.onSurface)
            }
        }
        val ink = when (tone) {
            RowTone.Plain -> colors.onSurface
            RowTone.Action -> colors.primary
            RowTone.Danger -> colors.error
            RowTone.Locked -> colors.onSurfaceVariant
        }
        // `.row` sets `font:`, which resets `.strive`'s tabular-nums; `.val` inherits the reset.
        val style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = null)
        Column(Modifier.weight(1f)) {
            Text(text, Modifier.fillMaxWidth(), color = ink, style = style, textAlign = if (centered) TextAlign.Center else null)
            if (line != null) Text(line, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall.css())
        }
        if (value != null || chevron) {
            // shortcut: beside a full 220 dp "Secondary" breaks on 375 pt or less, or on 390 in 15 % larger text; measure the title's words when it matters.
            Row(if (elastic) Modifier.widthIn(max = 220.dp) else Modifier, Arrangement.spacedBy(space.s4, Alignment.End), Alignment.CenterVertically) {
                if (value != null && chip) Box(
                    Modifier.heightIn(min = 36.dp).background(colors.surfaceContainerHigh, ShapeFull).padding(horizontal = space.s16),
                    contentAlignment = Alignment.Center,
                ) { Text(value, color = colors.onSurface, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = null), maxLines = 1, softWrap = false) }
                else if (value != null) Text(value, if (elastic) Modifier.weight(1f, fill = false) else Modifier,
                    color = if (pullDown) colors.primary else colors.onSurfaceVariant, style = style, maxLines = 1, softWrap = false,
                    overflow = if (elastic) TextOverflow.Ellipsis else TextOverflow.Clip)
                if (pullDown) Icon(StriveIcons.Updown, contentDescription = null, Modifier.size(16.dp), tint = colors.primary)
                if (glyph != null) Icon(glyph, contentDescription = null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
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
        Column(modifier.clip(shapes.large).background(colors.surface)) {
            rows.forEachIndexed { i, row -> Box(if (i == 0) Modifier else Modifier.rowLine(hairlineInset)) { row() } }
        }
    }
}

/**
 * One row of a [ListBlock] too long to compose at once, for a lazy list to draw: round at the block's ends, a hairline between rows from
 * [inset] to the end.
 */
@Composable
internal fun BlockRow(first: Boolean, last: Boolean, inset: Dp = 16.dp, row: @Composable () -> Unit) {
    val large = MaterialTheme.shapes.large
    val shape = large.copy(
        if (first) large.topStart else ZeroCornerSize, if (first) large.topEnd else ZeroCornerSize,
        if (last) large.bottomEnd else ZeroCornerSize, if (last) large.bottomStart else ZeroCornerSize,
    )
    Box(Modifier.clip(shape).background(MaterialTheme.colorScheme.surface).then(if (first) Modifier else Modifier.rowLine(inset))) { row() }
}

/** `.row + .row::after`: a hairline from [inset] to the end, over the row, so a pressed row keeps its line. */
@Composable
private fun Modifier.rowLine(inset: Dp): Modifier {
    val color = MaterialTheme.colorScheme.outlineVariant
    val hairline = StriveTheme.borders.hairline
    return drawWithContent {
        drawContent()
        drawRect(color, Offset(inset.toPx(), 0f), Size(size.width - inset.toPx(), hairline.toPx()))
    }
}

/**
 * `.group`: lists under a title (`h4`), 8 dp apart, and a [footnote] (`.foot`) under them, both [inset] from the sides. EX-10's last group
 * has no [title].
 */
@Composable
internal fun ListGroup(title: String?, modifier: Modifier = Modifier, footnote: String? = null, inset: Dp = 16.dp, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(StriveTheme.spacing.s8)) {
        if (title != null) Text(
            title, Modifier.padding(horizontal = inset).semantics { heading() },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = null),
        )
        content()
        if (footnote != null) Text(
            footnote, Modifier.padding(horizontal = inset),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = null),
        )
    }
}
