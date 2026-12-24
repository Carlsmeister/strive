package se.carlsmeister.strive

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import se.carlsmeister.strive.data.AndroidDatabaseFiles
import se.carlsmeister.strive.data.AppHost
import se.carlsmeister.strive.workout.appContext

private var host: AppHost? = null

/** One host per process, built on the main thread; activities come and go around it. A second one could settle files in the middle of a swap. */
fun appHost(context: Context): AppHost {
    val app = context.applicationContext
    appContext = app // for the toasts' screen-reader check
    return host ?: AppHost(AndroidDatabaseFiles(app::getDatabasePath) { name, schema -> AndroidSqliteDriver(schema, app, name) }).also { host = it }
}
