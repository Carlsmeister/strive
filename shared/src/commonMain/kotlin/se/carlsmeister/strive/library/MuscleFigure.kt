package se.carlsmeister.strive.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.Muscle
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.theme.TextSizeUpTo
import se.carlsmeister.strive.ui.css
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.figure_back
import strive.shared.generated.resources.figure_front
import strive.shared.generated.resources.figure_line
import strive.shared.generated.resources.primary
import strive.shared.generated.resources.secondary

/** An ellipse on the figure's body, which is 60 wide and 120 tall. */
internal data class Oval(val x: Float, val y: Float, val rx: Float, val ry: Float)

/** Where a muscle shows on the front and the back of the body. */
internal data class Marks(val front: List<Oval> = emptyList(), val back: List<Oval> = emptyList())

/** The oval and its mirror on the body's other side. */
private fun pair(x: Float, y: Float, rx: Float, ry: Float) = listOf(Oval(x, y, rx, ry), Oval(60 - x, y, rx, ry))

private val shoulders = pair(12f, 30f, 5f, 5f)
private val forearms = pair(10.5f, 58f, 3.5f, 6.5f)

internal val Muscle.marks: Marks
    get() = when (this) {
        Muscle.Chest -> Marks(front = pair(23.5f, 35f, 7f, 6f))
        Muscle.Back -> Marks(back = listOf(Oval(30f, 31f, 10f, 5f)) + pair(22f, 47f, 6f, 13f))
        Muscle.Shoulders -> Marks(shoulders, shoulders)
        Muscle.Biceps -> Marks(front = pair(10.5f, 40f, 3.5f, 9f))
        Muscle.Triceps -> Marks(back = pair(10.5f, 42f, 3.5f, 9f))
        Muscle.Forearms -> Marks(forearms, forearms)
        Muscle.Quads -> Marks(front = pair(23.5f, 82f, 4.5f, 13f))
        Muscle.Hamstrings -> Marks(back = pair(23.5f, 85f, 4.5f, 10f))
        Muscle.Glutes -> Marks(back = pair(23.5f, 61f, 5.5f, 6f))
        Muscle.Calves -> Marks(back = pair(23.5f, 105f, 4f, 9f))
        Muscle.Core -> Marks(front = pair(22f, 54f, 4f, 10f))
        Muscle.FullBody -> (Muscle.entries - Muscle.FullBody).map { it.marks }
            .let { all -> Marks(all.flatMap { it.front }, all.flatMap { it.back }) }
    }

/** How strongly the figure and its legend draw the secondary muscles. */
private const val LIGHT = .45f

/**
 * `figure` on EX-05-incline: a front and a back body with the worked muscles in red, [primary] strong and [secondary] light, what they are
 * called, and that no illustration exists yet.
 */
@Composable
internal fun MuscleFigure(primary: Muscle, secondary: List<Muscle>, modifier: Modifier = Modifier) {
    val space = StriveTheme.spacing
    val card = modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.large).padding(space.s16)
    // At the accessibility text sizes the names have no room beside the bodies.
    if (LocalDensity.current.fontScale > 1.5f) Column(card, Arrangement.spacedBy(space.s16)) {
        Bodies(primary, secondary)
        Legend(primary, secondary)
    } else Row(card, Arrangement.spacedBy(space.s16), Alignment.CenterVertically) {
        Bodies(primary, secondary)
        Legend(primary, secondary, Modifier.weight(1f))
    }
}

/** The two bodies alone. */
@Composable
internal fun Bodies(primary: Muscle?, secondary: List<Muscle>, modifier: Modifier = Modifier) =
    // At the largest text sizes "Front" and "Back" would grow up over the legs.
    TextSizeUpTo(1.5f) {
        val colors = MaterialTheme.colorScheme
        val style = MaterialTheme.typography.bodySmall.css()
        val measurer = rememberTextMeasurer()
        val sides = listOf(stringResource(Res.string.figure_front), stringResource(Res.string.figure_back))
        val spoken = listOfNotNull(
            primary?.let { "${stringResource(Res.string.primary)}: ${stringResource(it.label)}" },
            if (secondary.isEmpty()) null else "${stringResource(Res.string.secondary)}: ${muscleNames(secondary)}",
        ).joinToString(". ")
        Canvas(modifier.size(170.dp, 165.dp).semantics { role = Role.Image }, spoken) {
            // The boards' `viewBox`, 136 × 132 units.
            val unit = 1.25.dp.toPx()
            sides.forEachIndexed { i, side ->
                val x = 76f * i
                fun ovals(muscle: Muscle) = if (i == 0) muscle.marks.front else muscle.marks.back
                withTransform({ scale(unit, unit, Offset.Zero); translate(x) }) {
                    drawBody(colors.surfaceContainerHighest)
                    drawPath(path(secondary.flatMap(::ovals)), colors.error.copy(alpha = LIGHT))
                    if (primary != null) drawPath(path(ovals(primary)), colors.error)
                }
                val text = measurer.measure(side, style)
                drawText(text, colors.onSurfaceVariant, Offset((x + 30) * unit - text.size.width / 2f, 130 * unit - text.firstBaseline))
            }
        }
    }

private fun DrawScope.drawBody(color: Color) {
    fun limb(x: Float, y: Float, width: Float, height: Float, radius: Float) =
        drawRoundRect(color, Offset(x, y), Size(width, height), CornerRadius(radius))
    drawCircle(color, 9f, Offset(30f, 12f))
    limb(16f, 24f, 28f, 44f, 10f)
    for (x in listOf(6f, 45f)) limb(x, 26f, 9f, 40f, 4.5f)
    for (x in listOf(18f, 31f)) limb(x, 66f, 11f, 50f, 5.5f)
}

/** One path, so ovals that overlap are not darker where they meet. */
private fun path(ovals: List<Oval>) = Path().apply { for (o in ovals) addOval(Rect(o.x - o.rx, o.y - o.ry, o.x + o.rx, o.y + o.ry)) }

@Composable
private fun Legend(primary: Muscle, secondary: List<Muscle>, modifier: Modifier = Modifier) = Column(modifier, Arrangement.spacedBy(10.dp)) {
    Worked(stringResource(primary.label), 1f)
    if (secondary.isNotEmpty()) Worked(muscleNames(secondary), LIGHT)
    Text(stringResource(Res.string.figure_line), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium.css())
}

/** A dot as red as the figure draws the [names]. */
@Composable
private fun Worked(names: String, alpha: Float) = Row(Modifier, Arrangement.spacedBy(StriveTheme.spacing.s8), Alignment.CenterVertically) {
    Box(Modifier.size(12.dp).background(MaterialTheme.colorScheme.error.copy(alpha = alpha), CircleShape))
    Text(names, style = MaterialTheme.typography.bodyMedium.css())
}

/** "Triceps, shoulders": the names in one line, a capital on the first alone. */
@Composable
internal fun muscleNames(muscles: List<Muscle>, separator: String = ", "): String =
    muscles.map { stringResource(it.label) }.mapIndexed { i, name -> if (i == 0) name else name.lowercase() }.joinToString(separator)
