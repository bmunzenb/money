package com.munzenberger.money.data.sql.payee

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.payee.PayeeRepository
import com.munzenberger.money.data.api.payee.PayeeWithLastTransactionDate
import com.munzenberger.money.data.api.payee.PayeeWriter
import com.munzenberger.money.data.sql.MoneyDatabase
import com.munzenberger.money.data.sql.requireOneRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlin.coroutines.CoroutineContext

internal class SqlPayeeRepository(
    private val database: MoneyDatabase,
    private val context: CoroutineContext = Dispatchers.IO,
) : PayeeRepository, PayeeWriter {

    override val payees: Flow<List<Payee>> = database.payeeQueries
        .selectAll { id, name, memo ->
            Payee(
                id = PayeeId(id),
                name = name,
                memo = memo,
            )
        }
        .asFlow()
        .mapToList(context)

    override val payeesWithLastTransactionDate: Flow<List<PayeeWithLastTransactionDate>> = database.payeeQueries
        .selectAllWithLastTransactionDate { id, name, memo, lastTransactionDate ->
            PayeeWithLastTransactionDate(
                payee = Payee(
                    id = PayeeId(id),
                    name = name,
                    memo = memo,
                ),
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
