package se.carlsmeister.strive.data

import app.cash.sqldelight.db.AfterVersion
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import se.carlsmeister.strive.db.StriveDatabase
import se.carlsmeister.strive.export.striveJson
import se.carlsmeister.strive.fixture.SampleData
import se.carlsmeister.strive.fixture.exerciseSeed
import se.carlsmeister.strive.workout.wallClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Clock

internal fun wipeAll() =
    listOf(DATABASE, STAGED, KEPT, ASIDE, "old.db", "missing.db", "foreign.db").forEach { testFiles().wipe(it) }

internal suspend fun AppHost.bytes(): ByteArray {
    lateinit var b: ByteArray
    backup { b = it }
    return b
}

internal suspend fun AppHost.restore(bytes: ByteArray) {
    pick(bytes)
    assertEquals(Question.Restore, asking)
    confirm()
    assertNull(graph)
    swap()
}

internal suspend fun AppHost.undone() {
    undo()
    assertEquals(Question.Undo, asking)
    confirm()
    assertNull(graph)
    swap()
}

/** Stops the graph's timers and waits for the writes they began, so the database can close. */
internal suspend fun AppGraph.stop() {
    close()
    scope.coroutineContext.job.join()
}

/** Closes the database, as the app being closed does. */
internal suspend fun AppHost.shut() {
    graph?.alone { it.close() }
}

/** The bytes of the database [fill] makes in "old.db". */
private suspend fun fileOf(fill: suspend (SqlDriver) -> Unit): ByteArray {
    val files = testFiles()
    val driver = files.open("old.db", StriveDatabase.Schema)
    fill(driver)
    driver.checkpoint()
    driver.close()
    return files.read("old.db")!!.also { files.wipe("old.db") }
}

/** A log told apart by one setting, `log`, as a backup's bytes. */
internal suspend fun logOf(name: String): ByteArray = fileOf { SqlSettings(StriveDatabase(it)).put("log", name) }

internal suspend fun AppHost.log() = graph!!.settings.get("log").first()

private fun StriveDatabase.benchPress(muscle: String = "chest", type: String = "weight_reps") =
    exerciseQueries.insertSeed("Bench Press BB", "", muscle, "", "Horisontell press", "Skivstång", type, false, 2.5, 20.0, "strength", "", "", "", "")

/**
 * A version-5 file, by [downgradeTo], with today's exercises stored as seed 2, one finished workout, "Old", on Bench Press BB, and that
 * exercise's step and Squat BB's bar changed as the settings sheet did before version 10.
 */
internal suspend fun olderLog(): ByteArray = fileOf { driver ->
    val database = StriveDatabase(driver)
    val exercises = SqlExercises(database)
    seedExercises(exerciseSeed(), 2, exercises, SqlSettings(database))
    driver.execute(null, "UPDATE exercise SET step = 1.25, edited = 1 WHERE name = 'Bench Press BB'", 0)
    driver.execute(null, "UPDATE exercise SET bar = NULL, edited = 1 WHERE name = 'Squat BB'", 0)
    val sessions = SqlSessions(database)
    val id = sessions.start("Old", 0)
    sessions.add(id, listOf(exercises.all().first().first { it.name == "Bench Press BB" }.id))
    val set = sessions.workout(id).first()!!.exercises.single().sets.single()
    sessions.saveSet(set.copy(weight = 80.0, reps = 8, done = true))
    sessions.finish(id, Finish.WithoutThem, 1)
    driver.downgradeTo(5)
}

/**
 * What a person has in the app: the open workout, the finished ones, the templates, every exercise with its note and mark, and the
 * settings: the unit, plates and bars.
 */
internal suspend fun AppGraph.all() = listOf(sessions.open().first(), sessions.history().first(), templates.all().first(),
    exercises.all().first(), settings.get(UNIT_KEY).first(), settings.plates(WeightUnit.Lb).first(), settings.bars(WeightUnit.Lb).first())

internal suspend fun AppHost.all() = graph!!.all()

