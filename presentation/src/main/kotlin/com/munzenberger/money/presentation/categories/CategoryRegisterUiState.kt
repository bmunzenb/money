package com.munzenberger.money.presentation.categories

import com.munzenberger.money.core.category.CategoryPath
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.register.CategoryRegisterEntry
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.toLoadState

/**
 * The state of a category's details. [category] is the path to the route's category, or an error if it can't be read
 * or there's no category with the route's id, such as after it's removed. [register] is the category's register
 * entries, or an error if they can't be read. [includeSubcategories] is whether the category's register includes the
 * entries in its subcategories.
 */
data class CategoryRegisterUiState(
    val category: LoadState<CategoryPath> = LoadState.Loading,
    val register: LoadState<List<CategoryRegisterEntry>> = LoadState.Loading,
    val includeSubcategories: Boolean = true,
) {
    /** Whether the category's settings can be opened: once the category is loaded, so there's a category to edit. */
    val canOpenCategorySettings: Boolean
        get() = category is LoadState.Loaded

    /**
     * The total of the register's entries' amounts, or zero if it has none, once the register loads. It's an error if
     * the register can't be read, or if the total overflows or mixes currencies.
     */
    val total: LoadState<Money>
        get() = when (val register = register) {
            LoadState.Loading -> LoadState.Loading
            LoadState.Error -> LoadState.Error
            is LoadState.Loaded -> runCatching {
                register.value.map { it.amount }.reduceOrNull(Money::plus) ?: Money(0)
            }.toLoadState()
        }
}
