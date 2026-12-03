package com.munzenberger.money.data.api.category

import kotlinx.coroutines.flow.Flow

interface CategoryRepository {
    val categories: Flow<List<Category>>

    /** The category with [categoryId], or null if there's none, such as after it's removed. */
    fun categoryById(categoryId: CategoryId): Flow<Category?>
}