/** Puts the sample data and three settings in the app. */
internal suspend fun AppHost.fill() {
    val graph = graph!!
    SampleData.load(graph)
    graph.settings.put(UNIT_KEY, "lb")
    graph.settings.put(WeightUnit.Lb.platesKey, "45,25")
    graph.settings.put(WeightUnit.Lb.barsKey, "33")
}

/** The file with another schema version: SQLite keeps it big-endian at offset 60. */
private fun ByteArray.version(v: Int) = copyOf().also { it[60] = 0; it[61] = 0; it[62] = 0; it[63] = v.toByte() }

/** Another app's database, at [version]: one table, `note`. */
private fun foreign(version: Long): ByteArray {
    val files = testFiles()
    files.wipe("foreign.db")
    val driver = files.open("foreign.db", object : SqlSchema<QueryResult.Value<Unit>> {
        override val version = version
        override fun create(driver: SqlDriver): QueryResult.Value<Unit> {
            driver.execute(null, "CREATE TABLE note (text TEXT)", 0)
            return QueryResult.Unit
        }
        override fun migrate(driver: SqlDriver, oldVersion: Long, newVersion: Long, vararg callbacks: AfterVersion) = QueryResult.Unit
    })
    driver.execute(null, "INSERT INTO note VALUES ('milk')", 0) // a driver may open lazily
    driver.checkpoint()
    driver.close()
    return files.read("foreign.db")!!
}

/** [testFiles] whose [STAGED] cannot be deleted from the first write until they are [freed]. */
private class StuckFiles(private val files: DatabaseFiles = testFiles()) : DatabaseFiles by files {
    var freed = false
    private var written = false
    override fun write(name: String, bytes: ByteArray) {
        files.write(name, bytes)
        written = true
    }
    override fun delete(name: String) = if (name == STAGED && written && !freed) error("$name is stuck") else files.delete(name)
}

class RestoreTest {
    private val files = testFiles()

    @BeforeTest
    fun clean() = wipeAll()

    @AfterTest
    fun release() {
        wallClock = Clock.System
        wipeAll()
    }

    /** Picks [bytes] and checks that the app says [notice] and is otherwise as it was. */
    private suspend fun AppHost.refuses(bytes: ByteArray?, notice: Notice) {
        val graph = graph
        val before = all()
        pick(bytes)
        assertEquals(notice, this.notice)
        assertNull(asking)
        assertSame(graph, this.graph)
        assertEquals(before, all())
        assertNull(files.read(STAGED))
    }

    @Test
    fun everythingIsThereAfterARestoreInAFreshInstall() = runTest {
        val host = AppHost(files)
        host.fill()
        val before = host.all()
        val bytes = host.bytes()
        host.shut()
        files.wipe(DATABASE)

        val fresh = AppHost(files)
        assertTrue(fresh.graph!!.sessions.history().first().isEmpty())
        fresh.restore(bytes)
        assertEquals(before, fresh.all())
        assertEquals(Notice.Restored, fresh.notice)
        assertNull(fresh.asking)
        assertNull(files.read(STAGED))
        fresh.shut()
    }

    @Test
    fun anOlderBackupIsMigrated() = runTest {
        val host = AppHost(files)
        host.pick(olderLog())
        assertEquals(Question.Restore, host.asking)
        val version = files.read(STAGED)!!.copyOfRange(60, 64)
        assertEquals(listOf(0, 0, 0, StriveDatabase.Schema.version.toInt()), version.map { it.toInt() })
        host.confirm()
        host.swap()
        val graph = host.graph!!
        assertEquals(listOf("Old"), graph.sessions.history().first().map { it.name })
        assertTrue(graph.exercises.all().first().all { it.unit == null })
        // The seed the app takes as it shows the restored log.
        seedExercises(exerciseSeed(), EXERCISE_SEED, graph.exercises as SqlExercises, graph.settings)
        val rows = graph.alone { StriveDatabase(it).exerciseQueries.library().executeAsList() }
        fun settings(name: String) = rows.first { it.name == name }.run { listOf(step, bar, own_step, own_bar, edited) }
        assertEquals(listOf<Any?>(1.25, 20.0, true, false, false), settings("Bench Press BB"))
        assertEquals(listOf<Any?>(2.5, null, false, true, false), settings("Squat BB"))
        host.shut()
    }

