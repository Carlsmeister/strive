package se.carlsmeister.strive.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import se.carlsmeister.strive.db.StriveDatabase
import se.carlsmeister.strive.workout.NoRestAlerts
import se.carlsmeister.strive.workout.RestAlerts

/** A picked or kept log being checked, and then on its way in. */
internal const val STAGED = "restore.db"
/** The log the latest restore or undo replaced; undo brings it back. */
internal const val KEPT = "kept.db"
/** The current log during a swap, and only then. */
internal const val ASIDE = "aside.db"

/** The files in the app's database folder, by name, and the driver that opens one. */
internal interface DatabaseFiles {
    /** Opens [name] with the app's driver: created, or migrated up to [schema]'s version. */
    fun open(name: String, schema: SqlSchema<QueryResult.Value<Unit>>): SqlDriver

    /** The file's bytes, or null when there is none. */
    fun read(name: String): ByteArray?

    /** Returns only once [bytes] are on disk; throws when it cannot put them there. */
    fun write(name: String, bytes: ByteArray)

    /** Puts [from] in [to]'s place in one step; throws when it cannot. */
    fun rename(from: String, to: String)

    /** Deletes [name] if it is there. */
    fun delete(name: String)

    fun exists(name: String): Boolean
}

/** What the app tells the user about a backup, a restore or an undo. */
internal enum class Notice { BackupFailed, CannotOpen, Newer, Restored, RestoreFailed, Undone, UndoFailed }

/** What the app asks before it replaces the log. */
internal enum class Question { Restore, Undo }

/** Holds the open [AppGraph], makes the backup from its database file, and swaps in another log: a picked one, or the one kept for undo. */
class AppHost internal constructor(private val files: DatabaseFiles, private val alerts: RestAlerts = NoRestAlerts) {
    init {
        files.settle()
    }

    internal var graph by mutableStateOf<AppGraph?>(AppGraph(files.open(DATABASE, StriveDatabase.Schema), alerts))
        private set
    internal var notice by mutableStateOf<Notice?>(null)

    /** Set by a tap on the phone's notification or the Live Activity, which asks for the workout; the app clears it once it has answered. */
    internal var opening by mutableStateOf(false)

    /** Set while a checked copy waits for the answer. */
    internal var asking by mutableStateOf<Question?>(null)
        private set

    /** Whether there is a replaced log to bring back. */
    internal var kept by mutableStateOf(files.exists(KEPT))
        private set

    /** The graph [confirm] took away and the question it answered, until [swap] is done with them. */
    private var leaving: Pair<AppGraph, Question>? = null
    private val turn = Mutex()

