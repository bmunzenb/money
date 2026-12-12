package com.munzenberger.money.data.sqlite.bank

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.munzenberger.money.data.api.bank.Bank
import com.munzenberger.money.data.api.bank.BankId
import com.munzenberger.money.data.api.bank.BankRepository
import com.munzenberger.money.data.api.bank.BankWriter
import com.munzenberger.money.data.sqlite.MoneyDatabase
import com.munzenberger.money.data.sqlite.requireOneRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlin.coroutines.CoroutineContext

internal class SqliteBankRepository(
    private val database: MoneyDatabase,
    private val context: CoroutineContext = Dispatchers.IO,
) : BankRepository, BankWriter {

    override val banks: Flow<List<Bank>> = database.bankQueries
        .selectAll { id, name, memo ->
            Bank(
                id = BankId(id),
                name = name,
                memo = memo,
            )
        }
        .asFlow()
        .mapToList(context)

    override fun add(bank: Bank) {
        database.bankQueries.insert(
            id = bank.id.value,
            name = bank.name,
            memo = bank.memo,
        )
    }

    override fun update(bank: Bank) {
        database.bankQueries.update(
            name = bank.name,
            memo = bank.memo,
            id = bank.id.value,
        ).requireOneRow { "No bank with id ${bank.id.value}" }
    }

    override fun removeById(bankId: BankId) {
        database.bankQueries.deleteById(bankId.value)
    }
}