    @Test
    fun aVersionNineBackupReadsAndExportsTheSame() = runTest {
        suspend fun AppGraph.exported() = striveJson(sessions.history().first(), WeightUnit.Kg, TimeZone.of("Europe/Stockholm"))
        lateinit var before: Pair<List<Any?>, String>
        val backup = fileOf { driver ->
            val graph = AppGraph(driver)
            SampleData.load(graph)
            val bench = graph.exercises.all().first().first { it.name == "Bench Press BB" }.id
            graph.exercises.setSettings(bench, 1.25, null, WeightUnit.Lb)
            graph.settings.put(SEED_VERSION, "4")
            before = graph.all() to graph.exported()
            graph.stop()
            driver.execute(null, "UPDATE exercise SET edited = 1 WHERE id = $bench", 0)
            driver.downgradeTo(9)
        }
        val host = AppHost(files)
        suspend fun seedUp() = host.graph!!.let { seedExercises(exerciseSeed(), EXERCISE_SEED, it.exercises as SqlExercises, it.settings) }
        seedUp() // the log on the phone has taken the seed already
        host.restore(backup)
        val graph = host.graph!!
        assertEquals(before, graph.all() to graph.exported())
        // The seed the app takes as it shows the restored log.
        seedUp()
        assertEquals(before, graph.all() to graph.exported())
        assertEquals(0L, graph.alone { d ->
            d.executeQuery(null, "SELECT SUM(edited) FROM exercise", { it.next(); QueryResult.Value(it.getLong(0)) }, 0).value
        })
        host.shut()
    }

    @Test
    fun aFileThatIsNotStrivesIsRefusedAndNothingChanges() = runTest {
        val host = AppHost(files)
        host.fill()
        listOf(ByteArray(0), "not a database".encodeToByteArray(), ByteArray(4096), foreign(1).version(0), foreign(1),
            foreign(StriveDatabase.Schema.version)).forEach { host.refuses(it, Notice.CannotOpen) }
        host.shut()
    }

    @Test
    fun aNewerBackupIsRefusedAndNothingChanges() = runTest {
        val host = AppHost(files)
        host.fill()
        host.refuses(host.bytes().version(StriveDatabase.Schema.version.toInt() + 1), Notice.Newer)
        host.refuses(foreign(StriveDatabase.Schema.version + 1), Notice.Newer)
        host.shut()
    }

    /** [bytes] is a Strive file of this version that the app cannot read: it is refused, and the current and the kept log stay as they are. */
    private suspend fun refusesUnreadable(bytes: ByteArray) {
        val host = AppHost(files)
        host.fill()
        host.restore(logOf("now"))
        val kept = files.read(KEPT)
        host.refuses(bytes, Notice.CannotOpen)
        assertEquals("now", host.log())
        assertTrue(host.kept)
        assertContentEquals(kept, files.read(KEPT))
        host.shut()
    }

    @Test
    fun aFileWithoutAColumnTheAppReadsIsRefused() = runTest {
        refusesUnreadable(fileOf { it.execute(null, "ALTER TABLE session DROP COLUMN rpe", 0) })
    }

    @Test
    fun aFileWhoseTemplatesCannotBeReadIsRefused() = runTest {
        refusesUnreadable(fileOf { it.execute(null, "DROP TABLE template_set", 0) })
    }

    @Test
    fun aFileWithoutTheDeletedSeedTableIsRefused() = runTest {
        refusesUnreadable(fileOf { it.execute(null, "DROP TABLE deleted_seed", 0) })
    }

    @Test
    fun aFileWithoutTheDeletedSeedNamesIsRefused() = runTest {
        refusesUnreadable(fileOf { it.execute(null, "ALTER TABLE deleted_seed RENAME COLUMN name TO other", 0) })
    }

    @Test
    fun aFileWithAnUnknownMuscleIsRefused() = runTest {
        refusesUnreadable(fileOf { StriveDatabase(it).benchPress(muscle = "neck") })
    }

