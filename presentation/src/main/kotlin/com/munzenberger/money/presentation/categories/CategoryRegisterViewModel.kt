package com.munzenberger.money.presentation.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.category.GetCategoryPathUseCase
import com.munzenberger.money.core.register.GetCategoryRegisterUseCase
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.preferences.UserPreferences
import com.munzenberger.money.presentation.preferences.forCategory
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.toLoadStates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

/** A category's details, shown at [route]. */
class CategoryRegisterViewModel(
    private val route: Route.CategoryRegister,
    repositoryController: MoneyRepositoryController,
    getCategoryPath: GetCategoryPathUseCase,
    getCategoryRegister: GetCategoryRegisterUseCase,
    private val navigator: Navigator,
    preferences: UserPreferences,
) : ViewModel() {

    // Each category keeps its own choice of whether to include its subcategories.
    private val categoryPreferences = preferences.forCategory(route.categoryId)

    /**
     * Whether the category's register includes the entries in its subcategories, starting at the choice last made on
     * the category's register, or true if none was.
     */
    private val includeSubcategories = MutableStateFlow(categoryPreferences.registerIncludesSubcategories)

    // Loading until the first path arrives, so the state follows includeSubcategories while no repository is open,
    // since combine waits for all of its flows to emit.
    private val category = repositoryController
        .flow { repository -> getCategoryPath(repository, route.categoryId).toLoadStates() }
        .onStart { emit(LoadState.Loading) }

    // Loading until the first entries arrive, like the category. The use case follows includeSubcategories itself, so
    // a change refilters the entries it's already read rather than reading them again.
    private val register = repositoryController
        .flow { repository ->
            getCategoryRegister(repository, route.categoryId, includeSubcategories).toLoadStates()
        }
        .onStart { emit(LoadState.Loading) }

    /**
     * Follows the path to the route's category in the open repository, and stays loading while none is open. It
     * starts loading again when another repository opens. A missing category, such as one removed while its details
     * are open, fails like a failed read.
     *
     * The register follows the category's register entries in the same way, including those in its subcategories
     * while includeSubcategories is true. A missing category's register has no entries.
     */
    val state: StateFlow<CategoryRegisterUiState> = combine(
        category,
        register,
        includeSubcategories,
    ) { category, register, include ->
        CategoryRegisterUiState(category = category, register = register, includeSubcategories = include)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(),
        initialValue = CategoryRegisterUiState(includeSubcategories = includeSubcategories.value),
    )

    // The screen reports the choice it shows from the state, so a choice it already has is ignored rather than saved
    // again.
    fun onIncludeSubcategoriesChange(includeSubcategories: Boolean) {
        if (includeSubcategories == this.includeSubcategories.value) return
        this.includeSubcategories.value = includeSubcategories
        categoryPreferences.registerIncludesSubcategories = includeSubcategories
    }

    fun onCategorySettingsClick() {
        if (!state.value.canOpenCategorySettings) return
        navigator.navigate { add(Route.CategorySettings(route.categoryId)) }
    }

    fun onTransactionClick(transactionId: TransactionId) {
        navigator.navigate { add(Route.TransactionDetails(transactionId)) }
    }

    /** Opens the register of the payee with [payeeId], such as an entry's payee. */
    fun onPayeeClick(payeeId: PayeeId) {
        navigator.navigate { add(Route.PayeeRegister(payeeId)) }
    }

    /** Opens the register of the account with [accountId], such as an entry's account. */
    fun onAccountClick(accountId: AccountId) {
        navigator.navigate { add(Route.AccountRegister(accountId)) }
    }
}
