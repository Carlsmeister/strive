package se.carlsmeister.strive.flows

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isNotSelected
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.getString
import se.carlsmeister.strive.boards.inEnglish
import se.carlsmeister.strive.boards.inSwedish
import se.carlsmeister.strive.data.ExerciseDraft
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.Mark
import se.carlsmeister.strive.data.Muscle
import se.carlsmeister.strive.data.UNIT_KEY
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.draft
import se.carlsmeister.strive.library.Marked
import se.carlsmeister.strive.library.label
import se.carlsmeister.strive.library.line
import strive.shared.generated.resources.Res
import strive.shared.generated.resources.about_settings
import strive.shared.generated.resources.alternative
import strive.shared.generated.resources.change_in_edit
import strive.shared.generated.resources.equipment
import strive.shared.generated.resources.exercise_details
import strive.shared.generated.resources.exercise_options
import strive.shared.generated.resources.figure_line
import strive.shared.generated.resources.in_my_programmes
import strive.shared.generated.resources.instructions
import strive.shared.generated.resources.mark_test
import strive.shared.generated.resources.mark_test_line
import strive.shared.generated.resources.mark_yes_line
import strive.shared.generated.resources.no_workouts
import strive.shared.generated.resources.primary
import strive.shared.generated.resources.secondary
import strive.shared.generated.resources.sticky_note
import strive.shared.generated.resources.tab_history
import strive.shared.generated.resources.tips
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** An exercise's page (#60, EX-05): what About says, from the library's search to the page. */
@OptIn(ExperimentalTestApi::class)
class AboutFlowTest {
    /** From the library to [name]'s page, once the library has left the screen. */
    private suspend fun ComposeUiTest.openPage(name: String) {
        search(name)
        tap(button(name))
        see(hasText(getString(Res.string.about_settings)))
        waitFor { !shows(hasSetTextAction()) }
    }

    private val inKg = SemanticsMatcher("a text that ends in kg") { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.endsWith("kg") }
    }

    @Test
    fun theMarkMenuSaysWhatEachChoiceDoesAndTicksTheCurrentOne() = flow { graph ->
        fun bench() = graph.named(Bench).single()
        graph.exercises.setMark(bench().id, Mark.Yes)
        openLibrary()
        openPage(Bench)
        val row = button(getString(Res.string.in_my_programmes))
        tap(row)
        val options = hasClickAction() and hasAnyAncestor(hasTestTag("glass-menu"))
        see(options)
        assertEquals(5, onAllNodes(options).fetchSemanticsNodes().size)
        for (mark in Marked) {
            onNode(options and hasText(getString(mark.label)) and hasText(getString(mark.line)))
                .assert(if (mark == Mark.Yes) isSelected() else isNotSelected())
        }
        pick(Res.string.mark_test)
        see(row and hasText(getString(Res.string.mark_test)))
        assertTrue(shows(hasText(getString(Res.string.mark_test_line))))
        assertEquals(false, shows(hasText(getString(Res.string.mark_yes_line))))
        assertEquals(Mark.Test, bench().mark)
    }

    @Test
    fun anExerciseInLbReadsItsStepAndBarInLb() = inEnglish {
        flow { graph ->
            graph.exercises.setSettings(graph.named(Bench).single().id, 5.0, 45.0, WeightUnit.Lb)
            openLibrary()
            openPage(Bench)
            for (text in listOf("5 lb", "45 lb", "lb")) see(hasText(text))
            assertEquals(false, shows(inKg))
        }
    }

    @Test
    fun anExerciseWithoutAUnitFollowsTheAppsDefault() = inEnglish {
        flow { graph ->
            openLibrary()
            openPage("Incline Press DB")
            for (text in listOf("2 kg", "kg")) see(hasText(text))
            graph.settings.put(UNIT_KEY, "lb")
            for (text in listOf("2 lb", "lb")) see(hasText(text))
            assertEquals(false, shows(inKg))
        }
    }

    /** As the form and the workout's settings read it. */
    @Test
    fun anExerciseWithoutAStepReadsTwoAndAHalf() = inEnglish {
        flow { graph ->
            graph.settings.put(UNIT_KEY, "lb")
            openLibrary()
            openPage(graph.library().first { !it.archived && it.type == ExerciseType.BodyweightReps && it.step == null }.name)
            see(hasText("2.5 lb"))
        }
    }

    /** In the sheet over a workout the tabs stay over the scroll, so one can be chosen from far down About. */
    @Test
    fun aTabChosenFarDownTheSheetShowsAtOnce() = flow { graph ->
        startWorkout()
        graph.sessions.add(graph.sessions.open().first()!!.id, listOf(graph.named(Bench).single().id))
        tapIcon(Res.string.exercise_options)
        tap(Res.string.exercise_details)
        val last = hasText(getString(Res.string.change_in_edit))
        see(last)
        onNode(last).performScrollTo()
        waitForIdle()
        mainClock.autoAdvance = false
        onNode(button(getString(Res.string.tab_history))).performClick()
        // Within the fade, which takes 250 ms.
        mainClock.advanceTimeBy(100)
        onNode(hasText(getString(Res.string.no_workouts))).assertIsDisplayed()
        mainClock.autoAdvance = true
    }

    @Test
    fun theStepsAndTipsAreInTheAppsLanguage() {
        inEnglish { benchReads(swedish = false) }
        inSwedish { benchReads(swedish = true) }
    }

    /** Bench's page shows its first step and its first tip in the one language and not in the other. */
    private fun benchReads(swedish: Boolean) = flow { graph ->
        val bench = graph.named(Bench).single()
        val english = listOf(bench.stepsEn.lines().first().removePrefix("1. "), bench.tipsEn.lines().first())
        val inTheOther = listOf(bench.stepsSv.lines().first().removePrefix("1. "), bench.tipsSv.lines().first())
        for ((en, sv) in english.zip(inTheOther)) assertTrue(en != sv, "'$en' is the same in both languages")
        openLibrary()
        openPage(Bench)
        for (text in if (swedish) inTheOther else english) see(hasText(text))
        for (text in if (swedish) english else inTheOther) assertEquals(false, shows(hasText(text)), text)
    }

    @Test
    fun aSectionWithoutContentIsLeftOut() = flow { graph ->
        val name = "Zz Hold"
        val id = graph.exercises.create(ExerciseDraft(name, Muscle.Core), swedish = false)!!
        openLibrary()
        openPage(name)
        for (text in listOf(Res.string.figure_line, Res.string.primary, Res.string.about_settings)) see(hasText(getString(text)))
        val filled = listOf(Res.string.secondary, Res.string.instructions, Res.string.equipment, Res.string.sticky_note)
        val empty = listOf(Res.string.tips, Res.string.alternative)
        for (text in filled + empty) assertEquals(false, shows(hasText(getString(text))), text.key)
        val more = graph.exercises.byId(id).first()!!.draft(swedish = false)
            .copy(secondary = listOf(Muscle.Back), steps = "Hold still", equipment = "Annat", note = "Breathe")
        assertTrue(graph.exercises.update(id, more, swedish = false))
        for (text in filled) see(hasText(getString(text)))
        assertEquals(false, shows(hasText(getString(Res.string.tips))))
    }
}
