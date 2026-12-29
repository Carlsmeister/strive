package se.carlsmeister.strive.data

import se.carlsmeister.strive.db.SessionQueries
import se.carlsmeister.strive.db.SetsOf
import se.carlsmeister.strive.db.StriveDatabase
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

internal data class WorkoutSet(
    val id: Long,
    val weight: Double? = null,
    val reps: Int? = null,
    val seconds: Int? = null,
    val metres: Double? = null,
    val rir: Int? = null,
    val done: Boolean = false,
    val kind: SetKind = SetKind.Normal,
    /** Seconds of rest after the set; null for the default in Settings (Q10). */
    val rest: Int? = null,
    /** The reps and the RIR its template aims at, kept with the set so that a change to the template leaves it (ADR 0016); null for none. */
    val repGoal: IntRange? = null,
    val rirGoal: IntRange? = null,
)

/**
 * A set's type (Q21): a working set, or a warm-up, drop or failure set. Warm-ups and drop sets show W or D in the badge; a failure set is
 * a working set (Q31), so it is [numbered] among them and shows its number in its own colour (Carl, 2026-11-03).
 */
internal enum class SetKind(val key: String, val letter: String?, val numbered: Boolean) {
    Normal("normal", null, true), Warmup("warmup", "W", false), Drop("drop", "D", false), Failure("failure", null, true);

    /** Whether the two are counted in one series: working and failure sets are, warm-ups and drop sets each among their own. */
    fun countsWith(other: SetKind) = if (numbered) other.numbered else other == this

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Normal
    }
}

/** What the log holds of an exercise: the finished [workouts] that log a working set of it, when the last of them ended, and that one's logged working sets. */
internal data class Performance(val workouts: Int, val endedAt: Long, val sets: List<WorkoutSet>)

/** A rest after set [setId], or a free rest when null. [over] from the moment it ran out until it leaves the screen. */
internal data class Rest(val startedAt: Long, val seconds: Int, val setId: Long? = null, val over: Boolean = false) {
    val endsAt get() = startedAt + seconds * 1_000L

    // Only its owner ends a rest, so a clock read a moment early or late never shows 0:00 before that.
    fun left(now: Long) = if (over) 0 else (seconds - ((now - startedAt) / 1_000).toInt()).coerceAtMost(seconds).coerceAtLeast(1)
}

internal data class SessionExercise(
    val id: Long,
    val exerciseId: Long,
    val name: String,
    val type: ExerciseType,
    val step: Double?,
    val note: String,
    val sets: List<WorkoutSet>,
    /** The exercise's sticky note, shown every time it is done (Q15). */
    val pinned: String = "",
    val bar: Double? = null,
    /** Skipped in this workout: it stays recorded, but its sets are not counted (Q8). */
    val skipped: Boolean = false,
    /** The superset it is done in with the exercises next to it that share it (#17 choice 6); null for none. */
    val superset: Long? = null,
    /** Done one side at a time: a time reads "per side" (WO-02-s15). */
    val perSide: Boolean = false,
    /** The exercise's weight unit; null for the app default. */
    val unit: WeightUnit? = null,
    /** The template's cue for the exercise, "Plan" over its sets; empty for none. */
    val cue: String = "",
)

/** A workout with its exercises and sets, open while [endedAt] is null. Times are epoch milliseconds. */
internal data class Workout(
    val id: Long,
    val name: String,
    val startedAt: Long,
    val endedAt: Long?,
    val note: String,
    val rpe: Int?,
    val exercises: List<SessionExercise>,
    /** The template it was started from, which may be gone since; null for none. */
    val templateId: Long? = null,
) {
    val sets get() = exercises.filterNot { it.skipped }.sumOf { it.sets.size }
    val logged get() = exercises.filterNot { it.skipped }.sumOf { e -> e.sets.count { it.done } }

    /** O-25: the progress count leaves out warm-ups; drop and failure sets count. [sets] and [logged] still count warm-ups. */
    val countedSets get() = exercises.filterNot { it.skipped }.sumOf { e -> e.sets.count { it.kind != SetKind.Warmup } }
    val countedLogged get() = exercises.filterNot { it.skipped }.sumOf { e -> e.sets.count { it.done && it.kind != SetKind.Warmup } }
}

