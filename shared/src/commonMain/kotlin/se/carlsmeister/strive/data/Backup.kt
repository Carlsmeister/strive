package se.carlsmeister.strive.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import kotlinx.coroutines.CancellationException
import se.carlsmeister.strive.db.StriveDatabase

/** The files in the app's database folder, by name, and the driver that opens one. */
internal interface DatabaseFiles {
    /** Opens [name] with the app's driver: created, or migrated up to [schema]'s version. */
    fun open(name: String, schema: SqlSchema<QueryResult.Value<Unit>>): SqlDriver

    /** The file's bytes, or null when there is none. */
    fun read(name: String): ByteArray?

    fun write(name: String, bytes: ByteArray)

    /** Puts [from] in [to]'s place in one step; throws when it cannot. */
    fun rename(from: String, to: String)

    /** Deletes [name] if it is there. */
    fun delete(name: String)

    fun exists(name: String): Boolean
}

/** What the app tells the user about a backup, a restore or an undo. */
internal enum class Notice { BackupFailed, CannotOpen, Newer, Restored, RestoreFailed, Undone, UndoFailed }

/** Holds the open [AppGraph] and makes the backup from its database file. */
class AppHost internal constructor(private val files: DatabaseFiles) {
    internal var graph by mutableStateOf<AppGraph?>(AppGraph(files.open(DATABASE, StriveDatabase.Schema)))
        private set
    internal var notice by mutableStateOf<Notice?>(null)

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
}

/** What SQLite may keep beside a database file. */
internal val SIDECARS = listOf("-wal", "-shm", "-journal")

/**
 * Empties the write-ahead log into the database file; throws when another connection stops it. Without a write-ahead log the pragma does
 * nothing and answers 0, so this passes.
 */
internal fun SqlDriver.checkpoint() {
    // executeQuery, not execute: the pragma returns a row, which execute refuses on Android.
    val busy = executeQuery(null, "PRAGMA wal_checkpoint(TRUNCATE)", { it.next(); QueryResult.Value(it.getLong(0)) }, 0).value
    check(busy == 0L) { "the write-ahead log is in use" }
}

/** Deletes [name] and what SQLite keeps beside it. */
internal fun DatabaseFiles.wipe(name: String) = (listOf("") + SIDECARS).forEach { delete(name + it) }
