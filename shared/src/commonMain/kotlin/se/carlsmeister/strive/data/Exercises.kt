package se.carlsmeister.strive.data

import se.carlsmeister.strive.db.StriveDatabase
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import app.cash.sqldelight.coroutines.mapToOneOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.coroutines.CoroutineContext

/** The twelve library sections, in the order the library lists them (#17 Q34). */
internal enum class Muscle(val key: String) {
    Chest("chest"), Back("back"), Shoulders("shoulders"), Biceps("biceps"), Triceps("triceps"), Forearms("forearms"),
    Quads("quads"), Hamstrings("hamstrings"), Glutes("glutes"), Calves("calves"), Core("core"), FullBody("full_body");

    companion object {
        fun of(key: String) = entries.first { it.key == key }
    }
}

/** What a set of the exercise records (#17 Q2). */
internal enum class ExerciseType(val key: String) {
    WeightReps("weight_reps"), BodyweightReps("bodyweight_reps"), Reps("reps"), Distance("distance"), Time("time");

    companion object {
        fun of(key: String) = entries.first { it.key == key }
    }
}

/** Mobility and conditioning stay out of the muscle sections, under their own chips (decision 36). */
internal enum class Category(val key: String) {
    Strength("strength"), Mobility("mobility"), Conditioning("conditioning");

    companion object {
        fun of(key: String) = entries.first { it.key == key }
    }
}

/** "I mina program": the coach's YES / SUB / TEST / NO from Carl's exercise library. */
internal enum class Mark { Yes, Sub, Test, No }

internal data class Exercise(
    val id: Long,
    val name: String,
    val aliases: List<String>,
    val primary: Muscle,
    val secondary: List<Muscle>,
    val pattern: String,
    val equipment: String,
    val type: ExerciseType,
    val perSide: Boolean,
    val step: Double?,
    val bar: Double?,
    val category: Category,
    val stepsEn: String,
    val tipsEn: String,
    val stepsSv: String,
    val tipsSv: String,
    val mark: Mark?,
    val note: String?,
    /** The unit its weights are in; null for the app default. */
    val unit: WeightUnit? = null,
    /** The exercise suggested first when this one is swapped. */
    val alternativeId: Long? = null,
    val archived: Boolean = false,
)

/**
 * What an exercise has been used for: [used] when any workout has it, also one skipped without sets, or any template; a workout's [sets]
 * with an edit's copies, and the [logged] sets without them.
 */
internal data class Usage(val used: Boolean = false, val sets: Int = 0, val logged: Int = 0)

internal interface Exercises {
    /** Every exercise not archived, sent again whenever one changes. */
    fun all(): Flow<List<Exercise>>

    /** Every exercise, archived ones too. */
    fun library(): Flow<List<Exercise>>

    fun byId(id: Long): Flow<Exercise?>

    fun usage(id: Long): Flow<Usage>

    /**
     * Stores a [ExerciseDraft.ready] draft as an exercise of Carl's own and gives its id; null, with nothing stored, when another exercise,
     * archived or not, has its name in any capitals.
     */
    suspend fun create(draft: ExerciseDraft, swedish: Boolean): Long?

    /**
     * False, with nothing changed, when no exercise has the [id], when the name is taken as [create] says, or when the exercise has sets
     * and the type differs, or per side does for a time exercise. A change to anything but mark, alternative, note, step, bar and unit ends
     * the seed's corrections to it (ADR 0015, ADR 0017).
     */
    suspend fun update(id: Long, draft: ExerciseDraft, swedish: Boolean): Boolean

    /** An archived exercise is left out of [all] and [Sessions.recent], and stays in the workouts that have it. */
    suspend fun setArchived(id: Long, archived: Boolean)

    /** False, with nothing changed, when a workout or a template has the exercise. No later seed brings a deleted built-in one back. */
    suspend fun delete(id: Long): Boolean

    suspend fun setMark(id: Long, mark: Mark?)

    /** The exercise suggested first when this one is swapped, or none. */
    suspend fun setAlternative(id: Long, alternativeId: Long?)

    /** The sticky note, shown every time the exercise is done (Q15). */
    suspend fun setNote(id: Long, note: String)

    /**
     * A step or bar that differs from the stored one is Carl's from then on, and no seed writes over it; a missing step counts as 2.5
     * (ADR 0017).
     */
    suspend fun setSettings(id: Long, step: Double?, bar: Double?, unit: WeightUnit?)
}

