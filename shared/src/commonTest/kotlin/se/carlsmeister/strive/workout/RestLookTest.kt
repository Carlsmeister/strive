package se.carlsmeister.strive.workout

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import se.carlsmeister.strive.data.Rest
import se.carlsmeister.strive.theme.Motion
import se.carlsmeister.strive.theme.calm
import se.carlsmeister.strive.theme.win
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RestLookTest {
    private val rest = Rest(startedAt = 0, seconds = 60, setId = 2)
    private val third = NextSet("Bench Press BB", 3, 3)

    /** The look with [left] seconds of [rest] to go. */
    private fun look(left: Int, rest: Rest = this.rest, reduceMotion: Boolean = false) = restLook(rest, (60 - left) * 1_000L, third, reduceMotion)

    private fun ended(next: NextSet?, reduceMotion: Boolean = false) = restLook(rest.copy(over = true), 60_000, next, reduceMotion)

    @Test
    fun aRestWithoutASetIsAFreeRest() {
        assertEquals(RestTitle.Free, look(58, rest.copy(setId = null)).title)
        assertEquals(RestTitle.AfterSet, look(58).title)
    }

    @Test
    fun theLastThreeSecondsAreTealAndPulse() {
        assertEquals(RestTone.Counting, look(4).tone)
        assertFalse(look(4).pulses)
        for (left in 3 downTo 1) {
            assertEquals(RestTone.Last, look(left).tone, "$left s left")
            assertTrue(look(left).pulses, "$left s left")
        }
    }

    @Test
    fun anEndedRestIsLimeAndNamesTheNextSet() {
        assertEquals(RestTone.Over, ended(third).tone)
        assertEquals(RestTitle.Over(3), ended(third).title)
        assertTrue(ended(third).pops)
        assertEquals(RestTitle.Over(null), ended(null).title)
        assertEquals(RestTitle.Over(null), ended(NextSet("Bench Press BB", null, 3)).title)
    }

    @Test
    fun underReduceMotionNothingPulsesPopsOrTravels() {
        val looks = listOf(look(60, reduceMotion = true), look(2, reduceMotion = true), ended(third, reduceMotion = true))
        for (l in looks) assertEquals(listOf(false, false, false), listOf(l.pulses, l.pops, l.travels), "${l.tone}")
        assertEquals(listOf(RestTone.Counting, RestTone.Last, RestTone.Over), looks.map { it.tone })
    }

    /** How the card leaves when [rest] goes at [at], by default with 30 of its 60 s left. */
    private fun exit(rest: Rest = this.rest, at: Long = 30_000, dockOpen: Boolean = false, reduceMotion: Boolean = false) =
        restExit(rest, at, dockOpen, reduceMotion)

    @Test
    fun theCardOfARestThatEndedWhileAwayGoesAtOnce() {
        assertEquals(RestExit.AtOnce, exit(at = 60_000))
        assertEquals(RestExit.AtOnce, exit(at = 600_000))
    }

    @Test
    fun aSkippedRestsCardFades() = assertEquals(RestExit.Fade, exit(at = 59_999))

    @Test
    fun anEndedRestsCardDropsAsItFades() = assertEquals(RestExit.Drop, exit(rest.copy(over = true), at = 60_600))

    @Test
    fun theCardGoesAtOnceUnderAnOpenDock() {
        assertEquals(RestExit.AtOnce, exit(dockOpen = true))
        assertEquals(RestExit.AtOnce, exit(rest.copy(over = true), at = 60_600, dockOpen = true))
    }

    @Test
    fun underReduceMotionAnEndedRestsCardOnlyFades() =
        assertEquals(RestExit.Fade, exit(rest.copy(over = true), at = 60_600, reduceMotion = true))

    /** MO-rest draws the pulse to 1.04 and the pop to 1.14. */
    @Test
    fun thePulseAndThePopPeakWhereTheBoardDrawsThem() {
        fun peak(spec: SpringSpec<Float>, velocity: Float): Float {
            val kick = TargetBasedAnimation(spec, Float.VectorConverter, 1f, 1f, velocity)
            return (0L..500L).maxOf { kick.getValueFromNanos(it * 1_000_000) }
        }
        assertEquals(1.04f, peak(Motion.calm(), RestPulseVelocity), 0.002f)
        assertEquals(1.14f, peak(Motion.win(), RestPopVelocity), 0.002f)
    }
}