/** A set can be logged once the values its exercise's type requires are there. */
internal fun WorkoutSet.loggable(type: ExerciseType) = when (type) {
    ExerciseType.WeightReps -> weight != null && reps != null
    ExerciseType.BodyweightReps, ExerciseType.Reps -> reps != null
    ExerciseType.Time -> seconds != null
    ExerciseType.Distance -> metres != null
}

/**
 * The order after a set is made a warm-up (#17 choice 4): unlogged, it moves up to be the next set to do, just before the first
 * set not logged; logged, it stays where it is.
 */
internal fun warmupOrder(sets: List<WorkoutSet>, id: Long): List<Long> {
    val set = sets.first { it.id == id }
    if (set.done) return sets.map { it.id }
    val rest = sets.filter { it.id != id }
    val at = rest.indexOfFirst { !it.done }.takeIf { it >= 0 } ?: rest.size
    return (rest.take(at) + set + rest.drop(at)).map { it.id }
}

/**
 * Q22's next rung for set [id] made a warm-up (ruling 5): on the ladder to the exercise's first other working set, the first rung above
 * its other warm-ups. Null on an exercise that is not weight × reps, without a working weight or without a rung left, so the set keeps
 * the values it has.
 */
private fun nextWarmup(sets: List<SetsOf>, id: Long, plates: List<Double>): Rung? {
    val exercise = sets.first()
    if (exercise.type != ExerciseType.WeightReps.key) return null
    val others = sets.filter { it.id != id }
    val firstWorking = others.firstOrNull { it.kind != SetKind.Warmup.key }?.weight ?: return null
    return nextRung(
        ladder(firstWorking, exercise.bar, exercise.step ?: 2.5, plates),
        others.filter { it.kind == SetKind.Warmup.key }.mapNotNull { it.weight },
    )
}

/** An exercise's place in a workout: its id and its superset, null for none. */
internal data class Slot(val id: Long, val group: Long?)

/** Clears the superset of an exercise with no neighbour in it, so no superset of one is left (#17 choice 6). */
internal fun tidy(slots: List<Slot>): List<Slot> = slots.mapIndexed { i, s ->
    if (s.group != null && slots.getOrNull(i - 1)?.group != s.group && slots.getOrNull(i + 1)?.group != s.group) s.copy(group = null) else s
}

/** [partner] joins [id]'s superset, or starts a new one with it, and moves to just after the superset's last exercise. */
internal fun join(slots: List<Slot>, id: Long, partner: Long): List<Slot> {
    val out = slots.filter { it.id != partner }.toMutableList()
    val i = out.indexOfFirst { it.id == id }
    val group = out[i].group ?: ((slots.mapNotNull { it.group }.maxOrNull() ?: 0) + 1)
    var end = i
    if (out[i].group != null) while (out.getOrNull(end + 1)?.group == group) end++
    out[i] = out[i].copy(group = group)
    out.add(end + 1, Slot(partner, group))
    return tidy(out)
}

/** [id] leaves its superset and moves to just after it; a superset left with one exercise is dissolved. */
internal fun leave(slots: List<Slot>, id: Long): List<Slot> {
    val i = slots.indexOfFirst { it.id == id }
    val group = slots[i].group ?: return slots
    var end = i
    while (slots.getOrNull(end + 1)?.group == group) end++
    val out = slots.toMutableList()
    out.add(end, out.removeAt(i).copy(group = null))
    return tidy(out)
}

/**
 * Avsluta with sets not logged (Q20): log the ones that can be as they stand, or save without them. A warm-up not logged is dropped
 * either way (#92).
 */
internal enum class Finish { LogAsTheyStand, WithoutThem }

internal interface Sessions {
    /** The workout in progress, if there is one; two cannot run at once (Q46). */
    fun open(): Flow<Workout?>

    fun workout(id: Long): Flow<Workout?>

    /** Finished workouts, newest first. */
    fun history(): Flow<List<Workout>>

    /**
     * Last time's sets of each exercise in the workout, by exercise id: from the finished workout that ended last among those that have sets of
     * it, and for a finished workout only those started before it. An exercise never done before is missing.
     */
    fun previous(sessionId: Long): Flow<Map<Long, List<WorkoutSet>>>

