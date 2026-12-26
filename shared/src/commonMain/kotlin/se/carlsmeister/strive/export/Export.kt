package se.carlsmeister.strive.export

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.format.DateTimeComponents
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import se.carlsmeister.strive.FileExchange
import se.carlsmeister.strive.data.AppGraph
import se.carlsmeister.strive.data.Settings
import se.carlsmeister.strive.data.WeightUnit
import se.carlsmeister.strive.data.Workout
import se.carlsmeister.strive.data.unitIn
import se.carlsmeister.strive.workout.now
import kotlin.time.Instant

internal enum class ExportPeriod { SinceLast, All }

/** The last shared export: [at] when it was shared, [through] the latest end of a workout it held, both epoch milliseconds. */
internal data class LastExport(val at: Long, val through: Long)

internal const val LAST_EXPORT_KEY = "last_export"

/** Null until an export is shared, and when the stored value cannot be read. */
internal fun Settings.lastExport(): Flow<LastExport?> = get(LAST_EXPORT_KEY).map { stored ->
    val (at, through) = stored.orEmpty().split(",").map { it.toLongOrNull() }.takeIf { it.size == 2 } ?: return@map null
    if (at == null || through == null) null else LastExport(at, through)
}

internal suspend fun Settings.putLastExport(last: LastExport) = put(LAST_EXPORT_KEY, "${last.at},${last.through}")

/**
 * The finished workouts to export, oldest start first. Their end decides what is new, since a workout open during the last export had
 * already started (ADR 0014).
 */
internal fun List<Workout>.forExport(period: ExportPeriod, last: LastExport?): List<Workout> =
    filter { period == ExportPeriod.All || last == null || it.endedAt!! > last.through }.sortedBy { it.startedAt }

/** An export ready to share: [bytes] hold [workouts], all finished and at least one. */
internal class ExportFile(val name: String, val workouts: List<Workout>, val bytes: ByteArray)

/**
 * False when starting the share threw. True does not mean a sheet opened: iOS ignores a second one without an error. The last export
 * moves once the phone reports the share (ADR 0014), on the graph's scope, so leaving the screen does not lose the write.
 */
internal fun AppGraph.share(file: ExportFile, files: FileExchange): Boolean = try {
    val through = file.workouts.maxOf { it.endedAt!! } // before the share, so a file that breaks ExportFile's rule never goes out
    files.share(file.name, file.bytes) {
        scope.launch {
            try {
                settings.putLastExport(LastExport(now(), through))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent, since the file did go out and an export that is not recorded is safe: its workouts are offered again (ADR 0014).
            }
        }
    }
    true
} catch (_: Exception) {
    false
}

internal fun exportName(now: Long, zone: TimeZone) = "strive-${Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date}.json"

/** Finished [workouts] as Strive JSON. ADR 0014 says what each field means and when the version is raised. */
internal fun striveJson(workouts: List<Workout>, default: WeightUnit, zone: TimeZone): String =
    json.encodeToString(LogJson(workouts = workouts.map { it.toJson(default, zone) }))

private val json = Json {
    prettyPrint = true
    encodeDefaults = true
    explicitNulls = false
}

@Serializable
private class LogJson(val format: String = "strive", val version: Int = 1, val workouts: List<WorkoutJson>)

@Serializable
private class WorkoutJson(
    val name: String, val start: String, val end: String, val rpe: Int?, val note: String, val exercises: List<ExerciseJson>,
)

@Serializable
private class ExerciseJson(
    val name: String, val type: String, val unit: String, @SerialName("per_side") val perSide: Boolean, val skipped: Boolean,
    val superset: Long?, val note: String, val sets: List<SetJson>,
)

@Serializable
private class SetJson(val kind: String, val weight: Double?, val reps: Int?, val rir: Int?, val seconds: Int?, val metres: Double?)

private fun Workout.toJson(default: WeightUnit, zone: TimeZone) = WorkoutJson(
    name, localTime(startedAt, zone), localTime(endedAt!!, zone), rpe, note,
    exercises.map { e ->
        ExerciseJson(
            e.name, e.type.key, e.unitIn(default).key, e.perSide, e.skipped, e.superset, e.note,
            e.sets.filter { it.done }.map { SetJson(it.kind.key, it.weight, it.reps, it.rir, it.seconds, it.metres) },
        )
    },
)

private fun localTime(millis: Long, zone: TimeZone): String {
    val second = Instant.fromEpochSeconds(millis / 1_000)
    return second.format(DateTimeComponents.Formats.ISO_DATE_TIME_OFFSET, zone.offsetAt(second))
}
