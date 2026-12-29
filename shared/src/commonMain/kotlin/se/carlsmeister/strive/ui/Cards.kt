package se.carlsmeister.strive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import se.carlsmeister.strive.theme.ShapeLargeIncreased
import se.carlsmeister.strive.theme.StriveTheme

/**
 * `.card`: one thing with its own button, solid, no shadow. An [eyebrow] over the [title], a [meta] line, and at most one filled
 * [action] 12 dp below; [large] is `.card.xl`'s corner.
 */
@Composable
internal fun SurfaceCard(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    meta: String? = null,
    large: Boolean = false,
    titleStyle: TextStyle = MaterialTheme.typography.titleLarge,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val space = StriveTheme.spacing
    Column(
        modifier.background(colors.surface, if (large) ShapeLargeIncreased else MaterialTheme.shapes.large).padding(space.s16),
        verticalArrangement = Arrangement.spacedBy(space.s4),
    ) {
        // `.card .eyebrow`, `.title` and `.meta` set `font:`, which resets `.strive`'s tabular-nums.
        if (eyebrow != null) Text(eyebrow, color = colors.onSurfaceVariant,
            style = type.labelMedium.copy(fontFeatureSettings = null))
        Text(title, color = colors.onSurface, style = titleStyle.copy(fontFeatureSettings = null))
        if (meta != null) Text(meta, color = colors.onSurfaceVariant,
            style = type.bodyMedium.copy(fontFeatureSettings = null))
        if (action != null) Box(Modifier.padding(top = space.s12)) { action() }
    }
}

/** `.empty`: a glyph, a title, a [line] and an [action], centred; the action stands `.empty .btn`'s 8 dp further down. */
@Composable
internal fun EmptyState(icon: ImageVector, title: String, line: String?, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val space = StriveTheme.spacing
    val type = MaterialTheme.typography
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.fillMaxWidth().padding(horizontal = space.s16, vertical = space.s32),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(space.s8),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(44.dp), tint = grey)
        Text(title, textAlign = TextAlign.Center, style = type.titleMedium.css())
        // `.empty p`'s max-width: 30ch, as on Food.
        if (line != null) Text(line, Modifier.widthIn(max = 283.dp), textAlign = TextAlign.Center, color = grey, style = type.bodyMedium.css())
        if (action != null) Box(Modifier.padding(top = space.s8)) { action() }
    }
}

/** A stat tile's number: [key] over [value] with a grey [unit], and a `.sub` for each line of [sub]; no value is a grey dash. Numbers are never teal. */
internal data class Stat(val key: String, val value: String?, val unit: String? = null, val sub: String? = null)

// shortcut: only .stats.four and .stats.three; add .stats, two and two, when a screen draws it.
/**
 * `.stats.four`: a tile per number in equal columns, every tile in a row as tall as its tallest. [weights] sets the columns as WO-21 and
 * WO-24 do, which also draw the unit and the sub line smaller. Text over the standard size takes the tiles two and two, then one by one,
 * since the next tile would cover a number too wide for its own. [tile] goes outside each tile, for its entrance. [three] is
 * `.stats.three` (PL-04): three in a row, the key larger and 12 dp of padding all round.
 */
@Composable
internal fun StatTiles(stats: List<Stat>, modifier: Modifier = Modifier, weights: List<Float>? = null, three: Boolean = false,
                       tile: (Int) -> Modifier = { Modifier }) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val space = StriveTheme.spacing
    // Each `.stat` text's rule sets `font:`, which resets `.strive`'s tabular-nums: the card's figures are proportional.
    val muted = type.labelMedium.copy(fontFeatureSettings = null)
    val scale = LocalDensity.current.fontScale
    val columns = if (scale <= 1f) (if (three) 3 else 4) else if (scale <= 2f) 2 else 1
    Column(modifier, verticalArrangement = Arrangement.spacedBy(space.s8)) {
        for (row in stats.indices.chunked(columns)) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(space.s8)) {
            for (i in row) {
                val stat = stats[i]
                Column(
                    tile(i).weight(if (columns == 4 && weights != null) weights[i] else 1f).fillMaxHeight()
                        .background(colors.surface, MaterialTheme.shapes.large).padding(horizontal = space.s12, vertical = if (three) space.s12 else space.s8)
                        .semantics(mergeDescendants = true) {},
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(stat.key, color = colors.onSurfaceVariant, style = if (three) type.titleSmall.css() else muted)
                    // `.v` never wraps: "64 min" overhangs its tile's padding, as on the card, rather than breaking.
                    Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true)) {
                        // 600 22/28
                        val value = type.headlineSmall.copy(fontWeight = FontWeight(600), fontFeatureSettings = null)
                        Text(stat.value ?: "–", Modifier.alignByBaseline(), color = if (stat.value == null) colors.onSurfaceVariant else colors.onSurface,
                            style = value, softWrap = false)
                        if (stat.unit != null) Text(
                            stat.unit, Modifier.padding(start = if (weights != null) 2.dp else space.s4).alignByBaseline(), color = colors.onSurfaceVariant,
                            style = (if (weights != null) type.bodySmall else type.titleMedium).copy(fontFeatureSettings = null), softWrap = false,
                        )
                    }
                    stat.sub?.lines()?.forEach {
                        Text(it, color = colors.onSurfaceVariant, style = if (weights != null) type.labelSmall.copy(fontFeatureSettings = null) else muted)
                    }
                }
            }
        }
    }
}