    /** Last time's sets of [exerciseIds] as [previous] has them for an open workout, without one. */
    fun lastSets(exerciseIds: List<Long>): Flow<Map<Long, List<WorkoutSet>>>

    /** Every exercise's [Performance] by its id; one without a logged working set in a finished workout is missing. An edit's copy does not count. */
    fun performances(): Flow<Map<Long, Performance>>

    /** The exercises done most recently, archived ones left out, newest first, at most [count]: id and name. */
    fun recent(count: Long): Flow<List<Pair<Long, String>>>

    suspend fun start(name: String, now: Long): Long

    /**
     * Each exercise joins the end of the workout; as one superset if [superset] (#17 queue item 7). With [lastTime] it comes with the
     * sets of the latest finished workout where it has sets, a skipped time passed over as the hints pass it over, unlogged and without
     * RIR, or one empty set if it was never done; otherwise with one empty set. In an edit only workouts started before it count, and
     * never the one being edited.
     */
    suspend fun add(sessionId: Long, exerciseIds: List<Long>, superset: Boolean = false, lastTime: Boolean = false)

    /**
     * The exercise's note in the latest finished workout that does it, other than [sessionId] or, in an edit, the workout being edited;
     * for a finished workout or an edit only those started before it. Null when there is none or it is blank, even when an older one has
     * a note (#42 P2).
     */
    fun previousNote(exerciseId: Long, sessionId: Long): Flow<String?>

    /** [partnerId] joins the exercise's superset, or starts one with it, right after it (choice 4's Skapa superset). */
    suspend fun superset(sessionExerciseId: Long, partnerId: Long)

    /** Takes the exercise out of its superset; one left alone is no superset. */
    suspend fun leaveSuperset(sessionExerciseId: Long)

    /**
     * A copy of the exercise's last set and its rest, a working set, not logged and without its RIR (Q8). The goals come along from a
     * working or failure set only: a warm-up's or a drop set's are not a working set's.
     */
    suspend fun addSet(sessionExerciseId: Long)

    suspend fun saveSet(set: WorkoutSet)

    suspend fun deleteSet(id: Long)

    /**
     * Changes a set's type; an unlogged set made a warm-up moves up to be the next set to do (#17 choice 4) and takes Q22's next rung
     * (O-03) when there is one; otherwise, on an exercise that is not weight × reps, with no working weight or with no rung left, it keeps
     * its values. A logged set, or one already a warm-up, keeps its values. A set that becomes a warm-up, logged or not, loses its goals:
     * they were a working set's.
     */
    suspend fun setKind(id: Long, kind: SetKind)

    suspend fun setRestAll(sessionExerciseId: Long, seconds: Int)

    /** Stores the seconds actually rested after the set (#43), null for none recorded; [saveSet] leaves them as they are. */
    suspend fun setActualRest(setId: Long, seconds: Int?)

    /** Puts the workout's exercises in this order; a superset moved apart is dissolved. */
    suspend fun reorder(sessionExerciseIds: List<Long>)

    /**
     * Swaps the exercise for another, keeping its sets (Q8). False, with nothing changed, when a set is logged and the other exercise is
     * of another type, its weights read in another unit, or both are time exercises and only one is per side (#92). Before the first log
     * such a swap keeps only what still holds: never the weight, and of the rest what the new type records, so the goals go when it counts
     * no reps. Every swap drops the cue, which is about the exercise that left.
     */
    suspend fun swap(sessionExerciseId: Long, exerciseId: Long): Boolean

    suspend fun skip(sessionExerciseId: Long, skipped: Boolean)

    suspend fun setStart(id: Long, startedAt: Long)

    suspend fun setEnd(id: Long, endedAt: Long)

    suspend fun removeExercise(sessionExerciseId: Long)

    suspend fun setExerciseNote(sessionExerciseId: Long, note: String)

    suspend fun rename(id: Long, name: String)

    suspend fun setNote(id: Long, note: String)

    suspend fun setRpe(id: Long, rpe: Int?)

    /**
     * Ends the workout. Sets not logged are dropped unless [how] logs them, a warm-up either way (#92), and so are exercises left without
     * a set, unless skipped (Q12).
     */
    suspend fun finish(id: Long, how: Finish, now: Long)

