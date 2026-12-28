package se.carlsmeister.strive.library

import androidx.compose.runtime.saveable.SaverScope
import se.carlsmeister.strive.data.Category
import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.Mark
import se.carlsmeister.strive.data.Muscle
import kotlin.test.Test
import kotlin.test.assertEquals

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
    fun theSwapAlternativeComesFirst() {
        val d = exercise("D", pattern = "Armar")
        val a = exercise("A", mark = Mark.Sub).copy(alternativeId = d.id)
        val b = exercise("B", mark = Mark.Sub)
        val c = exercise("C")
        assertEquals(listOf(d, b), alternatives(listOf(a, b, c, d), a))
        val same = exercise("D", mark = Mark.Sub)
        assertEquals(listOf(same, b), alternatives(listOf(a, b, c, same), a))
        assertEquals(listOf(b), alternatives(listOf(a, b, c), a))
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
