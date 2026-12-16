package com.munzenberger.money.data.sqlite

import app.cash.sqldelight.db.SqlDriver
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.account.AccountRepository
import com.munzenberger.money.data.api.account.AccountTypeRepository
import com.munzenberger.money.data.api.account.AccountWriter
import com.munzenberger.money.data.api.account.StatementRepository
import com.munzenberger.money.data.api.account.StatementWriter
import com.munzenberger.money.data.api.bank.BankRepository
import com.munzenberger.money.data.api.bank.BankWriter
import com.munzenberger.money.data.api.category.CategoryRepository
import com.munzenberger.money.data.api.category.CategoryTypeRepository
import com.munzenberger.money.data.api.category.CategoryWriter
import com.munzenberger.money.data.api.payee.PayeeRepository
import com.munzenberger.money.data.api.payee.PayeeWriter
import com.munzenberger.money.data.api.reconcile.ReconciliationRepository
import com.munzenberger.money.data.api.register.RegisterRepository
import com.munzenberger.money.data.api.transaction.CategoryEntryRepository
import com.munzenberger.money.data.api.transaction.CategoryEntryWriter
import com.munzenberger.money.data.api.transaction.TransactionRepository
import com.munzenberger.money.data.api.transaction.TransactionStatusRepository
import com.munzenberger.money.data.api.transaction.TransactionWriter
import com.munzenberger.money.data.api.transaction.TransferEntryRepository
import com.munzenberger.money.data.api.transaction.TransferEntryWriter
import com.munzenberger.money.data.sqlite.account.SqliteAccountTypeRepository
import com.munzenberger.money.data.sqlite.category.SqliteCategoryTypeRepository
import com.munzenberger.money.data.sqlite.reconcile.SqliteReconciliationRepository
import com.munzenberger.money.data.sqlite.register.SqliteRegisterRepository
import com.munzenberger.money.data.sqlite.transaction.SqliteTransactionStatusRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.logging.Logger
import kotlin.coroutines.CoroutineContext

private val logger = Logger.getLogger(SqliteMoneyRepository::class.java.name)

internal class SqliteMoneyRepository private constructor(
    override val name: String,
    private val url: String,
    private val driver: SqlDriver,
    private val database: MoneyDatabase,
    private val context: CoroutineContext,
    tables: SqliteTableRepositories,
) : MoneyRepository,
    AccountRepository by tables.accounts,
    AccountTypeRepository by SqliteAccountTypeRepository(database, context),
    StatementRepository by tables.statements,
    BankRepository by tables.banks,
    CategoryRepository by tables.categories,
    CategoryTypeRepository by SqliteCategoryTypeRepository(database, context),
    PayeeRepository by tables.payees,
    CategoryEntryRepository by tables.categoryEntries,
    TransactionRepository by tables.transactions,
    TransactionStatusRepository by SqliteTransactionStatusRepository(database, context),
    TransferEntryRepository by tables.transferEntries,
    RegisterRepository by SqliteRegisterRepository(database, context),
    ReconciliationRepository by SqliteReconciliationRepository(database, context)
{
    constructor(
        name: String,
        url: String,
        driver: SqlDriver,
        database: MoneyDatabase = createMoneyDatabase(driver),
        context: CoroutineContext = Dispatchers.IO,
    ) : this(name, url, driver, database, context, SqliteTableRepositories(database, context))

    private val writer: MoneyWriter = object : MoneyWriter,
        AccountWriter by tables.accounts,
        StatementWriter by tables.statements,
        BankWriter by tables.banks,
        CategoryWriter by tables.categories,
        PayeeWriter by tables.payees,
        CategoryEntryWriter by tables.categoryEntries,
        TransactionWriter by tables.transactions,
        TransferEntryWriter by tables.transferEntries {}

    override suspend fun <R> transaction(block: MoneyWriter.() -> R): R =
        withContext(context) {
            database.transactionWithResult { writer.block() }
        }

    override fun close() {
        logger.info("Closing database: $url")
        driver.close()
    }
}
