package se.carlsmeister.strive.plan

import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.PlannedSet
import se.carlsmeister.strive.workout.Field
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AimsTest {
    private fun typed(aim: Aim, keys: String): Field = keys.fold(Field("")) { f, k -> aim.key(f, k, '.') }

    @Test
    fun eightDashOneZeroReadsAsARange() {
        val f = typed(Aim.Reps, "8–10")
        assertEquals("8–10", f.text)
        assertEquals(8..10, PlannedSet().with(Aim.Reps, f).reps)
        assertEquals("8–10", PlannedSet(reps = 8..10).field(Aim.Reps, 120, swedish = false).text)
    }

    @Test
    fun aRangeTypedBackwardsTurnsRound() {
        fun reps(keys: String) = PlannedSet().with(Aim.Reps, typed(Aim.Reps, keys)).reps
        assertEquals(listOf(8..10, 8..8, 8..8, null), listOf(reps("10–8"), reps("8–"), reps("8–8"), reps("8⌫")))
    }

    @Test
    fun aStepMovesBothEnds() {
        fun stepped(aim: Aim, text: String, by: Int) = aim.step(Field(text), by, '.').text
        assertEquals(
            listOf("9–11", "7–9", "9–11", "2", "1–3"),
            listOf(
                stepped(Aim.Reps, "8–10", 1), stepped(Aim.Reps, "8–10", -1), stepped(Aim.Reps, "10–8", 1), stepped(Aim.Rir, "1", 1),
                stepped(Aim.Reps, "1–3", -1),
            ),
        )
        assertEquals(listOf("1", "0", ""), listOf(stepped(Aim.Reps, "", 1), stepped(Aim.Rir, "", 1), stepped(Aim.Rir, "", -1)))
    }

    @Test
    fun aKeyOutsideTheLimitsDoesNothing() = assertEquals(
        listOf("1", "10", "8", "0–2", "8–"),
        listOf(typed(Aim.Rir, "12"), typed(Aim.Rir, "10"), typed(Aim.Reps, "08"), typed(Aim.Rir, "0–2"), typed(Aim.Reps, "–8––")).map { it.text },
    )

    @Test
    fun aRefusedKeyLeavesAFilledFieldAlone() {
        val filled = Field("8–10", fresh = true)
        assertEquals(listOf(filled, filled), listOf(Aim.Reps.key(filled, '0', '.'), Aim.Reps.key(filled, '–', '.')))
        assertEquals(listOf("5", "0–3"), listOf(typed(Aim.Rir, "05").text, typed(Aim.Rir, "0–03").text))
    }

    @Test
    fun aSledPushTakesMetresAndTime() {
        assertEquals(listOf(Aim.Metres, Aim.Seconds), aims(ExerciseType.Distance))
        val set = PlannedSet().with(Aim.Metres, typed(Aim.Metres, "40")).with(Aim.Seconds, typed(Aim.Seconds, "130"))
        assertEquals(PlannedSet(metres = 40.0, seconds = 90), set)
    }

    @Test
    fun aSetsAimsReadAsTheToastSaysThem() {
        fun reps(set: PlannedSet) = set.aimsText(ExerciseType.WeightReps, swedish = false)
        assertEquals(
            listOf("8–10 @ 2", "8–10", "@ 2", null),
            listOf(reps(PlannedSet(reps = 8..10, rir = 2..2)), reps(PlannedSet(reps = 8..10)), reps(PlannedSet(rir = 2..2)), reps(PlannedSet())),
        )
        assertEquals("40 m · 1:30", PlannedSet(metres = 40.0, seconds = 90).aimsText(ExerciseType.Distance, swedish = false))
        assertNull(PlannedSet().aimsText(ExerciseType.Distance, swedish = false))
    }

    @Test
    fun anEmptiedValueIsNone() {
        val all = PlannedSet(reps = 8..10, rir = 2..3, weight = 80.0, metres = 40.0, seconds = 90, rest = 120)
        fun without(aim: Aim) = when (aim) {
            Aim.Reps -> all.copy(reps = null)
            Aim.Rir -> all.copy(rir = null)
            Aim.Metres -> all.copy(metres = null)
            Aim.Seconds -> all.copy(seconds = null)
            Aim.Rest -> all.copy(rest = null)
            Aim.Weight -> all.copy(weight = null)
        }
        for (aim in Aim.entries) assertEquals(without(aim), all.with(aim, Field("")), "$aim")
        for (aim in listOf(Aim.Weight, Aim.Metres, Aim.Seconds)) assertEquals(without(aim), all.with(aim, typed(aim, "0")), "$aim")
        assertEquals(all.copy(rest = 0), all.with(Aim.Rest, typed(Aim.Rest, "0")))
    }
}
