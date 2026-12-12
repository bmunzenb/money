package com.munzenberger.money.data.sqlite.account

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.munzenberger.money.data.api.account.AccountType
import com.munzenberger.money.data.api.account.AccountTypeRepository
import com.munzenberger.money.data.sqlite.MoneyDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlin.coroutines.CoroutineContext

internal class SqliteAccountTypeRepository(
    private val database: MoneyDatabase,
    private val context: CoroutineContext = Dispatchers.IO,
) : AccountTypeRepository {

    override val accountTypes: Flow<List<AccountType>> = database.accountTypeQueries
        .selectAll(::accountType)
        .asFlow()
        .mapToList(context)
}
