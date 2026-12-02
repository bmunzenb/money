package com.munzenberger.money.presentation.categories

import com.munzenberger.money.core.category.CategoryGroup
import com.munzenberger.money.core.category.CategoryGrouping
import com.munzenberger.money.presentation.state.LoadState

data class CategoryListUiState(
    val grouping: CategoryGrouping = CategoryGrouping.None,
    val groups: LoadState<List<CategoryGroup>> = LoadState.Loading,
)
