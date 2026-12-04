package com.munzenberger.money.presentation.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.category.GetCategoryPathUseCase
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.toLoadStates
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** A category's details, shown at [route]. */
class CategoryDetailsViewModel(
    private val route: Route.CategoryDetails,
    repositoryController: MoneyRepositoryController,
    getCategoryPath: GetCategoryPathUseCase,
    private val navigator: Navigator,
) : ViewModel() {

    /**
     * Follows the path to the route's category in the open repository, and stays loading while none is open. It
     * starts loading again when another repository opens. A missing category, such as one removed while its details
     * are open, fails like a failed read.
     */
    val state: StateFlow<CategoryDetailsUiState> = repositoryController
        .flow { repository -> getCategoryPath(repository, route.categoryId).toLoadStates() }
        .map { CategoryDetailsUiState(category = it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(),
            initialValue = CategoryDetailsUiState(),
        )

    fun onCategorySettingsClick() {
        if (!state.value.canOpenCategorySettings) return
        navigator.navigate { add(Route.CategorySettings(route.categoryId)) }
    }
}
