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

    @Test
    fun theLogSurvivesTheMigrationToOwnExercises() = runTest {
        suspend fun StriveDatabase.log() = SqlSessions(this).let { sessions ->
            SqlExercises(this).all().first() to (sessions.history().first() to sessions.open().first())
        }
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
}
