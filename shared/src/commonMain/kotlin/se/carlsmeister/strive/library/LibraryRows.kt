package se.carlsmeister.strive.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.Mark
import se.carlsmeister.strive.theme.StriveIcons
import se.carlsmeister.strive.theme.StriveTheme
import se.carlsmeister.strive.ui.css
import se.carlsmeister.strive.ui.listRow
import se.carlsmeister.strive.ui.panel
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.also_called
import strive.shared.generated.resources.archived
import strive.shared.generated.resources.new_short
import strive.shared.generated.resources.per_side_short

/** `.thumb` with `ic-muscle`: what stands in for a missing illustration (O-19). */
@Composable
internal fun MuscleTile(modifier: Modifier = Modifier) = Box(
    modifier.size(44.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.medium), contentAlignment = Alignment.Center,
) { Icon(StriveIcons.Muscle, contentDescription = null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }

/**
 * `.lrow`. [last] is its last performance; [query] adds the alias a search matched. [picked] null has no check circle and never says per
 * side; [created] is one made in this picker, which says New; [faded] is EX-04's exercise being swapped, which takes no tap.
 */
@Composable
internal fun ExerciseRow(exercise: Exercise, last: String?, query: String, onClick: () -> Unit, picked: Boolean? = null, created: Boolean = false,
                         faded: Boolean = false) {
    val space = StriveTheme.spacing
    val type = MaterialTheme.typography
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    // At the accessibility text sizes the performance would leave the name no room beside it, so it goes under it.
    val under = LocalDensity.current.fontScale > 1.5f
    Row(
        Modifier.alpha(if (faded) .5f else 1f)
            .then(if (picked != null) Modifier.semantics { role = Role.Checkbox; toggleableState = ToggleableState(picked) } else Modifier)
            // Without a click it is not merged by itself, and VoiceOver would read each text alone.
            .then(if (faded) Modifier.semantics(mergeDescendants = true) { disabled() } else Modifier)
            .heightIn(min = 60.dp).listRow(if (faded) null else onClick, padding = PaddingValues(horizontal = space.s16, vertical = space.s8)),
        horizontalArrangement = Arrangement.spacedBy(space.s12), verticalAlignment = Alignment.CenterVertically,
    ) {
        MuscleTile()
        Column(Modifier.weight(1f)) {
            Text(exercise.name, style = type.bodyLarge.css())
            val pattern = Patterns[exercise.pattern]?.let { stringResource(it) } ?: exercise.pattern
            val equipment = Equipment[exercise.equipment]?.let { stringResource(it) } ?: exercise.equipment
            val side = if (picked != null && exercise.perSide && (created || exercise.type == ExerciseType.Time)) stringResource(Res.string.per_side_short) else ""
            val alias = exercise.aliasFor(query)?.let { stringResource(Res.string.also_called, it) }.orEmpty()
            val line = listOf(pattern, equipment, side, alias).filter { it.isNotEmpty() }.joinToString(" · ")
            if (line.isNotEmpty()) Text(line, style = type.bodySmall.css(), color = grey)
            if (under && last != null) Text(last, style = type.bodySmall.css(), color = grey)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(space.s4)) {
            if (!under && last != null) Text(last, style = type.bodySmall.css(), color = grey)
            Badge(exercise, created)
        }
        if (picked != null) CheckCircle(picked)
    }
}

/** `.mark`. An unmarked exercise that is neither new nor archived has none (#17 choice 11). */
@Composable
private fun Badge(exercise: Exercise, created: Boolean) {
    val colors = MaterialTheme.colorScheme
    val text = if (created) Res.string.new_short else if (exercise.archived) Res.string.archived else exercise.mark?.label ?: return
    val ink = if (created || exercise.archived) colors.onSurfaceVariant else when (exercise.mark) {
        Mark.Yes -> colors.primary
        Mark.Sub -> StriveTheme.accents.superset
        Mark.Test -> colors.tertiary
        Mark.No, null -> colors.onSurfaceVariant
    }
    Box(
        Modifier.sizeIn(minWidth = 20.dp, minHeight = 20.dp).background(colors.surfaceContainerHigh, MaterialTheme.shapes.extraSmall).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(stringResource(text), color = ink, style = MaterialTheme.typography.labelSmall.css(), fontWeight = FontWeight(600)) }
}

/** `.chk`. */
@Composable
private fun CheckCircle(on: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(24.dp).background(if (on) colors.primary else Color.Transparent, CircleShape)
            .then(if (on) Modifier else Modifier.border(StriveTheme.borders.focus, colors.outlineVariant, CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(StriveIcons.Check, contentDescription = null, Modifier.size(16.dp), tint = colors.onPrimary) }
}

/** `.lhead`: a muscle's name, opaque to the eye and to a tap, as its rows scroll under it. */
@Composable
internal fun LibraryHeading(title: String) = Text(
    title,
    Modifier.fillMaxWidth().panel().background(MaterialTheme.colorScheme.background)
        .padding(start = StriveTheme.spacing.s32, top = StriveTheme.spacing.s8, end = StriveTheme.spacing.s32, bottom = StriveTheme.spacing.s4)
        .semantics { heading() },
    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall.css(),
)