    /** Deletes the workout and everything in it, and its edit's copy; given a copy's id, only the copy. */
    suspend fun discard(id: Long)

    /**
     * Starts an edit of a finished workout: a copy of it with the id −[id], which the writes here take as they take a workout (ADR 0012).
     * An edit left behind is replaced.
     */
    suspend fun edit(id: Long): Long

    /** Ends the edit of [id]: its copy, sets not logged handled as [finish] does, becomes the workout. Nothing when there is no copy. */
    suspend fun saveEdit(id: Long, how: Finish)

    /** Deletes every edit's copy, such as one a killed app left. */
    suspend fun dropEdits()

    /**
     * An open workout like [id], which may be an edit's copy: its name, template, exercises with their cues, supersets and sets with their
     * goals, unlogged, without RIR or notes, a skipped exercise as a normal one. It has no [Templates.firstRows]. Null, with nothing started,
     * while one is open.
     */
    suspend fun again(id: Long, now: Long): Long?
}

internal class SqlSessions(
    private val database: StriveDatabase,
    private val io: CoroutineContext = Dispatchers.IO,
    private val settings: Settings = SqlSettings(database, io),
) : Sessions {
    private val queries = database.sessionQueries

    /** A write off the main thread; Unit, whatever the query returns. */
    private suspend fun write(block: () -> Unit) = withContext(io) { block() }

    override fun open() = queries.openRows(::Row).asFlow().mapToList(io).map { workouts(it).firstOrNull() }

    override fun workout(id: Long) = queries.rowsOf(id, ::Row).asFlow().mapToList(io).map { workouts(it).firstOrNull() }

    override fun history() = queries.finishedRows(::Row).asFlow().mapToList(io).map(::workouts)

    override fun previous(sessionId: Long) =
        queries.lastTime(sessionId).asFlow().mapToList(io).map { rows -> rows.groupBy({ it.first }, { it.second }) }

    override fun lastSets(exerciseIds: List<Long>) =
        queries.lastSetsOf(exerciseIds, ::lastTimeSet).asFlow().mapToList(io).map { rows -> rows.groupBy({ it.first }, { it.second }) }

    override fun performances() = queries.performances { exerciseId, workouts, endedAt, id, weight, reps, seconds, metres, rir, done, kind, rest ->
        val set = WorkoutSet(id, weight, reps?.toInt(), seconds?.toInt(), metres, rir?.toInt(), done, SetKind.of(kind), rest?.toInt())
        exerciseId to Performance(workouts.toInt(), endedAt!!, listOf(set))
    }.asFlow().mapToList(io).map { rows ->
        rows.groupBy({ it.first }, { it.second }).mapValues { (_, each) -> each.first().copy(sets = each.flatMap { it.sets }) }
    }

    override fun recent(count: Long) = queries.recentExercises(count, ::Pair).asFlow().mapToList(io)

    private fun stored(id: Long) = workouts(queries.rowsOf(id, ::Row).executeAsList()).firstOrNull()

    override suspend fun start(name: String, now: Long) = withContext(io) {
        queries.transactionWithResult {
            queries.insertSession(name, now, null)
            queries.lastId().executeAsOne()
        }
    }

    override suspend fun add(sessionId: Long, exerciseIds: List<Long>, superset: Boolean, lastTime: Boolean) = write {
        queries.transaction {
            val added = exerciseIds.map { exerciseId ->
                queries.insertExercise(sessionId, exerciseId)
                queries.lastId().executeAsOne().also {
                    if (lastTime) queries.copyLastTime(session_exercise_id = it, session_id = sessionId, exercise_id = exerciseId)
                    giveASet(it)
                }
            }
            if (superset && added.size > 1) {
                val slots = slots(sessionId)
                val group = (slots.mapNotNull { it.group }.maxOrNull() ?: 0) + 1
                place(slots.map { if (it.id in added) it.copy(group = group) else it })
            }
        }
    }

    /** One empty set when the exercise has none. */
    private fun giveASet(sessionExerciseId: Long) {
        if (queries.lastSet(sessionExerciseId).executeAsOneOrNull() == null) {
            queries.insertSet(sessionExerciseId, null, null, null, null, null, null, null, null, null)
        }
    }

    override fun previousNote(exerciseId: Long, sessionId: Long) =
        queries.previousNote(exercise_id = exerciseId, session_id = sessionId).asFlow().mapToOneOrNull(io)

    override suspend fun superset(sessionExerciseId: Long, partnerId: Long) = write {
        queries.transaction { place(join(slots(sessionOf(sessionExerciseId)), sessionExerciseId, partnerId)) }
    }

    override suspend fun leaveSuperset(sessionExerciseId: Long) = write {
        queries.transaction { place(leave(slots(sessionOf(sessionExerciseId)), sessionExerciseId)) }
    }

    private fun sessionOf(sessionExerciseId: Long) = queries.sessionOf(sessionExerciseId).executeAsOne()

    private fun slots(sessionId: Long) = queries.slotsOf(sessionId).executeAsList().map { Slot(it.id, it.superset) }

    /** Writes the exercises' order and supersets as [slots] has them. */
    private fun place(slots: List<Slot>) = slots.forEachIndexed { i, s -> queries.place(i.toLong(), s.group, s.id) }

    override suspend fun addSet(sessionExerciseId: Long) = write {
        queries.transaction {
            val last = queries.lastSet(sessionExerciseId).executeAsOneOrNull()
            val aims = last?.takeIf { SetKind.of(it.kind).numbered }
            queries.insertSet(
                sessionExerciseId, last?.weight, last?.reps, last?.seconds, last?.metres, last?.rest_seconds,
                aims?.reps_min, aims?.reps_max, aims?.rir_min, aims?.rir_max,
            )
        }
    }

    override suspend fun saveSet(set: WorkoutSet) = write {
        queries.updateSet(set.weight, set.reps?.toLong(), set.seconds?.toLong(), set.metres, set.rir?.toLong(), set.done, set.rest?.toLong(), set.id)
    }

    override suspend fun deleteSet(id: Long) = write { queries.deleteSet(id) }

    override suspend fun setKind(id: Long, kind: SetKind) = withContext(io) {
        // A set deleted while its kind changed is left gone.
        val set = queries.setsOf(id).executeAsList().firstOrNull { it.id == id } ?: return@withContext
        // Ruling 11: only an unlogged set whose kind changes to Warmup climbs the ladder. The plates are read before the write.
        val climbs = kind == SetKind.Warmup && !set.done && set.kind != SetKind.Warmup.key
        val plates = if (climbs) settings.plates(WeightUnit.of(set.unit) ?: settings.defaultUnit().first()).first() else null
        queries.transaction {
            queries.setKind(kind.key, id)
            if (kind == SetKind.Warmup) {
                if (set.kind != SetKind.Warmup.key) queries.clearGoalsOf(id)
                val sets = queries.setsOf(id).executeAsList()
                // Rechecked here: a set deleted since the read above is left gone, and one logged since keeps its weight and reps.
                val now = sets.firstOrNull { it.id == id } ?: return@transaction
                if (!now.done) plates?.let { nextWarmup(sets, id, it) }?.let { queries.setLoad(it.weight, it.reps.toLong(), id) }
                warmupOrder(sets.map { WorkoutSet(it.id, done = it.done) }, id).forEachIndexed { i, s -> queries.setPosition(i.toLong(), s) }
            }
        }
    }

    override suspend fun setRestAll(sessionExerciseId: Long, seconds: Int) = write { queries.setRestOf(seconds.toLong(), sessionExerciseId) }

    override suspend fun setActualRest(setId: Long, seconds: Int?) = write { queries.setActualRest(seconds?.toLong(), setId) }

    override suspend fun reorder(sessionExerciseIds: List<Long>) = write {
        queries.transaction {
            sessionExerciseIds.forEachIndexed { i, id -> queries.setExercisePosition(i.toLong(), id) }
            sessionExerciseIds.firstOrNull()?.let { place(tidy(slots(sessionOf(it)))) }
        }
    }

    override suspend fun swap(sessionExerciseId: Long, exerciseId: Long) = withContext(io) {
        val default = settings.defaultUnit().first()
        queries.transactionWithResult {
            val workout = workouts(queries.rowsOf(sessionOf(sessionExerciseId), ::Row).executeAsList()).single()
            val from = workout.exercises.first { it.id == sessionExerciseId }
            val to = database.exerciseQueries.byId(exerciseId).executeAsOne()
            val type = ExerciseType.of(to.type)
            // Per side changes how a logged set reads for a time exercise only, so no other type is held back by it.
            val perSideDiffers = type == ExerciseType.Time && from.perSide != to.per_side
            if (from.type != type || from.unitIn(default) != (WeightUnit.of(to.unit) ?: default) || perSideDiffers) {
                if (from.sets.any { it.done }) return@transactionWithResult false
                for (set in from.sets) {
                    queries.updateSet(
                        null, set.reps?.toLong().takeIf { type.countsReps }, set.seconds?.toLong().takeIf { !type.countsReps },
                        set.metres.takeIf { type == ExerciseType.Distance }, set.rir?.toLong().takeIf { type.countsReps }, set.done, set.rest?.toLong(), set.id,
                    )
                }
                if (!type.countsReps) queries.clearGoals(sessionExerciseId)
            }
            queries.swapExercise(exerciseId, sessionExerciseId)
            queries.setCue("", sessionExerciseId)
            true
        }
    }

    override suspend fun skip(sessionExerciseId: Long, skipped: Boolean) = write { queries.setSkipped(skipped, sessionExerciseId) }

    override suspend fun setStart(id: Long, startedAt: Long) = write { queries.setStartedAt(startedAt, id) }

    override suspend fun setEnd(id: Long, endedAt: Long) = write { queries.finish(endedAt, id) }

    override suspend fun removeExercise(sessionExerciseId: Long) = write {
        queries.transaction {
            val sessionId = sessionOf(sessionExerciseId)
            queries.deleteSetsOf(sessionExerciseId)
            queries.deleteExercise(sessionExerciseId)
            place(tidy(slots(sessionId)))
        }
    }

    override suspend fun setExerciseNote(sessionExerciseId: Long, note: String) = write { queries.setExerciseNote(note, sessionExerciseId) }

    override suspend fun rename(id: Long, name: String) = write { queries.rename(name, id) }

    override suspend fun setNote(id: Long, note: String) = write { queries.setNote(note, id) }

    override suspend fun setRpe(id: Long, rpe: Int?) = write { queries.setRpe(rpe?.toLong(), id) }

    override suspend fun finish(id: Long, how: Finish, now: Long) = write {
        queries.transaction {
            settle(stored(id)!!, how)
            queries.finish(now, id)
        }
    }

    /** Leaves only logged sets in [workout], as [how] says, and no exercise without a set unless it is skipped. */
    private fun settle(workout: Workout, how: Finish) {
        for (exercise in workout.exercises) {
            for (set in exercise.sets.filterNot { it.done }) {
                if (how == Finish.LogAsTheyStand && !exercise.skipped && set.kind != SetKind.Warmup && set.loggable(exercise.type)) {
                    queries.updateSet(set.weight, set.reps?.toLong(), set.seconds?.toLong(), set.metres, set.rir?.toLong(), true, set.rest?.toLong(), set.id)
                } else {
                    queries.deleteSet(set.id)
                }
            }
        }
        queries.deleteEmptyExercises(workout.id)
        place(tidy(slots(workout.id)))
    }

    override suspend fun discard(id: Long) = write {
        queries.transaction {
            delete(id)
            if (id > 0) delete(-id)
        }
    }

    private fun delete(id: Long) {
        queries.deleteSetsOfSession(id)
        queries.deleteExercisesOfSession(id)
        queries.deleteSession(id)
    }

    override suspend fun edit(id: Long) = withContext(io) {
        queries.transaction {
            if (stored(id)?.endedAt == null) return@transaction
            delete(-id)
            queries.copySession(id)
            for (slot in slots(id)) {
                queries.copyExercise(session_id = -id, id = slot.id)
                queries.copySets(target = queries.lastId().executeAsOne(), source = slot.id)
            }
        }
        -id
    }

    override suspend fun saveEdit(id: Long, how: Finish) = write {
        queries.transaction {
            val copy = stored(-id) ?: return@transaction
            settle(copy, how)
            queries.deleteSetsOfSession(id)
            queries.deleteExercisesOfSession(id)
            queries.moveExercises(target = id, source = copy.id)
            queries.rename(copy.name, id)
            queries.setStartedAt(copy.startedAt, id)
            queries.finish(copy.endedAt, id)
            queries.setNote(copy.note, id)
            queries.setRpe(copy.rpe?.toLong(), id)
            queries.deleteSession(copy.id)
        }
    }

    override suspend fun dropEdits() = write {
        queries.transaction { queries.editIds().executeAsList().forEach(::delete) }
    }

    override suspend fun again(id: Long, now: Long) = withContext(io) {
        queries.transactionWithResult {
            val from = stored(id)
            if (from == null || queries.openRows().executeAsList().isNotEmpty()) return@transactionWithResult null
            queries.insertSession(from.name, now, from.templateId)
            val again = queries.lastId().executeAsOne()
            // SQLite can give it the id of a workout that opened from the template and was discarded.
            database.settingQueries.put(OPENED_KEY, "")
            place(from.exercises.map { e ->
                queries.insertExercise(again, e.exerciseId)
                val added = queries.lastId().executeAsOne()
                queries.setCue(e.cue, added)
                queries.copyTargets(target = added, source = e.id)
                giveASet(added)
                Slot(added, e.superset)
            })
            again
        }
    }
}

