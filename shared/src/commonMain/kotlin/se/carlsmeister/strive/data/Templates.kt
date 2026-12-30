package se.carlsmeister.strive.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import se.carlsmeister.strive.db.Rows
import se.carlsmeister.strive.db.StriveDatabase
import se.carlsmeister.strive.workout.previousOf
import kotlin.coroutines.CoroutineContext

/** A target set. A null [weight] opens with last time's; a null [rest] is the default in Settings. */
internal data class PlannedSet(
    val kind: SetKind = SetKind.Normal, val reps: IntRange? = null, val rir: IntRange? = null, val weight: Double? = null,
    val metres: Double? = null, val seconds: Int? = null, val rest: Int? = null,
)

internal data class PlannedExercise(
    val exerciseId: Long, val sets: List<PlannedSet>, val cue: String = "", val superset: Long? = null, val progression: Boolean = true,
)

/** A [plan] with what its exercise is called and records. */
internal data class TemplateExercise(val plan: PlannedExercise, val name: String, val type: ExerciseType, val muscle: Muscle, val unit: WeightUnit?)

/** [lastDone] is when the latest finished workout started from it began, null for never. */
internal data class Template(
    val id: Long, val name: String, val note: String, val archived: Boolean, val exercises: List<TemplateExercise>, val lastDone: Long?,
)

/** The ids of the first exercise and the first set a workout opened with; the others follow in the template's order. */
internal data class FirstRows(val exercise: Long, val set: Long)

/**
 * The Settings key for the id of the workout [Templates.start] started last and its [FirstRows]. [Templates.edit] clears it when it changes
 * the exercises of the open workout's template: the rows' places in the template no longer hold.
 */
internal const val OPENED_KEY = "workout_opened"

internal interface Templates {
    /** Every template, archived ones too, newest first. */
    fun all(): Flow<List<Template>>

    fun byId(id: Long): Flow<Template?>

    suspend fun create(name: String, note: String, exercises: List<PlannedExercise>): Long

    /** Saves [workout], open, finished or an edit's copy, as a new template: see [planned]. Its own template's note comes along while that one exists. */
    suspend fun save(workout: Workout, name: String): Long

    /** An open workout from the template, its sets as [openingSets] has them. Null, with nothing started, while a workout is open or once the template is gone. */
    suspend fun start(id: Long, now: Long): Long?

    /**
     * What [start] opened [workout] with. Null for one it did not start last, such as one from [Sessions.again], and once an [edit] changed
     * the exercises of its template while it was open.
     */
    suspend fun firstRows(workout: Long): FirstRows?

    /** A new template called [name] with the note and exercises of this one, not archived even if this one is. Null once the template is gone. */
    suspend fun duplicate(id: Long, name: String): Long?

    /** Gives the template the exercises of [update]; its name, note and archiving stay. Nothing once the template is gone. */
    suspend fun update(update: TemplateUpdate)

    /** Gives the template this name, note and [exercises]; its id and archiving stay. Nothing once the template is gone. */
    suspend fun edit(id: Long, name: String, note: String, exercises: List<PlannedExercise>)

    /** Hides the template from Plan and Start, or brings it back. */
    suspend fun setArchived(id: Long, archived: Boolean)

    /** Deletes the template for good. The workouts started from it keep their link to it and their own copies of its goals (ADR 0016). */
    suspend fun delete(id: Long)
}

/** The supersets numbered in the order they appear: [join] can give a pair parted and joined again a new number. */
internal fun renumbered(plans: List<PlannedExercise>): List<PlannedExercise> {
    val order = plans.mapNotNull { it.superset }.distinct()
    return plans.map { plan -> plan.copy(superset = plan.superset?.let { order.indexOf(it).toLong() }) }
}

/** What a template keeps of the workout: every exercise not skipped that has a set. The time over a distance is a result, not a target. */
internal fun Workout.planned(): List<PlannedExercise> {
    val kept = exercises.filter { !it.skipped && it.sets.isNotEmpty() }
    return kept.zip(tidy(kept.map { Slot(it.id, it.superset) })) { e, slot -> e.planned(slot.group) }
}

