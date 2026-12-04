package com.munzenberger.money.presentation.categories

import com.munzenberger.money.core.category.CategoryPath
import com.munzenberger.money.presentation.state.LoadState

/**
 * The state of a category's details. [category] is the path to the route's category, or an error if it can't be read
 * or there's no category with the route's id, such as after it's removed.
 */
data class CategoryDetailsUiState(
    val category: LoadState<CategoryPath> = LoadState.Loading,
) {
    /** Whether the category's settings can be opened: once the category is loaded, so there's a category to edit. */
    val canOpenCategorySettings: Boolean
        get() = category is LoadState.Loaded
}