/** One row of `files/exercises.json`; keys the app does not use (the image prompt, review state) are ignored. */
@Serializable
internal data class SeedExercise(
    val name: String,
    val aliases: String = "",
    @SerialName("primary_muscle") val primaryMuscle: String,
    @SerialName("secondary_muscles") val secondaryMuscles: List<String>,
    val pattern: String,
    val equipment: String,
    val type: String,
    @SerialName("per_side") val perSide: Boolean,
    val step: Double? = null,
    val bar: Double? = null,
    val category: String,
    @SerialName("steps_en") val stepsEn: String,
    @SerialName("tips_en") val tipsEn: String,
    @SerialName("steps_sv") val stepsSv: String,
    @SerialName("tips_sv") val tipsSv: String,
)

internal class SqlExercises(private val database: StriveDatabase, private val io: CoroutineContext = Dispatchers.IO) : Exercises {
    private val queries = database.exerciseQueries

    override fun all() = queries.all(::exercise).asFlow().mapToList(io)

    override fun library() = queries.library(::exercise).asFlow().mapToList(io)

    override fun byId(id: Long) = queries.byId(id, ::exercise).asFlow().mapToOneOrNull(io)

    override fun usage(id: Long) = usageOf(id).asFlow().mapToOne(io)

    private fun usageOf(id: Long) = queries.usage(id) { uses, sets, logged -> Usage(uses!! > 0, sets.toInt(), logged.toInt()) }

    override suspend fun create(draft: ExerciseDraft, swedish: Boolean) = withContext(io) {
        database.transactionWithResult {
            if (taken(draft.name)) return@transactionWithResult null
            queries.insertOwn(draft.name.trim(), draft.primary!!.key, draft.type.key)
            val id = database.sessionQueries.lastId().executeAsOne()
            save(queries.byId(id, ::exercise).executeAsOne().with(draft, swedish))
            id
        }
    }

    override suspend fun update(id: Long, draft: ExerciseDraft, swedish: Boolean) = withContext(io) {
        database.transactionWithResult {
            val old = queries.byId(id, ::exercise).executeAsOneOrNull() ?: return@transactionWithResult false
            val new = old.with(draft, swedish)
            val rereads = new.type != old.type || (new.type == ExerciseType.Time && new.perSide != old.perSide)
            if (taken(draft.name, id) || (rereads && usageOf(id).executeAsOne().sets > 0)) return@transactionWithResult false
            save(new)
            // Compared with an untouched form, not with the row: saving drops a step or bar the type has no use for.
            val untouched = old.with(old.draft(swedish), swedish)
            keepOwn(untouched, new.step, new.bar)
            val kept = untouched.copy(mark = new.mark, alternativeId = new.alternativeId, note = new.note, step = new.step, bar = new.bar,
                unit = new.unit)
            if (new != kept) queries.setEdited(id)
            true
        }
    }

    /** Makes the step and bar that differ from what the exercise [was] Carl's own; a missing step counts as the 2.5 every screen shows for it. */
    private fun keepOwn(was: Exercise, step: Double?, bar: Double?) {
        if ((step ?: 2.5) != (was.step ?: 2.5)) queries.setOwnStep(was.id)
        if (bar != was.bar) queries.setOwnBar(was.id)
    }

    // In Kotlin: SQLite folds the capitals of ASCII only, not of å, ä and ö.
    private fun taken(name: String, by: Long? = null) =
        queries.names().executeAsList().any { it.id != by && it.name.trim().equals(name.trim(), ignoreCase = true) }

    private fun save(e: Exercise) = queries.save(
        e.name, e.primary.key, e.secondary.joinToString(",") { it.key }, e.pattern, e.equipment, e.type.key, e.perSide, e.step, e.bar,
        e.unit?.key, e.stepsEn, e.stepsSv, e.mark?.name, e.note, e.alternativeId, e.id,
    )

    override suspend fun setArchived(id: Long, archived: Boolean) {
        withContext(io) { queries.setArchived(archived, id) }
    }

    override suspend fun delete(id: Long) = withContext(io) {
        database.transactionWithResult {
            if (usageOf(id).executeAsOne().used) return@transactionWithResult false
            queries.keepDeletedSeed(id)
            queries.clearAlternative(id)
            queries.deleteExercise(id)
            true
        }
    }

    override suspend fun setMark(id: Long, mark: Mark?) {
        withContext(io) { queries.setMark(mark?.name, id) }
    }

    override suspend fun setAlternative(id: Long, alternativeId: Long?) {
        withContext(io) { queries.setAlternative(alternativeId, id) }
    }

