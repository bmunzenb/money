package com.munzenberger.money.data.sqlite.category

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.data.api.category.CategoryTypeRepository
import com.munzenberger.money.data.sqlite.MoneyDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlin.coroutines.CoroutineContext

internal class SqliteCategoryTypeRepository(
    private val database: MoneyDatabase,
    private val context: CoroutineContext = Dispatchers.IO,
) : CategoryTypeRepository {

    override val categoryTypes: Flow<List<CategoryType>> = database.categoryTypeQueries
        .selectAll(::categoryType)
        .asFlow()
        .mapToList(context)
}