/** One flat row of the workout queries: a set with its exercise and workout, or a workout or exercise without one. */
@Suppress("LongParameterList")
private class Row(
    val id: Long, val name: String, val startedAt: Long, val endedAt: Long?, val note: String, val rpe: Long?,
    val seId: Long?, val exerciseId: Long?, val seNote: String?, val skipped: Boolean?, val superset: Long?, val exerciseName: String?, val type: String?,
    val step: Double?, val bar: Double?, val pinned: String?,
    val setId: Long?, val weight: Double?, val reps: Long?, val seconds: Long?, val metres: Double?, val rir: Long?, val done: Boolean?,
    val kind: String?, val rest: Long?, val perSide: Boolean?, val unit: String?,
    val templateId: Long?, val cue: String?, val repsMin: Long?, val repsMax: Long?, val rirMin: Long?, val rirMax: Long?,
)

/** Last time's sets, each with its exercise's id, as [Sessions.previous] has them. */
internal fun SessionQueries.lastTime(sessionId: Long) = previousSets(sessionId, ::lastTimeSet)

@Suppress("LongParameterList")
private fun lastTimeSet(
    exerciseId: Long, id: Long, weight: Double?, reps: Long?, seconds: Long?, metres: Double?, rir: Long?, done: Boolean, kind: String, rest: Long?,
) = exerciseId to WorkoutSet(id, weight, reps?.toInt(), seconds?.toInt(), metres, rir?.toInt(), done, SetKind.of(kind), rest?.toInt())

