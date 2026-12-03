package com.munzenberger.money.presentation.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.category.GetCategoryUseCase
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.database.resultFlow
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.loadedOrEmpty
import com.munzenberger.money.presentation.state.toLoadState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The category form, shown at [route]. For [Route.CategorySettings], it edits that category, starting from its saved
 * values; for [Route.NewCategory], it adds a new category.
 */
class CategorySettingsViewModel(
    // This screen's route, so going back only pops this screen.
    private val route: Route.CategoryFormRoute,
    private val repositoryController: MoneyRepositoryController,
    private val navigator: Navigator,
    private val getCategory: GetCategoryUseCase,
) : ViewModel() {

    private val categoryId: CategoryId? = when (route) {
        Route.NewCategory -> null
        is Route.CategorySettings -> route.categoryId
    }

    private val _state = MutableStateFlow(
        CategorySettingsUiState(existingCategory = categoryId?.let { LoadState.Loading })
    )
    val state: StateFlow<CategorySettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repositoryController.resultFlow { it.categories }.collect { result ->
                val parentCategories = result.map { categories ->
                    // A category can't be its own parent, so the one being edited is left out.
                    categories
                        .filter { it.parentId == null && it.id != categoryId }
                        .sortedBy { it.name.lowercase() }
                }.toLoadState()
                _state.update {
                    it.copy(
                        parentCategories = parentCategories,
                        parent = parentCategories.loadedOrEmpty.matching(it.parentName),
                    )
                }
            }
        }
        if (categoryId != null) {
            viewModelScope.launch { loadExistingCategory(categoryId) }
        }
    }

    /**
     * Fills in the form from the saved category. It's read only once, so a later change to the category
     * doesn't overwrite what the user has typed. The categories are needed too, to show the category's parent by
     * name, so without them the category counts as not loaded.
     */
    private suspend fun loadExistingCategory(categoryId: CategoryId) {
        val category = repositoryController.flow { getCategory(it, categoryId) }.first().getOrNull()
        val categories = repositoryController.resultFlow { it.categories }.first().getOrNull()

        if (category == null || categories == null) {
            _state.update { it.copy(existingCategory = LoadState.Error) }
            return
        }

        val parent = category.parentId?.let { parentId -> categories.firstOrNull { it.id == parentId } }
        _state.update { it.filledInFrom(category, parent) }
    }

    fun onNameChange(name: String) {
        _state.update { it.copy(name = name) }
    }

    fun onTypeChange(type: CategoryTypeConstant) {
        _state.update { it.copy(type = type) }
    }

    fun onParentNameChange(parentName: String) {
        _state.update {
            it.copy(parentName = parentName, parent = it.parentCategories.loadedOrEmpty.matching(parentName))
        }
    }

    fun onBackClick() {
        navigator.back(from = route)
    }
}

private fun List<Category>.matching(categoryName: String): Category? {
    val name = categoryName.trim()
    return if (name.isEmpty()) null else firstOrNull { it.name.equals(name, ignoreCase = true) }
}

private fun CategorySettingsUiState.filledInFrom(category: Category, parent: Category?) = copy(
    existingCategory = LoadState.Loaded(category),
    name = category.name,
    type = category.type.value,
    parentName = parent?.name.orEmpty(),
    parent = parent,
)
