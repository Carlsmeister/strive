package se.carlsmeister.strive.data

import se.carlsmeister.strive.db.StriveDatabase
import app.cash.sqldelight.db.AfterVersion
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The app's schema plus a test-only next version that adds a column, the way a real `.sqm` would. */
private object SchemaNext : SqlSchema<QueryResult.Value<Unit>> {
    override val version = StriveDatabase.Schema.version + 1
    override fun create(driver: SqlDriver) = StriveDatabase.Schema.create(driver)
    override fun migrate(driver: SqlDriver, oldVersion: Long, newVersion: Long, vararg callbacks: AfterVersion): QueryResult.Value<Unit> {
        driver.execute(null, "ALTER TABLE setting ADD COLUMN note TEXT", 0)
        return QueryResult.Unit
    }
}

class MigrationTest {
    private val name = "migration-test.db"

    @BeforeTest
    @AfterTest
    fun clean() = deleteFileDatabase(name)

    @Test
    fun dataSurvivesOpeningWithTheNextVersion() = runTest {
        val current = fileDriver(name, StriveDatabase.Schema)
        SqlSettings(StriveDatabase(current)).put("unit", "kg")
        current.close()

        // Opening with a newer schema is what runs the migration, on the phone as here.
        val next = fileDriver(name, SchemaNext)
        try {
            assertEquals("kg", SqlSettings(StriveDatabase(next)).get("unit").first())
            assertEquals(SchemaNext.version, next.executeQuery(null, "PRAGMA user_version", { it.next(); QueryResult.Value(it.getLong(0)) }, 0).value)
        } finally {
            next.close()
        }
    }

    @Test
    fun migrationLeavesUnitNull() = runTest {
        // A version-5 file, by downgradeTo. Created with today's schema alone, no migration would run.
        val old = fileDriver(name, StriveDatabase.Schema)
        StriveDatabase(old).exerciseQueries.insertSeed("Bench Press BB", "", "chest", "", "Horisontell press", "Skivstång", "weight_reps",
            false, 2.5, 20.0, "strength", "", "", "", "")
        old.downgradeTo(5)
        old.close()

        val migrated = fileDriver(name, StriveDatabase.Schema)
        try {
            val bench = SqlExercises(StriveDatabase(migrated)).all().first().single()
            assertNull(bench.unit)
            assertEquals(2.5 to 20.0, bench.step to bench.bar)
        } finally {
            migrated.close()
        }
    }

    @Test
    fun migrationLeavesTheActualRestNull() = runTest {
        // A version-6 file, by downgradeTo.
        val old = fileDriver(name, StriveDatabase.Schema)
        val database = StriveDatabase(old)
        database.exerciseQueries.insertSeed("Bench Press BB", "", "chest", "", "Horisontell press", "Skivstång", "weight_reps",
            false, 2.5, 20.0, "strength", "", "", "", "")
        val sessions = SqlSessions(database)
        sessions.add(sessions.start("Pass", 0), listOf(SqlExercises(database).all().first().single().id))
        val set = sessions.open().first()!!.exercises.single().sets.single().copy(weight = 80.0, reps = 8, rest = 90, done = true)
        sessions.saveSet(set)
        old.downgradeTo(6)
        old.close()

        val migrated = fileDriver(name, StriveDatabase.Schema)
        try {
            assertEquals(set, SqlSessions(StriveDatabase(migrated)).open().first()!!.exercises.single().sets.single())
            assertNull(migrated.executeQuery(null, "SELECT actual_rest_seconds FROM workout_set", { it.next(); QueryResult.Value(it.getLong(0)) }, 0).value)
        } finally {
            migrated.close()
        }
    }

    /** The library, the history and the open workout. */
    private suspend fun StriveDatabase.log() = SqlSessions(this).let { sessions ->
        SqlExercises(this).all().first() to (sessions.history().first() to sessions.open().first())
    }

