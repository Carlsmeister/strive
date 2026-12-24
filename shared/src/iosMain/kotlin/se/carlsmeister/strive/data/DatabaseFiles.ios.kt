package se.carlsmeister.strive.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import co.touchlab.sqliter.DatabaseFileContext
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.F_FULLFSYNC
import platform.posix.O_RDONLY
import platform.posix.close
import platform.posix.fcntl
import platform.posix.fsync
import platform.posix.open
import platform.posix.remove

/** The files where the native driver keeps its databases. */
internal object IosDatabaseFiles : DatabaseFiles {
    private fun path(name: String) = DatabaseFileContext.databasePath(name, null)

    override fun open(name: String, schema: SqlSchema<QueryResult.Value<Unit>>): SqlDriver = NativeSqliteDriver(schema, name)

    override fun read(name: String) =
        if (exists(name)) checkNotNull(NSData.dataWithContentsOfFile(path(name))) { "$name cannot be read" }.toByteArray() else null

    override fun write(name: String, bytes: ByteArray) {
        check(bytes.data().writeToFile(path(name), atomically = true)) { "$name was not written" }
        val fd = open(path(name), O_RDONLY)
        check(fd != -1) { "$name cannot be opened" }
        try {
            // On iOS fsync alone may leave the bytes in the drive's own cache; some file systems refuse the full one.
            check(fcntl(fd, F_FULLFSYNC) != -1 || fsync(fd) == 0) { "$name is not on disk" }
        } finally {
            close(fd)
        }
    }

    override fun rename(from: String, to: String) =
        check(platform.posix.rename(path(from), path(to)) == 0) { "$from did not become $to" }

    // A write-ahead log left behind would be replayed into the next file of its name, so a failed delete must not pass.
    override fun delete(name: String) = check(remove(path(name)) == 0 || !exists(name)) { "$name is still there" }

    override fun exists(name: String) = NSFileManager.defaultManager.fileExistsAtPath(path(name))
}

/** An empty NSData has no bytes to point at. Not named `bytes()`: NSData's own `bytes()` would be called instead. */
@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray = bytes?.readBytes(length.toInt()) ?: ByteArray(0)

/** `addressOf(0)` fails on an empty array. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun ByteArray.data(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
