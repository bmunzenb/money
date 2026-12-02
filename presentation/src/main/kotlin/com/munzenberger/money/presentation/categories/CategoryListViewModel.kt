package com.munzenberger.money.presentation.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.category.CategoryGroup
import com.munzenberger.money.core.category.CategoryGrouping
import com.munzenberger.money.core.category.GetCategoryGroupsUseCase
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.preferences.UserPreferences
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.toLoadState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

class CategoryListViewModel(
    repositoryController: MoneyRepositoryController,
    getCategoryGroups: GetCategoryGroupsUseCase,
    private val navigator: Navigator,
    private val preferences: UserPreferences,
) : ViewModel() {

    private val grouping = MutableStateFlow(preferences.categoryGrouping)

    // The null result lets the selected grouping show before the first groups arrive, since combine
    // waits for all of its flows to emit.
    private val categoryGroups = repositoryController
        .flow { getCategoryGroups(it, grouping) }
        .onStart<Result<List<CategoryGroup>>?> { emit(null) }

    val state: StateFlow<CategoryListUiState> = combine(grouping, categoryGroups) { selected, result ->
        CategoryListUiState(grouping = selected, groups = result?.toLoadState() ?: LoadState.Loading)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(),
        initialValue = CategoryListUiState(grouping = grouping.value),
    )

    // The screen reports the grouping it shows from the state, so the grouping it already has is ignored rather than
    // saved again.
    fun onGroupingChange(grouping: CategoryGrouping) {
        if (grouping == this.grouping.value) return
        this.grouping.value = grouping
        preferences.categoryGrouping = grouping
    }

    fun onAddCategoryClick() {
        navigator.navigate { add(Route.NewCategory) }
    }

    @Suppress("UnusedParameter")
    fun onCategoryClick(category: Category) {
        // Navigation to the category details screen will go here once that route exists, so the category isn't used
        // yet.
    }

    fun onCategorySettingsClick(category: Category) {
        navigator.navigate { add(Route.CategorySettings(category.id)) }
    }
}