internal fun range(min: Long?, max: Long?) = if (min == null || max == null) null else min.toInt()..max.toInt()

/** Groups the rows, already in workout, exercise and set order, back into workouts. */
private fun workouts(rows: List<Row>): List<Workout> = rows.groupBy { it.id }.values.map { workout ->
    val w = workout.first()
    val exercises = workout.filter { it.seId != null }.groupBy { it.seId!! }.values.map { exercise ->
        val e = exercise.first()
        SessionExercise(
            e.seId!!, e.exerciseId!!, e.exerciseName!!, ExerciseType.of(e.type!!), e.step, e.seNote!!,
            exercise.filter { it.setId != null }.map {
                WorkoutSet(it.setId!!, it.weight, it.reps?.toInt(), it.seconds?.toInt(), it.metres, it.rir?.toInt(), it.done!!, SetKind.of(it.kind!!),
                    it.rest?.toInt(), range(it.repsMin, it.repsMax), range(it.rirMin, it.rirMax))
            },
            pinned = e.pinned.orEmpty(), bar = e.bar, skipped = e.skipped!!, superset = e.superset, perSide = e.perSide == true,
            unit = WeightUnit.of(e.unit), cue = e.cue!!,
        )
    }
    Workout(w.id, w.name, w.startedAt, w.endedAt, w.note, w.rpe?.toInt(), exercises, w.templateId)
}
