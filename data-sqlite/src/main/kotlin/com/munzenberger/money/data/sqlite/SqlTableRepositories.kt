package com.munzenberger.money.data.sqlite

import com.munzenberger.money.data.sqlite.account.SqlAccountRepository
import com.munzenberger.money.data.sqlite.account.SqlStatementRepository
import com.munzenberger.money.data.sqlite.bank.SqlBankRepository
import com.munzenberger.money.data.sqlite.category.SqlCategoryRepository
import com.munzenberger.money.data.sqlite.payee.SqlPayeeRepository
import com.munzenberger.money.data.sqlite.transaction.SqlCategoryEntryRepository
import com.munzenberger.money.data.sqlite.transaction.SqlTransactionRepository
import com.munzenberger.money.data.sqlite.transaction.SqlTransferEntryRepository
import kotlin.coroutines.CoroutineContext

/** The repositories that both read and write, shared by [SqlMoneyRepository]'s reads and its writer. */
internal class SqlTableRepositories(database: MoneyDatabase, context: CoroutineContext) {
    val accounts = SqlAccountRepository(database, context)
    val statements = SqlStatementRepository(database, context)
    val banks = SqlBankRepository(database, context)
    val categories = SqlCategoryRepository(database, context)
    val payees = SqlPayeeRepository(database, context)
    val categoryEntries = SqlCategoryEntryRepository(database, context)
    val transactions = SqlTransactionRepository(database, context)
    val transferEntries = SqlTransferEntryRepository(database, context)
}
