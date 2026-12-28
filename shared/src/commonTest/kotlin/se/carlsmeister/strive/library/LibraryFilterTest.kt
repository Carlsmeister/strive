package se.carlsmeister.strive.library

import androidx.compose.runtime.saveable.SaverScope
import se.carlsmeister.strive.data.Category
import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.Mark
import se.carlsmeister.strive.data.Muscle
import se.carlsmeister.strive.data.Performance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryFilterTest {
    private fun exercise(
        name: String, primary: Muscle = Muscle.Chest, pattern: String = "Horisontell press", equipment: String = "Skivstång",
        aliases: List<String> = emptyList(), category: Category = Category.Strength, mark: Mark? = null,
    ) = Exercise(
        id = name.hashCode().toLong(), name = name, aliases = aliases, primary = primary, secondary = emptyList(), pattern = pattern,
        equipment = equipment, type = ExerciseType.WeightReps, perSide = false, step = null, bar = null, category = category,
        stepsEn = "", tipsEn = "", stepsSv = "", tipsSv = "", mark = mark, note = null,
    )

    private val bench = exercise("Bench Press BB", aliases = listOf("Bänkpress"))
    private val fly = exercise("Fly DB", equipment = "Hantlar")
    private val curl = exercise("Biceps Curl DB", primary = Muscle.Biceps, pattern = "Armar", equipment = "Hantlar")
    private val stretch = exercise("Chest Stretch", category = Category.Mobility)
    private val bike = exercise("Stationary Bike", primary = Muscle.Quads, category = Category.Conditioning)
    private val pecDec = exercise("Pec Dec", mark = Mark.No)
    private val all = listOf(curl, fly, bench, stretch, bike, pecDec)

    private fun names(groups: Map<Muscle, List<Exercise>>) = groups.mapValues { (_, list) -> list.map { it.name } }

    @Test
    fun theDefaultListIsStrengthByMuscleInOrderWithoutNej() = assertEquals(
        mapOf(Muscle.Chest to listOf("Bench Press BB", "Fly DB"), Muscle.Biceps to listOf("Biceps Curl DB")),
        names(filter(all, LibraryFilter())),
    )

    @Test
    fun searchMatchesAnAliasRegardlessOfCase() =
        assertEquals(mapOf(Muscle.Chest to listOf("Bench Press BB")), names(filter(all, LibraryFilter(query = "bänk"))))

    @Test
    fun searchFindsMobilityToo() =
        assertEquals(mapOf(Muscle.Chest to listOf("Chest Stretch")), names(filter(all, LibraryFilter(query = "stretch"))))

    @Test
    fun aPatternChipKeepsThatPattern() =
        assertEquals(mapOf(Muscle.Biceps to listOf("Biceps Curl DB")), names(filter(all, LibraryFilter(chip = Chip.Pattern("Armar")))))

    @Test
    fun theMobilityChipShowsOnlyMobility() =
        assertEquals(mapOf(Muscle.Chest to listOf("Chest Stretch")), names(filter(all, LibraryFilter(chip = Chip.Of(Category.Mobility)))))

    @Test
    fun equipmentFiltersCombine() = assertEquals(
        mapOf(Muscle.Chest to listOf("Fly DB"), Muscle.Biceps to listOf("Biceps Curl DB")),
        names(filter(all, LibraryFilter(equipment = setOf("Hantlar")))),
    )

    @Test
    fun tickingNejShowsThoseToo() = assertEquals(
        listOf("Bench Press BB", "Fly DB", "Pec Dec"),
        names(filter(all, LibraryFilter(marks = Mark.entries.toSet() + null))).getValue(Muscle.Chest),
    )

    @Test
    fun alternativesLeaveOutTheExerciseItselfAndStartWithItsPattern() = assertEquals(
        listOf("Chest Stretch", "Fly DB", "Pec Dec", "Stationary Bike", "Biceps Curl DB"),
        alternativeChoices(bench.id, "Horisontell press", all, query = " ").map { it.name },
    )

    @Test
    fun aSearchForAnAlternativeMatchesAnAliasRegardlessOfCase() =
        assertEquals(listOf(bench), alternativeChoices(fly.id, "Armar", all, query = "bänk "))

    @Test
    fun anArchivedExerciseIsFoundOnlyBySearching() {
        val old = exercise("Floor Press BB").copy(archived = true)
        val oldNo = exercise("Floor Fly DB", mark = Mark.No).copy(archived = true)
        val some = listOf(old, oldNo)
        assertEquals(emptyMap(), filter(some, LibraryFilter(query = " ")))
        assertEquals(emptyMap(), filter(some, LibraryFilter(chip = Chip.Pattern("Horisontell press"))))
        assertEquals(mapOf(Muscle.Chest to listOf(oldNo, old)), filter(some, LibraryFilter(query = "floor")))
    }

    @Test
    fun eachMuscleSortsByNameUseOrLastUse() {
        val (a, b, c, d) = listOf("A", "B", "C", "D").map { exercise(it) }
        val log = mapOf(b.id to Performance(1, 300, emptyList()), c.id to Performance(5, 100, emptyList()))
        fun order(sort: Sort) = filter(listOf(d, c, b, a), LibraryFilter(), sort, log).getValue(Muscle.Chest)
        assertEquals(listOf(a, b, c, d), order(Sort.Name))
        assertEquals(listOf(c, b, a, d), order(Sort.MostUsed))
        assertEquals(listOf(b, c, a, d), order(Sort.LastUsed))
    }

    @Test
    fun aSearchMatchesNamesAndAliasesOnly() {
        assertTrue(bench.matches(" bänk ") && bench.matches("press"))
        assertFalse(bench.matches("zercher") || bench.matches("Skivstång"))
        assertEquals("Bänkpress", bench.aliasFor("bänk"))
        assertNull(bench.aliasFor("press")) // the name matches too
        assertNull(bench.aliasFor(" "))
    }

    @Test
    fun alternativesAreItsOwnFirstThenItsPattern() {
        val own = exercise("Z", pattern = "Armar", mark = Mark.No)
        val a = exercise("A").copy(alternativeId = own.id)
        val b = exercise("B")
        val c = exercise("C", mark = Mark.Sub)
        val stretch = exercise("Stretch", category = Category.Mobility)
        val other = exercise("Other", pattern = "Armar")
        assertEquals(listOf(own, b, c), alternatives(listOf(c, stretch, other, a, b, own), a))
        val same = own.copy(pattern = a.pattern)
        assertEquals(listOf(same, b, c), alternatives(listOf(a, b, c, same), a))
        assertEquals(listOf(b, c), alternatives(listOf(a, b, c), a)) // its own is archived, so not in the list
    }

    /** A swap refuses another type once a set is logged (#92), and one pattern may hold two muscles, as "Armar" does. */
    @Test
    fun alternativesOfItsTypeThenItsMuscleComeFirst() {
        val a = exercise("A")
        val dip = exercise("B").copy(type = ExerciseType.BodyweightReps)
        val biceps = exercise("C", primary = Muscle.Biceps)
        val far = exercise("D", primary = Muscle.Biceps).copy(type = ExerciseType.BodyweightReps)
        val y = exercise("y")
        val z = exercise("Z")
        assertEquals(listOf(y, z, biceps, dip, far), alternatives(listOf(far, dip, z, a, biceps, y), a))
    }

    @Test
    fun theSearchAndTheFilterNarrowTheAlternatives() {
        val own = exercise("Dip", pattern = "Armar", mark = Mark.No)
        val a = exercise("A").copy(alternativeId = own.id)
        val b = exercise("Press")
        val no = exercise("Fly", mark = Mark.No)
        fun shown(f: LibraryFilter) = listed(listOf(own, no, b), a, f)
        assertEquals(listOf(own, b), shown(LibraryFilter()))
        assertEquals(listOf(own), shown(LibraryFilter(query = "dip")))
        assertEquals(listOf(b), shown(LibraryFilter(chip = Chip.Pattern(b.pattern))))
        assertEquals(emptyList(), shown(LibraryFilter(equipment = setOf("Kabel"))))
        val stretch = exercise("Stretch", category = Category.Mobility)
        assertEquals(listOf(stretch), listed(listOf(stretch), a, LibraryFilter()))
    }

    @Test
    fun exercisesWithoutAPatternAreNoAlternatives() {
        val one = exercise("One", pattern = "", mark = Mark.Sub)
        val two = exercise("Two", pattern = "", mark = Mark.Sub)
        assertEquals(emptyList(), alternatives(listOf(one, two), one))
    }

    @Test
    fun theFilterSurvivesSavingAndRestoring() {
        val scope = SaverScope { true }
        for (f in listOf(
            LibraryFilter(),
            LibraryFilter("bänk", Chip.Pattern("Horisontell press"), setOf("Hantlar", "Kabel"), setOf(Mark.No, null)),
            LibraryFilter(chip = Chip.Of(Category.Mobility), marks = emptySet()),
        )) {
            val saved = with(LibraryFilterSaver) { scope.save(f) }!!
            assertEquals(f, LibraryFilterSaver.restore(saved))
        }
    }
}
