package se.carlsmeister.strive.workout

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import se.carlsmeister.strive.data.Rest
import se.carlsmeister.strive.data.SessionExercise
import se.carlsmeister.strive.data.Sessions
import se.carlsmeister.strive.data.Settings
import se.carlsmeister.strive.data.WorkoutSet
import kotlin.concurrent.Volatile

private const val RUNNING_KEY = "rest_running"
private const val WAITING_KEY = "rest_waiting"

/** An end noticed later than this passes in silence. */
private const val RING_WITHIN_MS = 2_000L

/** What the workout says about notifications (SH-08): Strive's own question before the system's dialog, or that they are off. */
internal enum class RestPrompt { Ask, Denied }

/**
 * The latest rest after a set, kept once it ends or is skipped: the next log stores how long it really was. [before] is the one that
 * waited until set [logged] was logged, and waits again if that set is un-ticked; only [rest] is stored.
 */
private data class Waiting(val rest: Rest? = null, val logged: Long? = null, val before: Rest? = null)

/**
 * The one owner of the running rest (#43): it starts, changes and ends it, rings, tells the phone, and stores it so a killed app comes
 * back to it. Its own work on [scope] compares a rest before it ends it, so one started in between is left alone; calls from the UI
 * thread replace the rest outright.
 */
internal class Resting(
    private val scope: CoroutineScope,
    private val sessions: Sessions,
    private val settings: Settings,
    private val hidden: StateFlow<Set<Long>>,
    private val alerts: RestAlerts,
    private val clock: () -> Long = ::now,
) {
    private val current = MutableStateFlow<Rest?>(null)
    val running: StateFlow<Rest?> = current.asStateFlow()

    private val waiting = MutableStateFlow(Waiting())

    /** The latest write of a set; done once every one before it is too. Assigned before the rest it starts, so [sync] never misses it. */
    private var write: Job? = null

    @Volatile
    private var visibleSince: Long? = null

    /** Whether the app is on screen, set by [App]: then the owner rings, else the phone's notification does. */
    var visible: Boolean
        get() = visibleSince != null
        set(value) {
            val cameBack = value && visibleSince == null
            visibleSince = if (value) visibleSince ?: clock() else null
            if (cameBack) recheck.update { it + 1 } // last: [sync] reads [visible] on another thread
        }

    private val asking = MutableStateFlow<RestPrompt?>(null)

    /**
     * Raised at a workout's first rest unless notifications are allowed, and not by its later rests until the app restarts. A no in the
     * system's dialog turns it to Denied. Null again without an open workout.
     */
    val prompt: StateFlow<RestPrompt?> = asking.asStateFlow()

    /**
     * Raised when the permission may have changed: if it was not allowed at the workout's first rest, [sync] reads it again and, once
     * allowed, hands the phone the same notice again. Also raised when the app comes on screen, for [RestAlerts.tidy].
     */
    private val recheck = MutableStateFlow(0)

    /** Asks with the system's dialog. The prompt goes at once, so a second tap finds none to answer. */
    fun allow() {
        if (!asking.compareAndSet(RestPrompt.Ask, null)) return
        scope.launch {
            if (!alerts.ask()) asking.value = RestPrompt.Denied
            recheck.update { it + 1 } // after a no too: the workout may have ended under the dialog
        }
    }

    fun dismissPrompt() { asking.value = null }

    fun openSettings() = alerts.openSettings()

    /** How long an ended rest stays; board shots raise it. */
    var holdMillis = 600L

    /** Starts [rest] in place of the one running; one of 0 seconds or less starts none. */
    fun start(rest: Rest) {
        if (rest.seconds <= 0) return
        if (rest.setId != null) waiting.update { it.copy(rest = rest) }
        current.value = rest
    }

    /** Saves [set], one of [exercises] as they were before it. Logging it starts its rest (Q10, Q17); a new rest length moves the running one. */
    fun save(set: WorkoutSet, exercises: List<SessionExercise>, defaultRest: Int) {
        val at = clock()
        val old = exercises.firstNotNullOfOrNull { e -> e.sets.firstOrNull { it.id == set.id } }
        val logged = set.done && old?.done != true
        val rested = waiting.value.rest?.takeIf { logged && it.setId != set.id }
        val before = write
        // Undispatched: the set is in the database's queue before this returns, ahead of a Finish or an un-tick that comes after it.
        write = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            sessions.saveSet(set)
            rested?.setId?.let { sessions.setActualRest(it, ((at - rested.startedAt) / 1_000).toInt().coerceAtLeast(0)) }
            before?.join()
        }
        if (logged) {
            val after = exercises.map { e -> e.copy(sets = e.sets.map { if (it.id == set.id) set else it }) }
            waiting.value = Waiting(logged = set.id, before = rested)
            // In a superset the rest starts once every set in the round is logged, in either order (choice 6); until then one running goes on.
            restAfterLogging(after, set.id)?.let {
                val rest = Rest(at, restOf(it, defaultRest), it.id)
                if (rest.seconds > 0) start(rest) else skip()
            }
        } else if (old != null && restOf(old, defaultRest) != restOf(set, defaultRest) && current.value?.setId == set.id) {
            change(restOf(set, defaultRest))
        }
    }

    /** Gives the running rest a new length from its own start; one already past its new end ends quietly. */
    fun change(seconds: Int) = current.update { rest -> rest?.copy(seconds = seconds, over = false)?.takeIf { it.endsAt > clock() } }

    fun skip() { current.value = null }

    /** Takes up the rest a killed app left and starts looking after it; once per owner. It outlives a caller cancelled halfway. */
    suspend fun resume() = resuming.join()

    private val resuming = scope.launch(start = CoroutineStart.LAZY) {
        val stored = stored(RUNNING_KEY)
        val storedWaiting = stored(WAITING_KEY)
        // The phone still has the notice the killed app gave it.
        handedEnd = stored?.endsAt ?: 0
        if (stored != null && stored.endsAt > clock()) current.compareAndSet(null, stored)
        waiting.compareAndSet(Waiting(), Waiting(storedWaiting))
        scope.launch { current.collect { store(RUNNING_KEY, it) } }
        scope.launch { waiting.collect { store(WAITING_KEY, it.rest) } }
        scope.launch { current.collectLatest { rest -> if (rest != null) end(rest) } }
        scope.launch { combine(current, sessions.open(), hidden, recheck) { _, _, _, _ -> }.collect { sync() } }
    }

    /** A rest as [store] wrote it; none when it cannot be read. */
    private suspend fun stored(key: String): Rest? {
        val parts = settings.get(key).first()?.split(',')?.takeIf { it.size == 3 } ?: return null
        val setId = parts[2].toLongOrNull()
        if (setId == null && parts[2].isNotEmpty()) return null
        return Rest(parts[0].toLongOrNull() ?: return null, parts[1].toIntOrNull() ?: return null, setId)
    }

    private suspend fun store(key: String, rest: Rest?) =
        settings.put(key, if (rest == null || rest.over) "" else "${rest.startedAt},${rest.seconds},${rest.setId ?: ""}")

    /** Waits for [rest] to run out and ends it, and takes an ended one off the screen. */
    private suspend fun end(rest: Rest) {
        if (rest.over) {
            delay(holdMillis)
            current.compareAndSet(rest, null)
            return
        }
        while (true) {
            val left = rest.endsAt - clock()
            if (left <= 0) break
            // A delay stands still while the phone sleeps, so the clock is read again every second.
            delay(minOf(left, 1_000))
        }
        val since = visibleSince
        if (since != null && since <= rest.endsAt && clock() - rest.endsAt < RING_WITHIN_MS) {
            if (current.compareAndSet(rest, rest.copy(over = true))) alerts.ring()
        } else {
            current.compareAndSet(rest, null)
        }
    }

    // Only [sync] uses these once [resuming] is done, one run at a time.
    private var shown: RestNotice? = null
    private var handedEnd = 0L
    private var promptedIn: Long? = null // the workout whose first rest has read the permission
    private var blocked = false // it was not allowed then
    private var checked = 0

    /**
     * Ends a rest whose set is no longer logged, takes back the seconds the latest log stored if its set is not, and keeps the phone's
     * notice and the prompt in step with the rest and the workout.
     */
    private suspend fun sync() {
        // In this order: the rests first, then the write they came with, then a log that has it.
        val rest = current.value
        val waited = waiting.value
        write?.join()
        val workout = sessions.open().first()
        fun holds(setId: Long?) = workout != null &&
            (setId == null || workout.exercises.any { e -> !e.skipped && e.sets.any { it.id == setId && it.done } })
        // A skipped exercise's sets stay logged, so skipping one takes back no seconds.
        val logged = workout != null && workout.exercises.any { e -> e.sets.any { it.id == waited.logged && it.done } }
        if (waited.logged != null && !logged) {
            val before = waited.before?.takeIf { holds(it.setId) }
            // Cleared before it waits again, so a log that finds it waiting writes its seconds after this.
            before?.setId?.let { sessions.setActualRest(it, null) }
            waiting.compareAndSet(waited, Waiting(before))
        } else if (waited.rest != null && !holds(waited.rest.setId)) {
            waiting.compareAndSet(waited, waited.copy(rest = null))
        }
        val kept = rest?.takeIf { holds(it.setId) }
        if (kept == null) current.compareAndSet(rest, null)

        val checks = recheck.value
        // Also without a workout: a discarded one's id goes to the next.
        if (workout == null || workout.id != promptedIn) {
            promptedIn = null
            blocked = false
            asking.value = null
        } else if (checks != checked && blocked && alerts.permission() == Permission.Allowed) {
            blocked = false
            asking.value = null
            shown = null
        }
        checked = checks

        if (workout != null && kept != null && !kept.over && kept.endsAt > clock()) {
            val seen = workout.without(hidden.value)
            val planned = nextUp(seen)?.let { (e, i) -> Planned(e.sets[i], e.type) }
            val notice = RestNotice(kept, workout.name, workout.startedAt, nextSet(seen), planned)
            if (notice != shown) {
                alerts.show(notice)
                shown = notice
                handedEnd = notice.endsAt
            }
            if (promptedIn == null) {
                promptedIn = workout.id
                val permission = alerts.permission()
                blocked = permission != Permission.Allowed
                asking.value = when (permission) {
                    Permission.NotAsked -> RestPrompt.Ask
                    Permission.Denied -> RestPrompt.Denied
                    Permission.Allowed -> null
                }
            }
        } else if (handedEnd > clock()) {
            // Only while its end is ahead: a rest that ran out is the alarm's to finish, and clearing could cancel it as it fires.
            alerts.clear()
            shown = null
            handedEnd = 0
        } else if (visible) {
            // Nothing handed to the phone is still ahead, and with the app on screen an ended rest needs no word from it.
            alerts.tidy()
        }
    }
}
