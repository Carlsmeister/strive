package se.carlsmeister.strive.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import java.io.File
import java.io.FileOutputStream

/** [file] finds a database file by name and [driver] opens one: the phone's through a context, the JVM tests' in a temp folder. */
internal class AndroidDatabaseFiles(
    private val file: (String) -> File,
    private val driver: (String, SqlSchema<QueryResult.Value<Unit>>) -> SqlDriver,
) : DatabaseFiles {
    override fun open(name: String, schema: SqlSchema<QueryResult.Value<Unit>>) = driver(name, schema)

    override fun read(name: String) = file(name).takeIf { it.exists() }?.readBytes()

    override fun write(name: String, bytes: ByteArray) = FileOutputStream(file(name)).use {
        it.write(bytes)
        it.fd.sync()
    }

    override fun rename(from: String, to: String) = check(file(from).renameTo(file(to))) { "$from did not become $to" }

    // A write-ahead log left behind would be replayed into the next file of its name, so a failed delete must not pass.
    override fun delete(name: String) = check(file(name).delete() || !exists(name)) { "$name is still there" }

    override fun exists(name: String) = file(name).exists()
}