    @Test
    fun theLogSurvivesTheMigrationToOwnExercises() = runTest {
        val old = fileDriver(name, StriveDatabase.Schema)
        val database = StriveDatabase(old)
        listOf("Bench Press BB" to "chest", "Squat BB" to "quads").forEach { (name, muscle) ->
            database.exerciseQueries.insertSeed(name, "", muscle, "", "", "Skivstång", "weight_reps", false, 2.5, 20.0, "strength",
                "", "", "", "")
        }
        val exercises = SqlExercises(database)
        val sessions = SqlSessions(database)
        val bench = exercises.all().first().first { it.name == "Bench Press BB" }.id
        exercises.setMark(bench, Mark.Yes)
        exercises.setNote(bench, "Arch, feet planted.")
        exercises.setSettings(bench, 1.25, 15.0, WeightUnit.Kg)
        val done = sessions.start("Done", 0)
        sessions.add(done, listOf(bench))
        val set = sessions.workout(done).first()!!.exercises.single().sets.single()
        sessions.saveSet(set.copy(weight = 80.0, reps = 8, rir = 2, rest = 90, done = true))
        sessions.finish(done, Finish.WithoutThem, 1)
        sessions.add(sessions.start("Open", 2), listOf(bench))
        val before = database.log()
        old.downgradeTo(7)
        old.close()

        val migrated = fileDriver(name, StriveDatabase.Schema)
        try {
            val after = StriveDatabase(migrated).log()
            val seedNames = StriveDatabase(migrated).exerciseQueries.seedNames().executeAsList()
            assertEquals(before, after)
            assertEquals(listOf("Bench Press BB", "Squat BB"), seedNames.sorted())
        } finally {
            migrated.close()
        }
    }

    @Test
    fun theLogSurvivesTheMigrationToTemplates() = runTest {
        fun SqlDriver.numbers(sql: String) = executeQuery(null, sql, {
            val out = mutableListOf<Long?>()
            while (it.next().value) out += it.getLong(0)
            QueryResult.Value(out.toList())
        }, 0).value
        val rests = "SELECT actual_rest_seconds FROM workout_set ORDER BY id"

        val old = fileDriver(name, StriveDatabase.Schema)
        val database = StriveDatabase(old)
        listOf("Bench Press BB" to "chest", "Squat BB" to "quads").forEach { (name, muscle) ->
            database.exerciseQueries.insertSeed(name, "", muscle, "", "", "Skivstång", "weight_reps", false, 2.5, 20.0, "strength",
                "", "", "", "")
        }
        val sessions = SqlSessions(database)
        val (bench, squat) = SqlExercises(database).all().first().sortedBy { it.name }.map { it.id }
        val done = sessions.start("Done", 0)
        sessions.add(done, listOf(bench, squat), superset = true)
        sessions.add(done, listOf(squat))
        val (first, second, skipped) = sessions.workout(done).first()!!.exercises
        sessions.addSet(first.id)
        val (warmup, work) = sessions.workout(done).first()!!.exercises.first().sets
        sessions.saveSet(warmup.copy(weight = 40.0, reps = 10, rest = 60, done = true))
        sessions.setKind(warmup.id, SetKind.Warmup)
        sessions.saveSet(work.copy(weight = 80.0, reps = 8, rir = 2, rest = 90, done = true))
        sessions.setActualRest(work.id, 95)
        sessions.saveSet(second.sets.single().copy(weight = 100.0, reps = 5, done = true))
        sessions.skip(skipped.id, true)
        sessions.setExerciseNote(first.id, "Felt strong")
        sessions.setNote(done, "Good one")
        sessions.setRpe(done, 7)
        sessions.finish(done, Finish.WithoutThem, 1)
        val open = sessions.start("Open", 2)
        sessions.add(open, listOf(bench))
        val logged = sessions.workout(open).first()!!.exercises.single()
        sessions.saveSet(logged.sets.single().copy(weight = 82.5, reps = 8, done = true))
        sessions.addSet(logged.id)
        val before = database.log()
        val restsBefore = old.numbers(rests)
        old.downgradeTo(8)
        old.close()

        val migrated = fileDriver(name, StriveDatabase.Schema)
        try {
            assertEquals(before, StriveDatabase(migrated).log())
            assertEquals(listOf<Long?>(null, null, 95, null, null), restsBefore)
            assertEquals(restsBefore, migrated.numbers(rests))
            assertEquals(listOf<Long?>(0), migrated.numbers("SELECT COUNT(*) FROM template"))
        } finally {
            migrated.close()
        }
    }
}