    override suspend fun setNote(id: Long, note: String) {
        withContext(io) { queries.setNote(note.ifEmpty { null }, id) }
    }

    override suspend fun setSettings(id: Long, step: Double?, bar: Double?, unit: WeightUnit?) {
        withContext(io) {
            database.transaction {
                val old = queries.byId(id, ::exercise).executeAsOneOrNull() ?: return@transaction
                keepOwn(old, step, bar)
                queries.setSettings(step, bar, unit?.key, id)
            }
        }
    }

    suspend fun seed(rows: List<SeedExercise>, releaseEdited: Boolean = false) = withContext(io) {
        database.transaction {
            val seeded = queries.seedNames().executeAsList().toSet()
            val taken = queries.names().executeAsList().map { it.name }
            for (r in rows) {
                val secondary = r.secondaryMuscles.joinToString(",")
                // UNIQUE tells capitals apart, and the form would refuse to save either of two such names (ADR 0015).
                if (r.name !in seeded && taken.none { it.equals(r.name, ignoreCase = true) }) {
                    queries.insertSeed(r.name, r.aliases, r.primaryMuscle, secondary, r.pattern, r.equipment, r.type, r.perSide, r.step,
                        r.bar, r.category, r.stepsEn, r.tipsEn, r.stepsSv, r.tipsSv)
                }
                if (releaseEdited) release(r)
                queries.updateSeed(r.aliases, r.primaryMuscle, secondary, r.pattern, r.equipment, r.type, r.perSide, r.category, r.stepsEn,
                    r.tipsEn, r.stepsSv, r.tipsSv, r.name)
                queries.updateSeedStep(r.step, r.name)
                queries.updateSeedBar(r.bar, r.name)
            }
        }
    }

    /**
     * Before version 10 a changed step, bar or unit set edited too. An edited exercise that differs from the seed in nothing else takes
     * corrections again, and the step and bar that differ are Carl's; any other stays edited (ADR 0017).
     */
    private fun release(r: SeedExercise) {
        val e = queries.editedSeed(r.name, ::exercise).executeAsOneOrNull() ?: return
        val seeded = exercise(
            e.id, r.name, r.aliases, r.primaryMuscle, r.secondaryMuscles.joinToString(","), r.pattern, r.equipment, r.type, r.perSide, r.step,
            r.bar, r.category, r.stepsEn, r.tipsEn, r.stepsSv, r.tipsSv, e.mark?.name, e.note, false, e.archived, e.unit?.key, r.name,
            e.alternativeId, false, false,
        )
        if (e.copy(step = r.step, bar = r.bar) != seeded) return
        queries.clearEdited(e.id)
        keepOwn(seeded, e.step, e.bar)
    }

    @Suppress("LongParameterList")
    private fun exercise(
        id: Long, name: String, aliases: String, primary: String, secondary: String, pattern: String, equipment: String, type: String,
        perSide: Boolean, step: Double?, bar: Double?, category: String, stepsEn: String, tipsEn: String, stepsSv: String,
        tipsSv: String, mark: String?, note: String?, @Suppress("UNUSED_PARAMETER") edited: Boolean,
        archived: Boolean, unit: String?, @Suppress("UNUSED_PARAMETER") seedName: String?, alternativeId: Long?,
        @Suppress("UNUSED_PARAMETER") ownStep: Boolean, @Suppress("UNUSED_PARAMETER") ownBar: Boolean,
    ) = Exercise(
        id, name, aliases.split("|").map { it.trim() }.filter { it.isNotEmpty() }, Muscle.of(primary),
        secondary.split(",").filter { it.isNotEmpty() }.map(Muscle::of), pattern, equipment, ExerciseType.of(type), perSide, step, bar,
        Category.of(category), stepsEn, tipsEn, stepsSv, tipsSv, mark?.let(Mark::valueOf), note, WeightUnit.of(unit),
        alternativeId, archived,
    )
}

private val json = Json { ignoreUnknownKeys = true }

/** Seeds or updates the library when [version] is newer than the one this database last took (#41). */
internal suspend fun seedExercises(seedJson: String, version: Int, exercises: SqlExercises, settings: Settings) {
    val taken = settings.get(SEED_VERSION).first()?.toIntOrNull() ?: 0
    if (taken >= version) return
    // Seed 5 is the first one shipped with version 10.
    exercises.seed(json.decodeFromString<List<SeedExercise>>(seedJson), releaseEdited = taken < 5)
    settings.put(SEED_VERSION, version.toString())
}

internal const val SEED_VERSION = "exercise_seed_version"