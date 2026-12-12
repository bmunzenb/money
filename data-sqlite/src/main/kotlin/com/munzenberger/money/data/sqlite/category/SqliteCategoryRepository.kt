package com.munzenberger.money.data.sqlite.category

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.category.CategoryRepository
import com.munzenberger.money.data.api.category.CategoryWriter
import com.munzenberger.money.data.sqlite.MoneyDatabase
import com.munzenberger.money.data.sqlite.requireOneRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlin.coroutines.CoroutineContext
import kotlin.uuid.Uuid

internal class SqliteCategoryRepository(
    private val database: MoneyDatabase,
    private val context: CoroutineContext = Dispatchers.IO,
) : CategoryRepository, CategoryWriter {

    override val categories: Flow<List<Category>> = database.categoryQueries
        .selectAll(::category)
        .asFlow()
        .mapToList(context)

    override fun categoryById(categoryId: CategoryId): Flow<Category?> = database.categoryQueries
        .selectById(categoryId.value, ::category)
        .asFlow()
        .mapToOneOrNull(context)

    override fun add(category: Category) {
        database.categoryQueries.insert(
            id = category.id.value,
            name = category.name,
            parent_id = category.parentId?.value,
            type_id = category.type.id.value,
            memo = category.memo,
        )
    }

    override fun update(category: Category) {
        database.categoryQueries.update(
            name = category.name,
            parent_id = category.parentId?.value,
            type_id = category.type.id.value,
            memo = category.memo,
            id = category.id.value,
        ).requireOneRow { "No category with id ${category.id.value}" }
    }

    override fun removeById(categoryId: CategoryId) {
        database.categoryQueries.deleteById(categoryId.value)
    }
}

/** Maps a row of `selectAll` or `selectById`, which select the same columns, to a [Category]. */
private fun category(
    id: Uuid,
    name: String,
    parentId: Uuid?,
    memo: String?,
    typeId: Long,
    typeValue: String,
) = Category(
    id = CategoryId(id),
    name = name,
    parentId = parentId?.let { CategoryId(it) },
    type = categoryType(typeId, typeValue),
    memo = memo,
)
