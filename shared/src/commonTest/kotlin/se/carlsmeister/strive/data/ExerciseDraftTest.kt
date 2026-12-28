package se.carlsmeister.strive.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExerciseDraftTest {
    @Test
    fun saveWaitsForANameAndAPrimaryMuscle() {
        assertFalse(ExerciseDraft().ready)
        assertFalse(ExerciseDraft(name = "Copenhagen Plank").ready)
        assertFalse(ExerciseDraft(name = "  ", primary = Muscle.Core).ready)
        assertTrue(ExerciseDraft(name = "Copenhagen Plank", primary = Muscle.Core).ready)
    }

    @Test
    fun equipmentFillsTheStepAndTheBar() {
        fun filled(key: String, unit: WeightUnit = WeightUnit.Kg) = ExerciseDraft(bar = 20.0).withEquipment(key, unit).let { it.step to it.bar }
        assertEquals(2.5 to 20.0, filled("Skivstång"))
        assertEquals(2.5 to 7.5, filled("EZ-stång"))
        assertEquals(2.0 to null, filled("Hantlar"))
        assertEquals(4.0 to null, filled("Kettlebell"))
        assertEquals(5.0 to null, filled("Maskin"))
        assertEquals(2.5 to null, filled("Kroppsvikt"))
        assertEquals(2.5 to 45.0, filled("Skivstång", WeightUnit.Lb))
    }

    // Not the enum's order.
    private val opened = listOf(Muscle.Triceps, Muscle.Shoulders, Muscle.Core)

    @Test
    fun aSecondaryMuscleUntickedAndTickedAgainIsNoChange() {
        val draft = ExerciseDraft(secondary = opened)
        val without = draft.withSecondary(Muscle.Triceps, opened)
        assertEquals(listOf(Muscle.Shoulders, Muscle.Core), without.secondary)
        assertEquals(draft, without.withSecondary(Muscle.Triceps, opened))
    }

    @Test
    fun newSecondaryMusclesFollowTheOpenedOnesInTheListsOrder() {
        val draft = ExerciseDraft(secondary = opened).withSecondary(Muscle.Forearms, opened).withSecondary(Muscle.Back, opened)
        assertEquals(opened + Muscle.Back + Muscle.Forearms, draft.secondary)
    }

    @Test
    fun theStepsReadOneByOneWithoutTheirNumbers() {
        fun exercise(en: String, sv: String) = Exercise(
            1, "Plank", emptyList(), Muscle.Core, emptyList(), "", "", ExerciseType.Time, false, null, null, Category.Strength, en, "", sv, "",
            null, null,
        )
        val both = exercise("1. Sit.\n\n2. 2.5 kg plates on.\n10. Stand.", "1. Sitt.")
        assertEquals(listOf("Sit.", "2.5 kg plates on.", "Stand."), both.stepLines(false))
        assertEquals(listOf("Sitt."), both.stepLines(true))
        assertEquals(listOf("Sit."), exercise("1. Sit.", "").stepLines(true))
        assertEquals(emptyList(), exercise("", "").stepLines(false))
    }
}