/** What a template keeps of the exercise, in [superset] there. */
internal fun SessionExercise.planned(superset: Long?) = PlannedExercise(exerciseId, sets.map { it.planned(type) }, cue, superset)

internal fun WorkoutSet.planned(type: ExerciseType) = PlannedSet(
    kind, (repGoal ?: reps?.let { it..it }).takeIf { type.countsReps }, rirGoal, weight.takeIf { !type.countsReps },
    metres.takeIf { type == ExerciseType.Distance }, seconds.takeIf { type == ExerciseType.Time }, rest,
)

/**
 * The sets a workout opens with for [plan] on an exercise of [type], given [last] time's; their ids are 0. The reps are last time's, even
 * outside the range; without a last time of its own a set takes those of the set before it that [countsWith] it, moved into its range, else
 * the top of its range.
 */
internal fun openingSets(plan: List<PlannedSet>, type: ExerciseType, last: List<WorkoutSet>?): List<WorkoutSet> {
    val kinds = plan.map { WorkoutSet(0, kind = it.kind) }
    // An exercise in a template can be given another type, so a value or a goal the type does not record is left out here, as a swap does.
    return plan.foldIndexed(emptyList()) { i, opened, set ->
        val own = previousOf(kinds, i, last)
        val was = own ?: opened.lastOrNull { it.kind.countsWith(set.kind) }
        opened + WorkoutSet(
            id = 0,
            weight = (set.weight ?: was?.weight).takeIf { type.weighs },
            reps = (own?.reps ?: if (set.reps == null) was?.reps else was?.reps?.coerceIn(set.reps) ?: set.reps.last).takeIf { type.countsReps },
            seconds = (set.seconds ?: was?.seconds).takeIf { !type.countsReps },
            metres = (set.metres ?: was?.metres).takeIf { type == ExerciseType.Distance },
            kind = set.kind, rest = set.rest, repGoal = set.reps.takeIf { type.countsReps }, rirGoal = set.rir.takeIf { type.countsReps },
        )
    }
}

internal class SqlTemplates(private val database: StriveDatabase, private val io: CoroutineContext = Dispatchers.IO) : Templates {
    private val queries = database.templateQueries
    private val sessions = database.sessionQueries

    override fun all() = queries.rows().asFlow().mapToList(io).map(::templates)

    override fun byId(id: Long) = all().map { all -> all.firstOrNull { it.id == id } }

    private fun stored(id: Long) = templates(queries.rows().executeAsList()).firstOrNull { it.id == id }

    private fun lastId() = sessions.lastId().executeAsOne()

    override suspend fun create(name: String, note: String, exercises: List<PlannedExercise>) = withContext(io) {
        database.transactionWithResult { insert(name, note, exercises) }
    }

    override suspend fun save(workout: Workout, name: String) = withContext(io) {
        database.transactionWithResult { insert(name, workout.templateId?.let(::stored)?.note.orEmpty(), workout.planned()) }
    }

    private fun insert(name: String, note: String, exercises: List<PlannedExercise>): Long {
        queries.insertTemplate(name, note)
        return lastId().also { fill(it, exercises) }
    }

    /** Writes [exercises] and their sets into [template], which has none. */
    private fun fill(template: Long, exercises: List<PlannedExercise>) {
        exercises.forEachIndexed { i, e ->
            queries.insertExercise(template, e.exerciseId, i.toLong(), e.cue, e.superset, e.progression)
            val added = lastId()
            e.sets.forEachIndexed { n, s ->
                queries.insertSet(
                    added, n.toLong(), s.kind.key, s.reps?.first?.toLong(), s.reps?.last?.toLong(), s.rir?.first?.toLong(), s.rir?.last?.toLong(),
                    s.weight, s.metres, s.seconds?.toLong(), s.rest?.toLong(),
                )
            }
        }
    }

    private fun clear(template: Long) {
        queries.deleteSetsOf(template)
        queries.deleteExercisesOf(template)
    }

