package com.munzenberger.money.presentation.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.category.CategoryPath
import com.munzenberger.money.core.category.GetCategoriesUseCase
import com.munzenberger.money.core.category.GetCategoryUseCase
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.category.CategoryType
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.shareIn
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
    private val getCategories: GetCategoriesUseCase,
    // Formats each category's path as the UI shows it, to find the parent the user picked from its text.
    private val categoryPathFormatter: CategoryPathFormatter,
) : ViewModel() {

    private val categoryId: CategoryId? = when (route) {
        Route.NewCategory -> null
        is Route.CategorySettings -> route.categoryId
    }

    private val _state = MutableStateFlow(
        CategorySettingsUiState(existingCategory = categoryId?.let { LoadState.Loading })
    )
    val state: StateFlow<CategorySettingsUiState> = _state.asStateFlow()

    // Read once and shared, since they're both the parent category options and the existing category's parent. The
    // latest is replayed so each collector gets it however they're scheduled.
    private val categories = repositoryController.flow { getCategories(it) }
        .shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    init {
        viewModelScope.launch {
            repositoryController.resultFlow { it.categoryTypes }.collect { result ->
                val categoryTypes = result.map { types -> types.sortedBy { it.value.ordinal } }.toLoadState()
                _state.update {
                    it.copy(
                        categoryTypes = categoryTypes,
                        // A new category starts as an expense; an existing one takes its own type when it loads.
                        type = when {
                            it.type != null || it.isEditing -> it.type
                            else -> categoryTypes.loadedOrEmpty.firstOrNull { type ->
                                type.value == CategoryTypeConstant.Expense
                            }
                        },
                    )
                }
            }
        }
        viewModelScope.launch {
            categories.collect { result ->
                val parentCategories = result.map { categories ->
                    // A category can't be its own parent or under one of its subcategories, so the one being edited
                    // and its subcategories are left out.
                    categories.filter { path ->
                        path.category.id != categoryId && path.ancestors.none { it.id == categoryId }
                    }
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
     * its path, so without them the category counts as not loaded.
     */
    private suspend fun loadExistingCategory(categoryId: CategoryId) {
        val category = repositoryController.flow { getCategory(it, categoryId) }.first().getOrNull()
        val categories = categories.first().getOrNull()

        if (category == null || categories == null) {
            _state.update { it.copy(existingCategory = LoadState.Error) }
            return
        }

        val parent = category.parentId?.let { parentId -> categories.firstOrNull { it.category.id == parentId } }
        _state.update { it.filledInFrom(category, parent) }
    }

    fun onNameChange(name: String) {
        _state.update { it.copy(name = name) }
    }

    fun onTypeChange(type: CategoryType) {
        _state.update { it.copy(type = type) }
    }

    fun onParentNameChange(parentName: String) {
        _state.update {
            it.copy(parentName = parentName, parent = it.parentCategories.loadedOrEmpty.matching(parentName))
        }
    }

    fun onMemoChange(memo: String) {
        _state.update { it.copy(memo = memo) }
    }

    fun onBackClick() {
        navigator.back(from = route)
    }

    /** The category whose path is shown as [parentText], ignoring case and surrounding whitespace, or null if none. */
    private fun List<CategoryPath>.matching(parentText: String): CategoryPath? {
        val text = parentText.trim()
        if (text.isEmpty()) return null
        return firstOrNull { categoryPathFormatter.format(it).equals(text, ignoreCase = true) }
    }

    private fun CategorySettingsUiState.filledInFrom(category: Category, parent: CategoryPath?) = copy(
        existingCategory = LoadState.Loaded(category),
        name = category.name,
        type = category.type,
        parentName = parent?.let(categoryPathFormatter::format).orEmpty(),
        parent = parent,
        memo = category.memo.orEmpty(),
    )
}
