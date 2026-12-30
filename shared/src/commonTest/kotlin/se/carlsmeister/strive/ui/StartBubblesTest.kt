package se.carlsmeister.strive.ui

import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class StartBubblesTest {
    @Test
    fun aWorkoutOpenOffersOnlyToContinueIt() =
        assertEquals(listOf(StartChoice.Continue), startChoices(workoutOpen = true, templates = true))

    @Test
    fun withoutATemplateStartOffersToCreateOneFirst() =
        assertEquals(
            listOf(StartChoice.Create, StartChoice.Empty, StartChoice.Template, StartChoice.Run), startChoices(workoutOpen = false, templates = false),
        )

    @Test
    fun aTemplateIsOfferedBetweenAnEmptyWorkoutAndARun() =
        assertEquals(listOf(StartChoice.Empty, StartChoice.Template, StartChoice.Run), startChoices(workoutOpen = false, templates = true))

    @Test
    fun oneBubbleSitsOverStartLiftedByTheBarAboveIt() {
        assertEquals(listOf(DpOffset(0.dp, (-160).dp)), bubbleCentres(1))
        assertEquals(listOf(DpOffset(0.dp, (-220).dp)), bubbleCentres(1, lift = 60.dp))
    }

    @Test
    fun threeAndFourBubblesTakeTheBoardsPositions() {
        assertEquals(listOf(DpOffset((-112).dp, (-106).dp), DpOffset(0.dp, (-164).dp), DpOffset(112.dp, (-106).dp)), bubbleCentres(3))
        assertEquals(listOf(DpOffset((-112).dp, (-106).dp), DpOffset((-47).dp, (-157).dp), DpOffset(47.dp, (-157).dp), DpOffset(112.dp, (-106).dp)), bubbleCentres(4))
    }

    /** In the boards' px at density 3: 382 dp for a full row, 263 for SH-04-none's two, with 24 of padding. */
    @Test
    fun aGridOfFewerThanThreeIsAsWideAsItsBubbles() =
        assertEquals(listOf(430, 788, 1146, 1146, 1146), listOf(1, 2, 3, 5, 11).map { gridWidth(1146, padding = 72, items = it) })

    @Test
    fun aCountNoBoardDrawsIsRefused() {
        for (count in listOf(0, 2, 5)) assertFailsWith<IllegalArgumentException>("$count") { bubbleCentres(count) }
    }
}
