package se.carlsmeister.strive.plan

import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.PlannedSet
import se.carlsmeister.strive.data.SetKind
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
    }

    @Test
    fun aDigitReplacesALoneZero() =
        assertEquals(listOf("5", "0–3"), listOf(typed(Aim.Rir, "05").text, typed(Aim.Rir, "0–03").text))

    @Test
    fun theRangeKeyWidensASingleTarget() {
        fun onEight(keys: String) = keys.fold(Field("8", fresh = true)) { f, k -> Aim.Reps.key(f, k, '.') }.text
        assertEquals(listOf("8–10", "1"), listOf(onEight("–10"), onEight("1")))
        assertEquals(Field(""), Aim.Reps.key(Field(""), '–', '.'))
    }

    @Test
    fun eachTypesAimsHaveTheirOwnStepsAndSeparators() {
        val strength = listOf(ExerciseType.WeightReps, ExerciseType.BodyweightReps, ExerciseType.Reps)
        assertEquals(strength.map { listOf(Aim.Reps, Aim.Rir) } + listOf(listOf(Aim.Seconds)), (strength + ExerciseType.Time).map(::aims))
        val opened = mapOf(Aim.Metres to "100", Aim.Seconds to "1:30", Aim.Rest to "2:00", Aim.Weight to "80")
        assertEquals(
            mapOf(Aim.Metres to ("50" to "150"), Aim.Seconds to ("1:25" to "1:35"), Aim.Rest to ("1:45" to "2:15"), Aim.Weight to ("77,5" to "82,5")),
            opened.mapValues { (aim, text) -> aim.step(Field(text), -1, ',').text to aim.step(Field(text), 1, ',').text },
        )
        assertEquals(
            mapOf(Aim.Reps to '–', Aim.Rir to '–', Aim.Metres to ',', Aim.Seconds to null, Aim.Rest to null, Aim.Weight to ','),
            Aim.entries.associateWith { it.separator(',') },
        )
    }

    @Test
    fun nextWalksASetsAimsThenTheNextSetsAndEndsOnTheLast() {
        fun walk(type: ExerciseType) = generateSequence(0 to aims(type).first()) { (set, aim) -> nextAim(type, sets = 3, set, aim) }.take(9).toList()
        assertEquals(listOf(0 to Aim.Reps, 0 to Aim.Rir, 1 to Aim.Reps, 1 to Aim.Rir, 2 to Aim.Reps, 2 to Aim.Rir), walk(ExerciseType.WeightReps))
        assertEquals(
            listOf(0 to Aim.Metres, 0 to Aim.Seconds, 1 to Aim.Metres, 1 to Aim.Seconds, 2 to Aim.Metres, 2 to Aim.Seconds), walk(ExerciseType.Distance),
        )
        assertEquals(listOf(0 to Aim.Seconds, 1 to Aim.Seconds, 2 to Aim.Seconds), walk(ExerciseType.Time))
        for (aim in listOf(Aim.Rest, Aim.Weight)) assertNull(nextAim(ExerciseType.WeightReps, sets = 3, set = 0, aim), "$aim")
    }

    @Test
    fun aTypedWeightIsEveryWorkingSetsAndAnotherValueItsSetsAlone() {
        val sets = listOf(PlannedSet(SetKind.Warmup, weight = 20.0), PlannedSet(), PlannedSet(SetKind.Failure), PlannedSet(SetKind.Drop, weight = 40.0))
        assertEquals(listOf(20.0, 80.0, 80.0, 40.0), sets.typed(1, Aim.Weight, Field("80")).map { it.weight })
        assertEquals(listOf(20.0, null, null, 40.0), sets.typed(1, Aim.Weight, Field("")).map { it.weight })
        assertEquals(listOf(null, null, 8..8, null), sets.typed(2, Aim.Reps, Field("8")).map { it.reps })
    }

    @Test
    fun aRestNotSetOpensOnTheDefault() {
        fun rest(set: PlannedSet) = set.field(Aim.Rest, defaultRest = 120, swedish = false).text
        assertEquals(listOf("2:00", "1:30", "0:00"), listOf(rest(PlannedSet()), rest(PlannedSet(rest = 90)), rest(PlannedSet(rest = 0))))
    }

    @Test
    fun aRestSteppedBackToTheDefaultIsNotSet() {
        val longer = Aim.Rest.step(PlannedSet().field(Aim.Rest, defaultRest = 120, swedish = false), 1, '.')
        val back = Aim.Rest.step(longer, -1, '.')
        fun rests(f: Field, unsetRest: Int?) = List(2) { PlannedSet(rest = 90) }.typed(0, Aim.Rest, f, unsetRest).map { it.rest }
        assertEquals(listOf(135, 90), rests(longer, unsetRest = 120))
        assertEquals(listOf(null, 90), rests(back, unsetRest = 120))
        // One that had a rest of its own as the keypad opened keeps it, though it is the default too.
        assertEquals(listOf(120, 90), rests(back, unsetRest = null))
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
