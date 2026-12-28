package se.carlsmeister.strive.library

import androidx.compose.runtime.saveable.listSaver
import se.carlsmeister.strive.data.Category
import se.carlsmeister.strive.data.Exercise
import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.Mark
import se.carlsmeister.strive.data.Muscle
import se.carlsmeister.strive.data.Performance
import se.carlsmeister.strive.workout.bestSet
import se.carlsmeister.strive.workout.setText

/** One chip in the library's row: one of Carl's movement patterns, or mobility or conditioning (decision 36). */
internal sealed interface Chip {
    data class Pattern(val name: String) : Chip
    data class Of(val category: Category) : Chip
}

/** Nej starts unticked, which is how NO exercises stay hidden until asked for (#17 choice 12b). */
internal val DefaultMarks: Set<Mark?> = setOf(Mark.Yes, Mark.Sub, Mark.Test, null)

internal data class LibraryFilter(
    val query: String = "",
    val chip: Chip? = null,
    val equipment: Set<String> = emptySet(),
    val marks: Set<Mark?> = DefaultMarks,
) {
    /** The filter button fills while a filter is on (#17 R1). */
    val filtering get() = equipment.isNotEmpty() || marks != DefaultMarks
}

/** Keeps the filter while an exercise is open on top of the library; Android needs plain strings and lists to save it. */
@Suppress("UNCHECKED_CAST")
internal val LibraryFilterSaver = listSaver<LibraryFilter, Any>(
    save = { f ->
        val chip = when (val c = f.chip) {
            is Chip.Pattern -> "p:" + c.name
            is Chip.Of -> "c:" + c.category.key
            null -> ""
        }
        listOf(f.query, chip, ArrayList(f.equipment), ArrayList(f.marks.map { it?.name ?: "" }))
    },
    restore = { saved ->
        val chip = (saved[1] as String).let {
            when {
                it.startsWith("p:") -> Chip.Pattern(it.drop(2))
                it.startsWith("c:") -> Chip.Of(Category.of(it.drop(2)))
                else -> null
            }
        }
        LibraryFilter(saved[0] as String, chip, (saved[2] as List<String>).toSet(),
            (saved[3] as List<String>).map { if (it.isEmpty()) null else Mark.valueOf(it) }.toSet())
    },
)

internal enum class Sort { Name, MostUsed, LastUsed }

/**
 * The library's sections: exercises grouped by primary muscle in [Muscle] order, within each by [sort]: A–Ö, or by their [performances],
 * the most workouts or the latest first, then A–Ö, those never logged last. Without a search or a category chip it lists strength only; a
 * search reaches every category. An archived exercise is listed only by a search, which finds it whatever its mark.
 */
internal fun filter(
    exercises: List<Exercise>, f: LibraryFilter, sort: Sort = Sort.Name, performances: Map<Long, Performance> = emptyMap(),
): Map<Muscle, List<Exercise>> {
    val searching = f.query.isNotBlank()
    val byName = compareBy<Exercise> { it.name.lowercase() }
    return exercises.asSequence()
        .filter { f.keeps(it) }
        .filter { searching || f.chip != null || it.category == Category.Strength }
        .filter { if (it.archived) searching else it.mark in f.marks }
        .sortedWith(when (sort) {
            Sort.Name -> byName
            Sort.MostUsed -> compareByDescending<Exercise> { performances[it.id]?.workouts }.then(byName)
            Sort.LastUsed -> compareByDescending<Exercise> { performances[it.id]?.endedAt }.then(byName)
        })
        .groupBy { it.primary }
        .let { groups -> Muscle.entries.mapNotNull { m -> groups[m]?.let { m to it } }.toMap() }
}

/** Whether the search, the chip and the equipment keep [e]. */
private fun LibraryFilter.keeps(e: Exercise) = when (chip) {
    is Chip.Pattern -> e.category == Category.Strength && e.pattern == chip.name
    is Chip.Of -> e.category == chip.category
    null -> true
} && e.matches(query) && (equipment.isEmpty() || e.equipment in equipment)

/** The best set of the last time, without RIR: "82.5 × 8". */
internal fun Performance.text(type: ExerciseType, swedish: Boolean): String? = bestSet(sets, type)?.let { setText(it.copy(rir = null), type, swedish) }

/**
 * What to do instead of [to], from [all]: its own alternative first, whatever its pattern, mark or category, then the exercises of its
 * category and pattern: those of its type first, as logged sets follow a swap to no other (#92), then those of its primary muscle, then
 * A–Ö. Without a pattern it has only its own.
 */
internal fun alternatives(all: List<Exercise>, to: Exercise): List<Exercise> = all
    .filter {
        it.id != to.id && (it.id == to.alternativeId || (to.pattern.isNotEmpty() && it.category == to.category && it.pattern == to.pattern))
    }
    .sortedWith(compareBy({ it.id != to.alternativeId }, { it.type != to.type }, { it.primary != to.primary }, { it.name.lowercase() }))

/** The [alternatives] of [to] that [f]'s search, chip and equipment keep, and its marks too, but for [to]'s own alternative. */
internal fun listed(alternatives: List<Exercise>, to: Exercise, f: LibraryFilter): List<Exercise> =
    alternatives.filter { f.keeps(it) && (it.id == to.alternativeId || it.mark in f.marks) }

/** What the exercise [id] can have as its alternative: the others [query] finds, those with its [pattern] first, A–Ö within each. */
internal fun alternativeChoices(id: Long?, pattern: String, exercises: List<Exercise>, query: String): List<Exercise> =
    exercises.filter { it.id != id && it.matches(query) }.sortedWith(compareBy({ it.pattern != pattern }, { it.name.lowercase() }))

private fun String.has(query: String) = contains(query.trim(), ignoreCase = true)

internal fun Exercise.matches(query: String): Boolean = name.has(query) || aliases.any { it.has(query) }

/** The first alias [query] matches when the name does not; null for a blank query. */
internal fun Exercise.aliasFor(query: String): String? = if (name.has(query)) null else aliases.firstOrNull { it.has(query) }
