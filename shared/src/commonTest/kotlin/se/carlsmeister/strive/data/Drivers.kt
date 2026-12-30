package se.carlsmeister.strive.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema

/** A fresh in-memory database with schema version 1. */
internal expect fun memoryDriver(): SqlDriver

/** A database file opened the way the app opens it: created, or migrated up to [schema]'s version. */
internal expect fun fileDriver(name: String, schema: SqlSchema<QueryResult.Value<Unit>>): SqlDriver

internal expect fun deleteFileDatabase(name: String)

/** The folder [fileDriver] opens its databases in. */
internal expect fun testFiles(): DatabaseFiles

/** Turns a file with today's schema into one of [version], 5 to 9, by taking away what later migrations add, so that they run on it. */
internal fun SqlDriver.downgradeTo(version: Int) {
    listOf("own_step", "own_bar").forEach { execute(null, "ALTER TABLE exercise DROP COLUMN $it", 0) }
    if (version < 9) {
        listOf("template_set", "template_exercise", "template").forEach { execute(null, "DROP TABLE $it", 0) }
        execute(null, "ALTER TABLE session DROP COLUMN template_id", 0)
        execute(null, "ALTER TABLE session_exercise DROP COLUMN cue", 0)
        listOf("reps_min", "reps_max", "rir_min", "rir_max").forEach { execute(null, "ALTER TABLE workout_set DROP COLUMN $it", 0) }
    }
    if (version < 8) {
        execute(null, "DROP TABLE deleted_seed", 0)
        execute(null, "ALTER TABLE exercise DROP COLUMN alternative_id", 0)
        execute(null, "ALTER TABLE exercise DROP COLUMN seed_name", 0)
    }
    if (version < 7) execute(null, "ALTER TABLE workout_set DROP COLUMN actual_rest_seconds", 0)
    if (version < 6) execute(null, "ALTER TABLE exercise DROP COLUMN unit", 0)
    execute(null, "PRAGMA user_version = $version", 0)
}
