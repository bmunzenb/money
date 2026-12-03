package com.munzenberger.money.presentation.categories

import androidx.lifecycle.ViewModel
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The category form, shown at [route]. For [Route.CategorySettings], it edits that category; for
 * [Route.NewCategory], it adds a new category.
 */
class CategorySettingsViewModel(
    // This screen's route, so going back only pops this screen.
    private val route: Route.CategoryFormRoute,
    private val navigator: Navigator,
) : ViewModel() {

    private val _state = MutableStateFlow(
        CategorySettingsUiState(isEditing = route is Route.CategorySettings)
    )
    val state: StateFlow<CategorySettingsUiState> = _state.asStateFlow()

    fun onNameChange(name: String) {
        _state.update { it.copy(name = name) }
    }

    fun onBackClick() {
        navigator.back(from = route)
    }
}
