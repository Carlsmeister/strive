package se.carlsmeister.strive.plan

import se.carlsmeister.strive.data.ExerciseType
import se.carlsmeister.strive.data.PlannedSet
import se.carlsmeister.strive.data.countsReps
import se.carlsmeister.strive.library.kilos
import se.carlsmeister.strive.workout.Field
import se.carlsmeister.strive.workout.clock
import se.carlsmeister.strive.workout.minutes
import se.carlsmeister.strive.workout.restKey
import se.carlsmeister.strive.workout.restSeconds
import se.carlsmeister.strive.workout.restStep

/** The values the template editor types into a set. */
internal enum class Aim { Reps, Rir, Metres, Seconds, Rest, Weight }

/** The grid's cells after Previous, in order. */
internal fun aims(type: ExerciseType): List<Aim> = when {
    type.countsReps -> listOf(Aim.Reps, Aim.Rir)
    type == ExerciseType.Distance -> listOf(Aim.Metres, Aim.Seconds)
    else -> listOf(Aim.Seconds)
}

/** What each end of a range can be; null for a value that is not a range. */
internal val Aim.limits: IntRange?
    get() = when (this) {
        Aim.Reps -> 1..999
        Aim.Rir -> 0..10
        else -> null
    }

internal fun IntRange.text() = if (first == last) "$first" else "$first–$last"

/** The range a field reads, its ends in either order; one number, also with a – after it, is both ends. */
private val Field.range: IntRange?
    get() = text.split('–').mapNotNull { it.toIntOrNull() }.let { if (it.isEmpty()) null else it.min()..it.max() }

/** The set's [aims] as the toast says them: "8–10 @ 2", "40 m · 1:30"; null with none set. */
internal fun PlannedSet.aimsText(type: ExerciseType, swedish: Boolean): String? = aims(type).mapNotNull { aim ->
    when (aim) {
        Aim.Reps -> reps?.text()
        Aim.Rir -> rir?.let { "@ ${it.text()}" }
        Aim.Metres -> metres?.let { "${kilos(it, swedish)} m" }
        Aim.Seconds -> seconds?.let { clock(it.toLong()) }
        Aim.Rest, Aim.Weight -> null
    }
}.joinToString(if (type.countsReps) " " else " · ").ifEmpty { null }

/** The field as it opens on the set; one with no value is empty, and a rest not set shows the default. */
internal fun PlannedSet.field(aim: Aim, defaultRest: Int, swedish: Boolean): Field = Field(when (aim) {
    Aim.Reps -> reps?.text()
    Aim.Rir -> rir?.text()
    Aim.Metres -> metres?.let { kilos(it, swedish) }
    Aim.Seconds -> seconds?.let(::minutes)
    Aim.Rest -> minutes(rest ?: defaultRest)
    Aim.Weight -> weight?.let { kilos(it, swedish) }
} ?: "")

/** The set with what the field says. A 0 is none, except in a range and for the rest: a rest of 0 is one. */
internal fun PlannedSet.with(aim: Aim, f: Field): PlannedSet = when (aim) {
    Aim.Reps -> copy(reps = f.range)
    Aim.Rir -> copy(rir = f.range)
    Aim.Metres -> copy(metres = f.value.takeUnless { it == 0.0 })
    Aim.Seconds -> copy(seconds = restSeconds(f.text).takeUnless { it == 0 })
    Aim.Rest -> copy(rest = restSeconds(f.text))
    Aim.Weight -> copy(weight = f.value.takeUnless { it == 0.0 })
}

/**
 * The sets once the field [f] is typed into the one at [set]. A weight goes to every working and failure set, also when it is emptied: on the
 * way to another number a warm-up keeps its own. [unsetRest] is the default a rest that was not set opened on: back on it, the rest is not set
 * again, so a new default in Settings still reaches it.
 */
internal fun List<PlannedSet>.typed(set: Int, aim: Aim, f: Field, unsetRest: Int? = null): List<PlannedSet> = mapIndexed { i, s ->
    val takesIt = if (aim == Aim.Weight) s.kind.numbered else i == set
    val typed = if (takesIt) s.with(aim, f) else s
    if (takesIt && aim == Aim.Rest && typed.rest == unsetRest) typed.copy(rest = null) else typed
}

/** The field after the key [k]. */
internal fun Aim.key(f: Field, k: Char, separator: Char): Field = when (this) {
    Aim.Reps, Aim.Rir -> rangeKey(f, k)
    Aim.Metres, Aim.Weight -> f.key(k, decimals = true, separator)
    Aim.Seconds -> restKey(f, k, digits = 5)
    Aim.Rest -> restKey(f, k)
}

/**
 * A key on a range field. – widens the one number a field shows, a fresh one too, where a digit starts over. A refused key leaves the field
 * as it was, fresh too, so it never clears what a filled field shows.
 */
private fun Aim.rangeKey(f: Field, k: Char): Field {
    val base = if (f.fresh) "" else f.text
    val end = base.substringAfter('–')
    val next = when (k) {
        '⌫' -> base.dropLast(1)
        '–' -> if (f.text.isEmpty() || '–' in f.text) null else "${f.text}–"
        else -> (if (end == "0") "$k" else "$end$k").takeIf { it.toIntOrNull() in limits!! }?.let { base.dropLast(end.length) + it }
    }
    return if (next == null) f else Field(next, fresh = false)
}

/** − and + on the field: [by] steps. */
internal fun Aim.step(f: Field, by: Int, separator: Char): Field = when (this) {
    Aim.Reps, Aim.Rir -> rangeStep(f, by)
    Aim.Metres -> f.step(by * 50.0, separator)
    // shortcut: 2.5 for every exercise, its own step when a template's row carries it
    Aim.Weight -> f.step(by * 2.5, separator)
    Aim.Seconds -> restStep(f, by * 5)
    Aim.Rest -> restStep(f, by * 15)
}

/** Both ends move together, or not at all when one would leave the [limits]; from empty, + gives the lowest. */
private fun Aim.rangeStep(f: Field, by: Int): Field {
    val limits = limits!!
    val range = f.range
    val next = if (range != null) range.first + by..range.last + by else if (by > 0) limits.first..limits.first else return f
    return if (next.first in limits && next.last in limits) Field(next.text(), fresh = false) else f
}

/** Where Next goes from [aim] of the set at [set]: its next aim, then the next set's first; null on the last, and for a rest or a weight. */
internal fun nextAim(type: ExerciseType, sets: Int, set: Int, aim: Aim): Pair<Int, Aim>? {
    val aims = aims(type)
    return when {
        aim !in aims -> null
        aim != aims.last() -> set to aims[aims.indexOf(aim) + 1]
        set + 1 < sets -> set + 1 to aims.first()
        else -> null
    }
}

/** The key beside 0: – makes a range, [decimal] a fraction, and a time has none. */
internal fun Aim.separator(decimal: Char): Char? = when (this) {
    Aim.Reps, Aim.Rir -> '–'
    Aim.Metres, Aim.Weight -> decimal
    Aim.Seconds, Aim.Rest -> null
}
