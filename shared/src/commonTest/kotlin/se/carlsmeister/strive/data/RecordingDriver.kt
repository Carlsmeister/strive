package se.carlsmeister.strive.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** [driver], keeping the SQL of every query it runs. */
internal class RecordingDriver(private val driver: SqlDriver) : SqlDriver by driver {
    // Atomic updates: the flows query on another thread than the test's.
    private val recorded = MutableStateFlow(emptyList<String>())
    val queries get() = recorded.value

    fun clear() { recorded.value = emptyList() }

    override fun <R> executeQuery(
        identifier: Int?, sql: String, mapper: (SqlCursor) -> QueryResult<R>, parameters: Int, binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<R> {
        recorded.update { it + sql }
        return driver.executeQuery(identifier, sql, mapper, parameters, binders)
    }
}
