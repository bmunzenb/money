package com.munzenberger.money.data.sqlite

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.cash.sqldelight.logs.LogSqliteDriver
import com.munzenberger.money.data.api.MoneyRepositoryConnectionResult
import com.munzenberger.money.data.api.MoneyRepositoryConnector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Properties
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException

private val logger = Logger.getLogger(SqliteMoneyRepositoryConnector::class.java.name)

/**
 * Connects to the SQLite database at [url], running its database work in [context]. The repository it opens is
 * named [name], for display.
 */
sealed class SqliteMoneyRepositoryConnector(
    protected val name: String,
    protected val url: String,
    private val context: CoroutineContext,
) : MoneyRepositoryConnector {

    /** What connecting does to the database, for the failure log, e.g. "open". */
    protected abstract val action: String

    /** Builds a repository on [driver]. */
    internal abstract fun repository(driver: SqlDriver): SqliteMoneyRepository

    private fun openDriver(): SqlDriver =
        LogSqliteDriver(
            sqlDriver = JdbcSqliteDriver(
                url = url,
                properties = Properties().apply { put("foreign_keys", "true") },
            ),
            logger = {
                logger.log(Level.FINE, it)
            }
        )

    /** Opens a driver and builds a repository on it, closing the driver if that fails. */
    override suspend fun connect(): MoneyRepositoryConnectionResult = withContext(context) {
        var driver: SqlDriver? = null
        try {
            driver = openDriver()
            MoneyRepositoryConnectionResult.Success(repository(driver))
        } catch (e: CancellationException) {
            driver?.close()
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            logger.log(Level.WARNING, "Failed to $action database: $url", e)
            driver?.close()
            MoneyRepositoryConnectionResult.Failure(e)
        }
    }

    /** Creates the schema on [driver] and builds a repository on it. */
    internal fun createRepository(driver: SqlDriver): SqliteMoneyRepository {
        val database = createMoneyDatabase(driver)
        // In one transaction, so a failure partway through doesn't leave a partial schema behind.
        database.transaction { MoneyDatabase.Schema.create(driver) }
        logger.info("Created database: $url")
        return SqliteMoneyRepository(name, url, driver, database)
    }

    protected companion object {
        fun fileUrl(file: File): String = "jdbc:sqlite:${file.absolutePath}"
    }
}

/** Connects to the existing database in [file], naming it after the file, without its extension. */
class ExistingFileSqliteMoneyRepositoryConnector(
    file: File,
    context: CoroutineContext = Dispatchers.IO,
) : SqliteMoneyRepositoryConnector(file.nameWithoutExtension, fileUrl(file), context) {

    override val action = "open"

    override fun repository(driver: SqlDriver): SqliteMoneyRepository {
        val repository = SqliteMoneyRepository(name, url, driver)
        logger.info("Opened database: $url")
        return repository
    }
}

/** Connects to a new database in [file], creating its schema, and names it after the file, without its extension. */
class NewFileSqliteMoneyRepositoryConnector(
    file: File,
    context: CoroutineContext = Dispatchers.IO,
) : SqliteMoneyRepositoryConnector(file.nameWithoutExtension, fileUrl(file), context) {

    override val action = "create"

    override fun repository(driver: SqlDriver): SqliteMoneyRepository = createRepository(driver)
}

/** Connects to a new, empty in-memory database named [name], which is discarded when it's closed. */
class InMemorySqliteMoneyRepositoryConnector(
    name: String,
    context: CoroutineContext = Dispatchers.IO,
) : SqliteMoneyRepositoryConnector(name, JdbcSqliteDriver.IN_MEMORY, context) {

    override val action = "create"

    override fun repository(driver: SqlDriver): SqliteMoneyRepository = createRepository(driver)
}
