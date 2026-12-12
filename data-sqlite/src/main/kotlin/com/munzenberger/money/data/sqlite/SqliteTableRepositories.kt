package com.munzenberger.money.data.sqlite

import com.munzenberger.money.data.sqlite.account.SqliteAccountRepository
import com.munzenberger.money.data.sqlite.account.SqliteStatementRepository
import com.munzenberger.money.data.sqlite.bank.SqliteBankRepository
import com.munzenberger.money.data.sqlite.category.SqliteCategoryRepository
import com.munzenberger.money.data.sqlite.payee.SqlitePayeeRepository
import com.munzenberger.money.data.sqlite.transaction.SqliteCategoryEntryRepository
import com.munzenberger.money.data.sqlite.transaction.SqliteTransactionRepository
import com.munzenberger.money.data.sqlite.transaction.SqliteTransferEntryRepository
import kotlin.coroutines.CoroutineContext

/** The repositories that both read and write, shared by [SqliteMoneyRepository]'s reads and its writer. */
internal class SqliteTableRepositories(database: MoneyDatabase, context: CoroutineContext) {
    val accounts = SqliteAccountRepository(database, context)
    val statements = SqliteStatementRepository(database, context)
    val banks = SqliteBankRepository(database, context)
    val categories = SqliteCategoryRepository(database, context)
    val payees = SqlitePayeeRepository(database, context)
    val categoryEntries = SqliteCategoryEntryRepository(database, context)
    val transactions = SqliteTransactionRepository(database, context)
    val transferEntries = SqliteTransferEntryRepository(database, context)
}
