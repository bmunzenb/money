package com.munzenberger.money.data.sqlite.account

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.account.Statement
import com.munzenberger.money.data.api.account.StatementId
import com.munzenberger.money.data.api.account.StatementRepository
import com.munzenberger.money.data.api.account.StatementWriter
import com.munzenberger.money.data.sqlite.MoneyDatabase
import com.munzenberger.money.data.sqlite.requireOneRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlin.coroutines.CoroutineContext

internal class SqliteStatementRepository(
    private val database: MoneyDatabase,
    private val context: CoroutineContext = Dispatchers.IO,
) : StatementRepository, StatementWriter {

    override fun statementsByAccountId(accountId: AccountId): Flow<List<Statement>> =
        database.statementQueries
            .selectByAccountId(accountId.value) {
                id,
                accountIdValue,
                closingDate,
                startingBalance,
                endingBalance,
                isReconciled,
                ->
                Statement(
                    id = StatementId(id),
                    accountId = AccountId(accountIdValue),
                    closingDate = LocalDate.fromEpochDays(closingDate),
                    startingBalance = Money(startingBalance),
                    endingBalance = Money(endingBalance),
                    isReconciled = isReconciled,
                )
            }
            .asFlow()
            .mapToList(context)

    override fun add(statement: Statement) {
        database.statementQueries.insert(
            id = statement.id.value,
            account_id = statement.accountId.value,
            closing_date = statement.closingDate.toEpochDays(),
            starting_balance = statement.startingBalance.value,
            ending_balance = statement.endingBalance.value,
            is_reconciled = statement.isReconciled,
        )
    }

    override fun update(statement: Statement) {
        database.statementQueries.update(
            account_id = statement.accountId.value,
            closing_date = statement.closingDate.toEpochDays(),
            starting_balance = statement.startingBalance.value,
            ending_balance = statement.endingBalance.value,
            is_reconciled = statement.isReconciled,
            id = statement.id.value,
        ).requireOneRow { "No statement with id ${statement.id.value}" }
    }

    override fun removeById(statementId: StatementId) {
        database.statementQueries.deleteById(statementId.value)
    }
}
