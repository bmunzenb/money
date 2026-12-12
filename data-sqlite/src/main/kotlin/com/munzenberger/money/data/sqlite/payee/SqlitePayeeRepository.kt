package com.munzenberger.money.data.sqlite.payee

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.payee.PayeeRepository
import com.munzenberger.money.data.api.payee.PayeeWithLastTransactionDate
import com.munzenberger.money.data.api.payee.PayeeWriter
import com.munzenberger.money.data.sqlite.MoneyDatabase
import com.munzenberger.money.data.sqlite.requireOneRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlin.uuid.Uuid

internal class SqlitePayeeRepository(
    private val database: MoneyDatabase,
    private val context: CoroutineContext = Dispatchers.IO,
) : PayeeRepository, PayeeWriter {

    override val payees: Flow<List<Payee>> = database.payeeQueries
        .selectAll(::payee)
        .asFlow()
        .mapToList(context)

    override fun payeeById(payeeId: PayeeId): Flow<Payee?> = database.payeeQueries
        .selectById(payeeId.value, ::payee)
        .asFlow()
        .mapToOneOrNull(context)

    override val payeesWithLastTransactionDate: Flow<List<PayeeWithLastTransactionDate>> = database.payeeQueries
        .selectAllWithLastTransactionDate { id, name, memo, lastTransactionDate ->
            PayeeWithLastTransactionDate(
                payee = payee(id, name, memo),
                lastTransactionDate = lastTransactionDate?.let { LocalDate.fromEpochDays(it) },
            )
        }
        .asFlow()
        .mapToList(context)

    override fun add(payee: Payee) {
        database.payeeQueries.insert(
            id = payee.id.value,
            name = payee.name,
            memo = payee.memo,
        )
    }

    override fun update(payee: Payee) {
        database.payeeQueries.update(
            name = payee.name,
            memo = payee.memo,
            id = payee.id.value,
        ).requireOneRow { "No payee with id ${payee.id.value}" }
    }

    override fun removeById(payeeId: PayeeId) {
        database.payeeQueries.deleteById(payeeId.value)
    }
}

/** Maps a row of `selectAll` or `selectById`, which select the same columns, to a [Payee]. */
private fun payee(id: Uuid, name: String, memo: String?) = Payee(
    id = PayeeId(id),
    name = name,
    memo = memo,
)
