package se.carlsmeister.strive.boards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import se.carlsmeister.strive.data.Muscle
import se.carlsmeister.strive.library.Bodies
import se.carlsmeister.strive.library.label
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.in_my_programmes
import strive.shared.generated.resources.primary
import strive.shared.generated.resources.secondary
import kotlin.test.Test

/** The boards of an exercise's About (#60, part 3), shot from Carl's sample data into [BOARD_SHOTS]. EX-05-sheet is in [WorkoutShotTest]. */
@OptIn(ExperimentalTestApi::class)
class AboutShotTest {
    @Test
    fun ex05InDarkAndDarkHc() = libraryBoard("EX-05", waitFor = "No illustration yet.") { openExercise("Bench Press BB") }

    @Test
    fun ex05InclineInDarkAndDarkHc() = libraryBoard("EX-05-incline", waitFor = "No illustration yet.") { openExercise("Incline Press DB") }

    /** The menu of In my programmes open. Bench Press BB is marked Yes, so only the menu says what Not set does. */
    @Test
    fun ex05MarkInDarkAndDarkHc() = libraryBoard("EX-05-mark", waitFor = "The coach asks the first time it fits.") {
        openExercise("Bench Press BB")
        tap(Res.string.in_my_programmes)
    }

    /** Seated Row Cable, which the sample data marks Swap, with the board's alternative. */
    @Test
    fun ex05NoilloInDarkAndDarkHc() = libraryBoard(
        "EX-05-noillo", waitFor = "No illustration yet.",
        fill = { it.exercises.setAlternative(exerciseId(it, "Seated Row Cable"), exerciseId(it, "Single Row DB")) },
    ) { openExercise("Seated Row Cable") }

    /** No board: the end of EX-05's page, whose lower sections the board has in its markup, below the screen. */
    @Test
    fun ex05FootInDarkAndDarkHc() = libraryBoard("EX-05-foot", waitFor = "Change them with") {
        openExercise("Bench Press BB")
        val footnote = hasText("Change them with", substring = true)
        waitUntil("the page's last line", 10_000) { onAllNodes(footnote).fetchSemanticsNodes().isNotEmpty() }
        val page = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasAnyDescendant(footnote)
        // Further than the page is long, so it stops at its end.
        onNode(page).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10_000f) }
        waitForIdle()
    }

    /** No board: the marks of all twelve muscles, those no board draws among them. */
    @Test
    fun ex05FiguresInDarkAndDarkHc() = boardShots("EX-05-figures", DarkModes, waitFor = "Full body") { FiguresBoard() }
}

/** Each muscle as primary and as secondary, two muscles to a row. */
@Composable
private fun FiguresBoard() = Column(Modifier.padding(8.dp), Arrangement.spacedBy(8.dp)) {
    for (pair in Muscle.entries.chunked(2)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        for (muscle in pair) {
            Figure(muscle, Res.string.primary, Modifier.weight(1f)) { Bodies(muscle, emptyList()) }
            Figure(muscle, Res.string.secondary, Modifier.weight(1f)) { Bodies(null, listOf(muscle)) }
        }
    }
}

/** The [bodies] at half their size, 85 × 82.5 dp, over the [muscle]'s name and its [part]. */
@Composable
private fun Figure(muscle: Muscle, part: StringResource, modifier: Modifier, bodies: @Composable () -> Unit) =
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density / 2), content = bodies)
        for (line in listOf(muscle.label, part)) {
            Text(stringResource(line), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
        }
    }
