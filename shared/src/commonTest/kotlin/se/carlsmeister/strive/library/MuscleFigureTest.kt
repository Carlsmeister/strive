package se.carlsmeister.strive.library

import se.carlsmeister.strive.data.Muscle
import kotlin.test.Test
import kotlin.test.assertEquals

class MuscleFigureTest {
    @Test
    fun everyMuscleHasMarksOfItsOwn() {
        val marks = Muscle.entries.associateWith { it.marks }
        assertEquals(emptySet(), marks.filterValues { it.front.isEmpty() && it.back.isEmpty() }.keys)
        assertEquals(Muscle.entries.size, marks.values.toSet().size, "two muscles look the same")
    }

    @Test
    fun fullBodyMarksWhatEveryOtherMuscleDoes() {
        val others = (Muscle.entries - Muscle.FullBody).map { it.marks }
        assertEquals(others.flatMap { it.front }.toSet() to others.flatMap { it.back }.toSet(), Muscle.FullBody.marks.let { it.front.toSet() to it.back.toSet() })
    }
}
