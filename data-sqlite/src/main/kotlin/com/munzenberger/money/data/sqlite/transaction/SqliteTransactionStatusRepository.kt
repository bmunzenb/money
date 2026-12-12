package com.munzenberger.money.data.sqlite.transaction

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusRepository
import com.munzenberger.money.data.sqlite.MoneyDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlin.coroutines.CoroutineContext

internal class SqliteTransactionStatusRepository(
    private val database: MoneyDatabase,
    private val context: CoroutineContext = Dispatchers.IO,
) : TransactionStatusRepository {

    override val transactionStatuses: Flow<List<TransactionStatus>> = database.transactionStatusQueries
        .selectAll(::transactionStatus)
        .asFlow()
        .mapToList(context)
}