    override suspend fun duplicate(id: Long, name: String) = withContext(io) {
        database.transactionWithResult { stored(id)?.let { t -> insert(name, t.note, t.exercises.map { it.plan }) } }
    }

    override suspend fun update(update: TemplateUpdate) = withContext(io) {
        database.transaction {
            if (stored(update.templateId) == null) return@transaction
            clear(update.templateId)
            fill(update.templateId, update.exercises)
        }
    }

    override suspend fun edit(id: Long, name: String, note: String, exercises: List<PlannedExercise>) = withContext(io) {
        database.transaction {
            val before = stored(id) ?: return@transaction
            queries.setText(name, note, id)
            if (renumbered(before.exercises.map { it.plan }) == renumbered(exercises)) return@transaction
            clear(id)
            fill(id, exercises)
            if (sessions.openRows().executeAsList().any { it.template_id == id }) database.settingQueries.put(OPENED_KEY, "")
        }
    }

    override suspend fun setArchived(id: Long, archived: Boolean) = withContext(io) {
        database.transaction { queries.setArchived(archived, id) }
    }

    override suspend fun delete(id: Long) = withContext(io) {
        database.transaction {
            clear(id)
            queries.deleteTemplate(id)
        }
    }

    override suspend fun start(id: Long, now: Long) = withContext(io) {
        database.transactionWithResult {
            val template = stored(id)
            if (template == null || sessions.openRows().executeAsList().isNotEmpty()) return@transactionWithResult null
            sessions.insertSession(template.name, now, id)
            val workout = lastId()
            val added = template.exercises.mapIndexed { i, e ->
                sessions.insertExercise(workout, e.plan.exerciseId)
                lastId().also {
                    sessions.setCue(e.plan.cue, it)
                    sessions.place(i.toLong(), e.plan.superset, it)
                }
            }
            // Last time is looked up for the exercises in the workout, so they are all in it first.
            val last = sessions.lastTime(workout).executeAsList().groupBy({ it.first }, { it.second })
            template.exercises.zip(added) { e, target ->
                openingSets(e.plan.sets, e.type, last[e.plan.exerciseId]).forEachIndexed { i, s ->
                    sessions.insertPlannedSet(
                        target, i.toLong(), s.kind.key, s.weight, s.reps?.toLong(), s.seconds?.toLong(), s.metres, s.rest?.toLong(),
                        s.repGoal?.first?.toLong(), s.repGoal?.last?.toLong(), s.rirGoal?.first?.toLong(), s.rirGoal?.last?.toLong(),
                    )
                }
            }
            val firstSet = lastId() - template.exercises.sumOf { it.plan.sets.size } + 1
            database.settingQueries.put(OPENED_KEY, "$workout ${added.firstOrNull() ?: 0} $firstSet")
            workout
        }
    }

    override suspend fun firstRows(workout: Long) = withContext(io) {
        val ids = database.settingQueries.get(OPENED_KEY).executeAsOneOrNull().orEmpty().split(' ').mapNotNull { it.toLongOrNull() }
        if (ids.firstOrNull() == workout) FirstRows(ids[1], ids[2]) else null
    }
}

/** Groups the rows, already in template, exercise and set order, into templates. */
private fun templates(rows: List<Rows>): List<Template> = rows.groupBy { it.id }.values.map { template ->
    val t = template.first()
    val exercises = template.filter { it.te_id != null }.groupBy { it.te_id }.values.map { exercise ->
        val e = exercise.first()
        val sets = exercise.filter { it.set_id != null }.map {
            PlannedSet(
                SetKind.of(it.kind!!), range(it.reps_min, it.reps_max), range(it.rir_min, it.rir_max), it.weight, it.metres, it.seconds?.toInt(),
                it.rest_seconds?.toInt(),
            )
        }
        TemplateExercise(
            PlannedExercise(e.exercise_id!!, sets, e.cue!!, e.superset, e.progression!!), e.exercise_name!!, ExerciseType.of(e.type!!),
            Muscle.of(e.primary_muscle!!), WeightUnit.of(e.unit),
        )
    }
    Template(t.id, t.name, t.note, t.archived, exercises, t.last_done)
}