    /** Hands [share] the whole database as one file's bytes, in the caller's context. */
    internal suspend fun backup(share: (ByteArray) -> Unit) {
        val graph = graph ?: return
        notice = null
        try {
            val bytes = graph.alone { driver ->
                driver.checkpoint()
                check((files.read("$DATABASE-wal")?.size ?: 0) == 0) { "the write-ahead log is not empty" }
                files.read(DATABASE)!!
            }
            share(bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            notice = Notice.BackupFailed
        }
    }

    /** Checks a picked file's [bytes], null when it could not be read, and asks before anything is replaced. */
    internal suspend fun pick(bytes: ByteArray?) = ask(Question.Restore) { stage(bytes) }

    /** Checks the kept log and asks, as [pick] does about a file. */
    internal suspend fun undo() = ask(Question.Undo) {
        // The kept file is only read, never opened: opening migrates it, and Android deletes one it finds corrupt.
        val bytes = try { files.read(KEPT) } catch (_: Exception) { null }
        if (stage(bytes) == null) null else Notice.UndoFailed
    }

    /** Not cancellable: a rotated activity must not leave the copy half made. */
    private suspend fun ask(question: Question, stage: suspend () -> Notice?): Unit = withContext(NonCancellable + Dispatchers.IO) {
        turn.withLock {
            // A second tap, or a file that comes while the question is up, must not change what it asks about.
            if (asking != null || graph == null) return@withLock
            notice = null
            val refused = stage()
            if (refused == null) asking = question else notice = refused
        }
    }

    /**
     * Writes [bytes] to [STAGED], migrates them there and reads them as the app does, since a log it cannot read would stop it at every
     * start; null when the copy is ready to go in.
     */
    private suspend fun stage(bytes: ByteArray?): Notice? {
        if (bytes == null) return Notice.RestoreFailed
        refusal(bytes)?.let { return it }
        try {
            files.wipe(STAGED)
            files.write(STAGED, bytes)
        } catch (_: Exception) {
            files.dropCopy()
            return Notice.RestoreFailed
        }
        try {
            val driver = files.open(STAGED, BackupSchema)
            try {
                check(driver.first("PRAGMA quick_check") { getString(0) } == "ok") { "the file is damaged" }
                val graph = AppGraph(driver)
                try {
                    graph.settings.get(SEED_VERSION).first()
                    graph.exercises.library().first()
                    graph.sessions.open().first()
                    graph.sessions.history().first()
                    graph.templates.all().first()
                    driver.first("SELECT COUNT(name) FROM deleted_seed") { getLong(0) }
                } finally {
                    graph.close()
                }
                driver.checkpoint()
            } finally {
                driver.close()
            }
        } catch (_: Exception) {
            files.dropCopy()
            return Notice.CannotOpen
        }
        return null
    }

    /** Answers no. */
    internal fun cancel() {
        if (asking == null) return
        files.dropCopy() // before the question goes, so nothing new is staged under the wipe
        asking = null
    }

    /** Answers yes: takes the graph away, so the screens go, and then [swap] runs. */
    internal fun confirm() {
        val question = asking ?: return
        leaving = graph!! to question
        graph = null // before the question goes, so there is no moment when a new file can be staged
        asking = null
    }

    /** Runs once the old screens are gone. A kill leaves every log whole under some name, and the next start settles which is which. */
    internal suspend fun swap() = withContext(NonCancellable + Dispatchers.IO) {
        turn.withLock { // a recreated activity asks again while the first swap runs
            val (old, question) = leaving ?: return@withLock
            val done = try {
                old.close()
                old.scope.coroutineContext.job.join() // a removal caught between its start and its write must not find the database closed
                alerts.clear() // only now: until its scope is done, the old log's rest could still show its notification
                old.alone { try { it.checkpoint() } finally { it.close() } }
                // A write still in a write-ahead log would be left behind by the rename.
                for (name in listOf(DATABASE, STAGED)) check(files.read("$name-wal")?.isEmpty() ?: true)
                for (name in listOf(DATABASE, STAGED)) SIDECARS.forEach { files.delete(name + it) }
                files.rename(DATABASE, ASIDE)
                files.rename(STAGED, DATABASE)
                true
            } catch (_: Exception) {
                false
            }
            files.settle()
            graph = AppGraph(files.open(DATABASE, StriveDatabase.Schema), alerts)
            kept = files.exists(KEPT)
            leaving = null
            notice = when (question) {
                Question.Restore -> if (done) Notice.Restored else Notice.RestoreFailed
                Question.Undo -> if (done) Notice.Undone else Notice.UndoFailed
            }
        }
    }
}

/** The size of the header SQLite starts every database file with. */
private const val HEADER = 100

/** Why a file that starts with [header] cannot be restored, or null when it may be a log this version opens. */
internal fun refusal(header: ByteArray): Notice? {
    if (header.size < HEADER || !header.copyOf(16).contentEquals("SQLite format 3\u0000".encodeToByteArray())) return Notice.CannotOpen
    val version = (60..63).fold(0L) { v, i -> (v shl 8) or (header[i].toLong() and 0xff) }
    return when {
        version < 1 -> Notice.CannotOpen
        version > StriveDatabase.Schema.version -> Notice.Newer
        else -> null
    }
}

/** A picked file's bytes: the [rest] only when the header passes, so a film picked by mistake is not read into memory. */
internal fun readPicked(read: (Int) -> ByteArray, rest: () -> ByteArray): ByteArray {
    val head = read(HEADER)
    return if (refusal(head) == null) head + rest() else head
}

/** The app's schema for a file that must already be there. */
internal object BackupSchema : SqlSchema<QueryResult.Value<Unit>> by StriveDatabase.Schema {
    // Android deletes a corrupt file and creates an empty one in its place; that must fail, not pass as the backup.
    override fun create(driver: SqlDriver): QueryResult.Value<Unit> = error("a backup is never created")
}

/**
 * Ends a swap, also one that a kill or an error cut short: with a log in place the one set aside is kept, without one it goes back.
 * Must run before the database is opened, since opening a missing file creates an empty log. For the same reason a rename that fails
 * throws, and the next start tries again; a staged copy that cannot be deleted stops nothing.
 */
internal fun DatabaseFiles.settle() {
    if (exists(ASIDE)) rename(ASIDE, if (exists(DATABASE)) KEPT else DATABASE)
    dropCopy()
}

/**
 * Deletes the staged copy if it can. One left behind is never swapped in later: a swap needs a new answer about a new copy, and that is
 * written only after a [wipe] that worked.
 */
private fun DatabaseFiles.dropCopy() {
    try { wipe(STAGED) } catch (_: Exception) { }
}

/** What SQLite may keep beside a database file. */
internal val SIDECARS = listOf("-wal", "-shm", "-journal")

/** The first row's value of [sql], read by [value]. */
private fun <T> SqlDriver.first(sql: String, value: SqlCursor.() -> T): T =
    // executeQuery, not execute: a pragma that returns a row is refused by execute on Android.
    executeQuery(null, sql, { it.next(); QueryResult.Value(it.value()) }, 0).value

/**
 * Empties the write-ahead log into the database file; throws when another connection stops it. Without a write-ahead log the pragma does
 * nothing and answers 0, so this passes.
 */
internal fun SqlDriver.checkpoint() {
    check(first("PRAGMA wal_checkpoint(TRUNCATE)") { getLong(0) } == 0L) { "the write-ahead log is in use" }
}

/** Deletes [name] and what SQLite keeps beside it. */
internal fun DatabaseFiles.wipe(name: String) = (listOf("") + SIDECARS).forEach { delete(name + it) }
