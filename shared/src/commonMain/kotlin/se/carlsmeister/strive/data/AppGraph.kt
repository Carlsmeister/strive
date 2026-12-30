package se.carlsmeister.strive.data

import se.carlsmeister.strive.db.StriveDatabase
import androidx.compose.runtime.staticCompositionLocalOf
import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import se.carlsmeister.strive.workout.NoRestAlerts
import se.carlsmeister.strive.workout.RestAlerts
import se.carlsmeister.strive.workout.Resting
import se.carlsmeister.strive.workout.WorkoutToasts
import se.carlsmeister.strive.workout.holdFor
import se.carlsmeister.strive.workout.screenReaderRunning
import strive.shared.generated.resources.Res

/** The database file's name on both phones. */
internal const val DATABASE = "strive.db"

/**
 * Everything the app hands around, built when it starts, to check a log being restored, and again after a restore (`AppHost`), and wired
 * by hand (ADR 0005).
 */
class AppGraph internal constructor(private val driver: SqlDriver, alerts: RestAlerts = NoRestAlerts) {
    /**
     * One query at a time, so whoever holds it ([alone]) knows no other is running (ADR 0010). Not cancellable, or a write waiting its
     * turn would be dropped when the dialog that made it closes.
     */
    private val io = Dispatchers.IO.limitedParallelism(1) + NonCancellable
    private val database = StriveDatabase(driver)
    internal val settings: Settings = SqlSettings(database, io)
    private val sqlExercises = SqlExercises(database, io)
    internal val exercises: Exercises = sqlExercises
    internal val sessions: Sessions = SqlSessions(database, io)
    internal val templates: Templates = SqlTemplates(database, io)

    /** Timers and the last export's write, which outlive the screen, on Default so they run in real time under UI tests too (P5). */
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * How long a toast of [toasts] shows; board shots raise it so a toast never ends (P5). A template's note shows twice as long. A Removed
     * toast under a screen reader holds until acted on, or until the activity is recreated (a rotation, a language change), when [prepare]
     * writes the removal.
     */
    internal var toastHoldMillis = 4_000L
    internal val toasts = WorkoutToasts(scope, sessions::removeExercise, { templates.setArchived(it, false) }) {
        holdFor(it, toastHoldMillis, screenReaderRunning())
    }

    /** The running rest: it outlives the workout screen when the workout is minimised (Q19), and the app being killed. */
    internal val resting = Resting(scope, sessions, settings, toasts.hidden, alerts)

    /** Runs [block] on the database's driver while no query of the graph's runs. */
    internal suspend fun <T> alone(block: (SqlDriver) -> T): T = withContext(io) { block(driver) }

    /** Cancels the graph's [scope]: before a restore closes the database, and in tests when they are done with a graph. */
    internal fun close() = scope.cancel()

    /**
     * Takes up the rest a killed app left, writes a removal still held for Undo and deletes the edit left behind (ADR 0012), then brings the
     * exercise library up to the seed shipped with this build; cheap when it already is.
     */
    internal suspend fun prepare() {
        resting.resume() // first, so a slow seed cannot delay it
        // Before the drop, since the copy's ids go to the next rows. Only with a removal held: settling clears any other toast too.
        if (toasts.hidden.value.isNotEmpty()) toasts.settle()
        sessions.dropEdits()
        seedExercises(Res.readBytes("files/exercises.json").decodeToString(), EXERCISE_SEED, sqlExercises, settings)
    }
}

/**
 * Raise when files/exercises.json changes, so installed apps take the new seed (#41). The first seed from 5 on that a log takes also
 * releases exercises edited before version 10 (ADR 0017).
 */
internal const val EXERCISE_SEED = 5

/** How a screen reaches the graph: `LocalAppGraph.current.settings`. */
internal val LocalAppGraph = staticCompositionLocalOf<AppGraph> { error("App provides the AppGraph") }
