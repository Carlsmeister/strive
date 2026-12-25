package se.carlsmeister.strive.workout

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class WorkoutReadsTest {
    /** The workout screen redraws on every set written, and the whole history would be read again each time (#59). */
    @Test
    fun theWorkoutScreenNeverReadsTheWholeHistory() {
        val readers = File("src/commonMain/kotlin/se/carlsmeister/strive/workout").walkTopDown()
            .filter { it.extension == "kt" && ".history()" in it.readText() }.map { it.name }.toList()
        assertEquals(listOf("HistoryScreen.kt"), readers)
    }
}
