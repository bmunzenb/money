package com.munzenberger.money.presentation.register

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.register.GetAccountRegisterUseCase
import com.munzenberger.money.core.register.RegisterDateFilter
import com.munzenberger.money.core.register.RegisterStatusFilter
import com.munzenberger.money.core.transaction.DeleteTransactionUseCase
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransferEntryId
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.database.repository
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.preferences.UserPreferences
import com.munzenberger.money.presentation.preferences.forAccount
import com.munzenberger.money.presentation.state.toLoadStates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// Each of the register's actions is its own function, including a Go to function for each kind of register its
// entries lead to, so it has more than detekt's limit.
@Suppress("TooManyFunctions")
class AccountRegisterViewModel(
    private val route: Route.AccountRegister,
    private val repositoryController: MoneyRepositoryController,
    getAccountRegister: GetAccountRegisterUseCase,
    private val deleteTransaction: DeleteTransactionUseCase,
    private val navigator: Navigator,
    preferences: UserPreferences,
) : ViewModel() {

    // Each account keeps its own filters.
    private val accountPreferences = preferences.forAccount(route.accountId)

    private val dateFilter = MutableStateFlow(accountPreferences.registerDateFilter)

    private val statusFilter = MutableStateFlow(accountPreferences.registerStatusFilter)

    private val pendingDeletion = MutableStateFlow<TransactionId?>(null)

    // Starts with nothing loaded, so the selected filters show before the register arrives, and while no repository is
    // open, since combine waits for all of its flows to emit.
    private val register = repositoryController
        .flow { repository ->
            getAccountRegister(repository, route.accountId, dateFilter, statusFilter)
                .toLoadStates()
                .map { AccountRegisterUiState(register = it) }
        }
        .onStart { emit(AccountRegisterUiState()) }

    /**
     * Follows the route's account's register in the open repository, and stays loading while none is open. It starts
     * loading again when another repository opens. A missing account, such as one removed while its register is open,
     * fails like a failed read.
     *
     * The entries are those that match the selected date and status filters, which start at the filters last selected
     * on the account's register, or all dates and all transactions if none were.
     *
     * The balance is the last entry's balance before filtering, or the account's initial balance if it has no entries,
     * so the filters don't change it.
     *
     * The register's entries and ending balance keep the repository's signs for every account, and the state's
     * showsBalanceOwed and balance say to show a liability's balances as the amount owed.
     *
     * The pending deletion is the transaction waiting for the user to confirm deleting it, if any.
     */
    val state: StateFlow<AccountRegisterUiState> = combine(
        dateFilter,
        statusFilter,
        pendingDeletion,
        register,
    ) { dateFilter, statusFilter, pendingDeletion, register ->
        register.copy(dateFilter = dateFilter, statusFilter = statusFilter, pendingDeletion = pendingDeletion)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(),
        initialValue = AccountRegisterUiState(dateFilter = dateFilter.value, statusFilter = statusFilter.value),
    )

    // The screen reports the filters it shows from the state, so a filter it already has is ignored rather than saved
    // again.
    fun onDateFilterChange(dateFilter: RegisterDateFilter) {
        if (dateFilter == this.dateFilter.value) return
        this.dateFilter.value = dateFilter
        accountPreferences.registerDateFilter = dateFilter
    }

    fun onStatusFilterChange(statusFilter: RegisterStatusFilter) {
        if (statusFilter == this.statusFilter.value) return
        this.statusFilter.value = statusFilter
        accountPreferences.registerStatusFilter = statusFilter
    }

    fun onAccountSettingsClick() {
        if (!state.value.canOpenAccountSettings) return
        navigator.navigate { add(Route.AccountSettings(route.accountId)) }
    }

    fun onNewTransactionClick() {
        if (!state.value.canAddTransaction) return
        navigator.navigate { add(Route.NewTransaction(route.accountId)) }
    }

    fun onBalanceAccountClick() {
        if (!state.value.canBalanceAccount) return
        navigator.navigate { add(Route.BalanceAccount(route.accountId)) }
    }

    fun onTransactionClick(transactionId: TransactionId) {
        navigator.navigate { add(Route.TransactionDetails(transactionId)) }
    }

    fun onTransferClick(transferEntryId: TransferEntryId) {
        navigator.navigate { add(Route.TransferDetails(transferEntryId)) }
    }

    /** Opens the register of the payee with [payeeId], such as an entry's payee. */
    fun onPayeeClick(payeeId: PayeeId) {
        navigator.navigate { add(Route.PayeeRegister(payeeId)) }
    }

    /** Opens the register of the account with [accountId], such as the account a transaction transfers to. */
    fun onAccountClick(accountId: AccountId) {
        navigator.navigate { add(Route.AccountRegister(accountId)) }
    }

    /** Opens the register of the category with [categoryId], such as the category of a transaction's only entry. */
    fun onCategoryClick(categoryId: CategoryId) {
        navigator.navigate { add(Route.CategoryRegister(categoryId)) }
    }

    /** Asks the user to confirm deleting the transaction with [transactionId], by setting the pending deletion. */
    fun onDeleteTransactionClick(transactionId: TransactionId) {
        pendingDeletion.value = transactionId
    }

    /**
     * Deletes the pending deletion's transaction, along with its entries, once the user confirms it. The register
     * follows the repository, so it drops the transaction once it's deleted. The pending deletion is cleared even if
     * no repository is open, when nothing is deleted. A failed delete is logged by the use case and otherwise leaves
     * the register as it was.
     */
    fun onDeleteTransactionConfirm() {
        val transactionId = pendingDeletion.value ?: return
        pendingDeletion.value = null
        val repository = repositoryController.repository ?: return
        viewModelScope.launch { deleteTransaction(repository, transactionId) }
    }

    /** Clears the pending deletion without deleting it, when the user cancels. */
    fun onDeleteTransactionDismiss() {
        pendingDeletion.value = null
    }
}
