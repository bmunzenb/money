package com.munzenberger.money.presentation.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.account.AccountInput
import com.munzenberger.money.core.account.AccountInputError
import com.munzenberger.money.core.account.CreateAccountUseCase
import com.munzenberger.money.core.account.GetAccountUseCase
import com.munzenberger.money.core.account.SaveAccountResult
import com.munzenberger.money.core.account.UpdateAccountUseCase
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.account.AccountType
import com.munzenberger.money.data.api.bank.Bank
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.database.repository
import com.munzenberger.money.presentation.database.resultFlow
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.register.registerBalance
import com.munzenberger.money.presentation.register.showsBalanceOwed
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.SaveState
import com.munzenberger.money.presentation.state.loadedOrEmpty
import com.munzenberger.money.presentation.state.toLoadState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The account form, shown at [route]. For [Route.AccountSettings], it edits that account, starting from its saved
 * values; for [Route.NewAccount], it adds a new account.
 */
// One handler per field, so the function count grows with the form.
@Suppress("TooManyFunctions")
class AccountSettingsViewModel(
    // This screen's route, so going back only pops this screen, even if a save finishes after the user has left it.
    private val route: Route.AccountFormRoute,
    private val repositoryController: MoneyRepositoryController,
    private val navigator: Navigator,
    private val createAccount: CreateAccountUseCase,
    private val updateAccount: UpdateAccountUseCase,
    private val getAccount: GetAccountUseCase,
) : ViewModel() {

    private val accountId: AccountId? = when (route) {
        Route.NewAccount -> null
        is Route.AccountSettings -> route.accountId
    }

    private val _state = MutableStateFlow(
        AccountSettingsUiState(
            existingAccount = accountId?.let { LoadState.Loading },
            currency = Money.DEFAULT_CURRENCY,
        )
    )
    val state: StateFlow<AccountSettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repositoryController.resultFlow { it.accountTypes }.collect { result ->
                val accountTypes = result.map { types -> types.sortedBy { it.value.ordinal } }.toLoadState()
                _state.update { it.copy(accountTypes = accountTypes) }
            }
        }
        viewModelScope.launch {
            repositoryController.resultFlow { it.banks }.collect { result ->
                val banks = result.map { banks -> banks.sortedBy { it.name.lowercase() } }.toLoadState()
                _state.update { it.copy(banks = banks, bank = banks.loadedOrEmpty.matching(it.bankName)) }
            }
        }
        if (accountId != null) {
            viewModelScope.launch { loadExistingAccount(accountId) }
        }
    }

    /**
     * Fills in the form from the saved account. It's read only once, so a later change to the account
     * doesn't overwrite what the user has typed. The banks are needed too, to show the account's bank by
     * name; without them, saving would drop the bank, so the account counts as not loaded.
     */
    private suspend fun loadExistingAccount(accountId: AccountId) {
        val account = repositoryController.flow { getAccount(it, accountId) }.first().getOrNull()
        val banks = repositoryController.resultFlow { it.banks }.first().getOrNull()

        if (account == null || banks == null) {
            _state.update { it.copy(existingAccount = LoadState.Error) }
            return
        }

        val bank = banks.firstOrNull { it.id == account.bankId }
        _state.update { it.filledInFrom(account, bank) }
    }

    fun onNameChange(name: String) {
        // Clear the error as soon as the name is filled in.
        _state.update { it.copy(name = name, isNameError = it.isNameError && name.isBlank()) }
    }

    fun onAccountTypeChange(accountType: AccountType) {
        _state.update { it.copy(accountType = accountType, isAccountTypeError = false) }
    }

    fun onBankNameChange(bankName: String) {
        _state.update { it.copy(bankName = bankName, bank = it.banks.loadedOrEmpty.matching(bankName)) }
    }

    fun onBankChange(bank: Bank) {
        _state.update { it.copy(bankName = bank.name, bank = bank) }
    }

    fun onNumberChange(number: String) {
        _state.update { it.copy(number = number) }
    }

    fun onInitialBalanceChange(initialBalance: String) {
        _state.update {
            // Clear the error as soon as the text becomes valid, but don't show one while still typing.
            it.copy(
                initialBalance = initialBalance,
                isInitialBalanceError = it.isInitialBalanceError &&
                    initialBalance.isNotBlank() && Money.parseOrNull(initialBalance) == null,
            )
        }
    }

    fun onInitialBalanceFocusLost() {
        _state.update {
            val money = Money.parseOrNull(it.initialBalance)
            when {
                it.initialBalance.isBlank() -> it.copy(initialBalance = "", isInitialBalanceError = false)
                money == null -> it.copy(isInitialBalanceError = true)
                else -> it.copy(initialBalance = money.toString(asCurrency = false), isInitialBalanceError = false)
            }
        }
    }

    fun onMemoChange(memo: String) {
        _state.update { it.copy(memo = memo) }
    }

    fun onIsClosedChange(isClosed: Boolean) {
        _state.update { it.copy(isClosed = isClosed) }
    }

    fun onSaveClick() {
        val current = _state.value
        if (!current.canSave) return

        // Without the existing banks, a typed name can't be matched to one, so saving would add a duplicate.
        val isBankUnmatchable = current.banks is LoadState.Error && current.bankName.isNotBlank()
        val repository = repositoryController.repository
        if (repository == null || isBankUnmatchable) {
            _state.update { it.copy(saveState = SaveState.Failed) }
            return
        }

        _state.update { it.copy(saveState = SaveState.Saving) }

        viewModelScope.launch {
            val input = current.toAccountInput()
            val result = if (accountId == null) {
                createAccount(repository, input)
            } else {
                updateAccount(repository, accountId, input, current.isClosed)
            }
            when (result) {
                is SaveAccountResult.Success -> navigator.back(from = route)
                is SaveAccountResult.Invalid -> _state.update {
                    it.copy(
                        isNameError = AccountInputError.BlankName in result.errors,
                        isAccountTypeError = AccountInputError.MissingAccountType in result.errors,
                        isInitialBalanceError = AccountInputError.InvalidInitialBalance in result.errors,
                        saveState = SaveState.Idle,
                    )
                }
                is SaveAccountResult.Failure -> _state.update { it.copy(saveState = SaveState.Failed) }
            }
        }
    }

    // Leaving while saving would drop the save's result, so the user stays until it finishes.
    fun onBackClick() {
        if (_state.value.saveState == SaveState.Saving) return
        navigator.back(from = route)
    }
}

/**
 * Typing an existing bank's name selects that bank rather than starting a new one, so the user doesn't
 * end up with a duplicate just because they typed instead of picking from the list.
 */
private fun List<Bank>.matching(bankName: String): Bank? {
    val name = bankName.trim()
    return if (name.isEmpty()) null else firstOrNull { it.name.equals(name, ignoreCase = true) }
}

// A liability's initial balance is the amount owed, as the use cases read it from the form and the register shows it.
private fun AccountSettingsUiState.filledInFrom(account: Account, bank: Bank?) = copy(
    existingAccount = LoadState.Loaded(account),
    name = account.name,
    accountType = account.accountType,
    bankName = bank?.name.orEmpty(),
    bank = bank,
    number = account.number.orEmpty(),
    initialBalance = account.initialBalance.registerBalance(account.showsBalanceOwed).toString(asCurrency = false),
    memo = account.memo.orEmpty(),
    isClosed = account.isClosed,
)

private fun AccountSettingsUiState.toAccountInput() = AccountInput(
    name = name,
    accountType = accountType,
    bankName = bankName,
    bank = bank,
    number = number,
    initialBalance = initialBalance,
    memo = memo,
)