    @Test
    fun anArchivedExerciseWithAnUnknownMuscleIsRefused() = runTest {
        refusesUnreadable(fileOf {
            StriveDatabase(it).benchPress(muscle = "neck")
            it.execute(null, "UPDATE exercise SET archived = 1", 0)
        })
    }

    @Test
    fun aFileWithAnUnknownExerciseTypeIsRefused() = runTest {
        refusesUnreadable(fileOf { StriveDatabase(it).benchPress(type = "laps") })
    }

    @Test
    fun aBackupCutShortIsRefused() = runTest {
        val host = AppHost(files)
        host.fill()
        val bytes = host.bytes()
        host.refuses(bytes.copyOf(bytes.size / 2), Notice.CannotOpen)
        host.shut()
    }

    @Test
    fun aBackupIsNeverCreatedEmpty() {
        fun settings(driver: SqlDriver) =
            driver.executeQuery(null, "SELECT count(*) FROM setting", { it.next(); QueryResult.Value(it.getLong(0)) }, 0).value
        assertFails { settings(files.open("missing.db", BackupSchema)) }
        files.wipe("missing.db")
        val made = files.open("missing.db", StriveDatabase.Schema)
        assertEquals(0L, settings(made))
        made.close()
        assertEquals(StriveDatabase.Schema.version, BackupSchema.version)
    }

    @Test
    fun cancelKeepsTheLogAndDeletesTheCopy() = runTest {
        val host = AppHost(files)
        val graph = assertNotNull(host.graph)
        host.pick(logOf("new"))
        assertEquals(Question.Restore, host.asking)
        host.cancel()
        assertNull(host.asking)
        assertSame(graph, host.graph)
        assertNull(files.read(STAGED))
        host.swap()
        assertSame(graph, host.graph)
        host.shut()
    }

    @Test
    fun aFileThatCannotBeReadChangesNothing() = runTest {
        val host = AppHost(files)
        host.refuses(null, Notice.RestoreFailed)
        host.shut()
    }

    @Test
    fun aRefusedCopyThatCannotBeDeletedIsNeverAskedAbout() = runTest {
        val stuck = StuckFiles()
        val host = AppHost(stuck)
        val graph = host.graph
        host.pick(foreign(1))
        assertEquals(Notice.CannotOpen, host.notice)
        assertNotNull(files.read(STAGED))
        assertNull(host.asking)
        host.pick(logOf("new")) // the old copy is still in the way
        assertEquals(Notice.RestoreFailed, host.notice)
        assertNull(host.asking)
        host.confirm()
        host.swap()
        assertSame(graph, host.graph)

        stuck.freed = true
        host.restore(logOf("new"))
        assertEquals("new", host.log())
        host.shut()
    }

    @Test
    fun aCancelledCopyThatCannotBeDeletedIsNotSwappedIn() = runTest {
        val stuck = StuckFiles()
        val host = AppHost(stuck)
        val graph = host.graph
        host.pick(logOf("new"))
        host.cancel()
        assertNull(host.asking)
        host.confirm()
        host.swap()
        assertSame(graph, host.graph)

        stuck.freed = true
        host.restore(logOf("newer"))
        assertEquals("newer", host.log())
        host.shut()
    }

    @Test
    fun anOldCopyThatCannotBeDeletedDoesNotStopTheAppFromStarting() = runTest {
        files.write(DATABASE, logOf("now"))
        val stuck = StuckFiles()
        stuck.write(STAGED, logOf("new"))
        val host = AppHost(stuck)
        assertEquals("now", host.log())
        assertNotNull(files.read(STAGED))
        host.shut()
    }

    @Test
    fun aSwapThatFailsWithACopyThatCannotBeDeletedOpensTheOldLog() = runTest {
        files.write(DATABASE, logOf("now"))
        val stuck = StuckFiles()
        val host = AppHost(object : DatabaseFiles by stuck {
            override fun rename(from: String, to: String) = error("disk")
        })
        host.restore(logOf("new"))
        assertEquals(Notice.RestoreFailed, host.notice)
        assertEquals("now", host.log())
        host.shut()
    }
}
