package com.munzenberger.money.presentation.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.category.CategoryWithParent
import com.munzenberger.money.core.category.GetCategoriesUseCase
import com.munzenberger.money.core.transaction.CreateTransactionUseCase
import com.munzenberger.money.core.transaction.GetTransactionUseCase
import com.munzenberger.money.core.transaction.SaveTransactionResult
import com.munzenberger.money.core.transaction.SavedTransfer
import com.munzenberger.money.core.transaction.TransactionEntryTarget
import com.munzenberger.money.core.transaction.TransactionInput
import com.munzenberger.money.core.transaction.TransactionInputError
import com.munzenberger.money.core.transaction.TransactionType
import com.munzenberger.money.core.transaction.UpdateTransactionUseCase
import com.munzenberger.money.core.transaction.validationErrors
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.today
import com.munzenberger.money.data.api.transaction.CategoryEntry
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionEntry
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransferEntry
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.database.repository
import com.munzenberger.money.presentation.database.resultFlow
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.SaveState
import com.munzenberger.money.presentation.state.loadedOrEmpty
import com.munzenberger.money.presentation.state.loadedOrNull
import com.munzenberger.money.presentation.state.toLoadState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.uuid.Uuid

/**
 * The transaction form, shown at [route]. For [Route.TransactionDetails], it edits that transaction, starting from its
 * saved values; for [Route.NewTransaction], it adds a new transaction.
 */
// One handler per field, so the function count grows with the form.
@Suppress("TooManyFunctions")
class TransactionDetailsViewModel(
    // This screen's route, so going back only pops this screen, even if a save finishes after the user has left it.
    private val route: Route.TransactionFormRoute,
    private val repositoryController: MoneyRepositoryController,
    private val navigator: Navigator,
    private val createTransaction: CreateTransactionUseCase,
    private val updateTransaction: UpdateTransactionUseCase,
    private val getTransaction: GetTransactionUseCase,
    private val getCategories: GetCategoriesUseCase,
    // Formats each category as the UI shows it, to find the one the user picked from its text.
    private val categoryFormatter: TransactionCategoryFormatter,
    // The date a new transaction starts on.
    today: () -> LocalDate = { LocalDate.today() },
) : ViewModel() {

    private val transactionId: TransactionId? = (route as? Route.TransactionDetails)?.transactionId

    // The account a new transaction starts in, if the route has one.
    private val newTransactionAccountId: AccountId? = (route as? Route.NewTransaction)?.accountId

    private val _state = MutableStateFlow(
        TransactionDetailsUiState(
            existingTransaction = transactionId?.let { LoadState.Loading },
            // A new transaction starts with one empty row to fill in.
            entries = transactionId?.let { LoadState.Loading } ?: LoadState.Loaded(listOf(TransactionEntryInput())),
            date = today(),
        )
    )
    val state: StateFlow<TransactionDetailsUiState> = _state.asStateFlow()

    // The split dialog edits this form's entries, so it's opened and closed from here.
    private val splitRoute = Route.TransactionSplit(route)

    // The entries as they were when the split dialog opened, to put back if it's cancelled; null while it's closed.
    private var entriesBeforeSplit: List<TransactionEntryInput>? = null

    // Read once and shared, since they're the account options, the transfer categories, and the existing transaction's
    // transfer accounts. The latest is replayed so each collector gets it however they're scheduled.
    private val accounts = repositoryController.resultFlow { it.accounts }
        .shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    // Read once and shared like the accounts, since they're both the category options and the existing transaction's
    // categories.
    private val categories = repositoryController.flow { getCategories(it) }
        .shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    init {
        viewModelScope.launch {
            accounts.collect { result ->
                val accounts = result.map { accounts -> accounts.sortedBy { it.name.lowercase() } }.toLoadState()
                _state.update { it.copy(accounts = accounts).withInitialAccount() }
            }
        }
        viewModelScope.launch {
            repositoryController.resultFlow { it.payees }.collect { result ->
                val payees = result.map { payees -> payees.sortedBy { it.name.lowercase() } }.toLoadState()
                _state.update { it.copy(payees = payees, payee = payees.loadedOrEmpty.matching(it.payeeName)) }
            }
        }
        viewModelScope.launch {
            combine(
                categories,
                accounts,
                ::transactionCategories,
            ).collect { categories ->
                _state.update { it.copy(categories = categories) }
            }
        }
        if (transactionId != null) {
            viewModelScope.launch { loadExistingTransaction(transactionId) }
        }
    }

    /**
     * Fills in the form from the saved transaction. It's read only once, so a later change to the transaction
     * doesn't overwrite what the user has typed. The payees are needed too, to show the transaction's payee by
     * name; without them, saving would drop the payee, so the transaction counts as not loaded. The same goes for the
     * categories and accounts, to fill in each entry's row.
     */
    private suspend fun loadExistingTransaction(transactionId: TransactionId) {
        val transaction = repositoryController.flow { getTransaction(it, transactionId) }.first().getOrNull()
        val payees = repositoryController.resultFlow { it.payees }.first().getOrNull()
        if (transaction == null || payees == null) return onExistingTransactionLoadFailed()

        val categories = categories.first().getOrNull()
        val accounts = accounts.first().getOrNull()
        if (categories == null || accounts == null) return onExistingTransactionLoadFailed()

        val payee = payees.firstOrNull { it.id == transaction.transaction.payeeId }
        val type = TransactionType.of(transaction.amount)
        val entries = transaction.entries.map { it.toInput(type, categories, accounts, categoryFormatter) }
        _state.update { state ->
            state.copy(
                existingTransaction = LoadState.Loaded(transaction),
                payeeName = payee?.name.orEmpty(),
                payee = payee,
                date = transaction.transaction.date,
                type = type,
                number = transaction.transaction.number.orEmpty(),
                memo = transaction.transaction.memo.orEmpty(),
                isCleared = transaction.transaction.isCleared,
                entries = LoadState.Loaded(entries),
            ).withInitialAccount()
        }
    }

    private fun onExistingTransactionLoadFailed() {
        _state.update { it.copy(existingTransaction = LoadState.Error, entries = LoadState.Error) }
    }

    /**
     * Selects the account the form starts in, once both it and the accounts are loaded: the existing transaction's
     * account, or the new transaction route's. Only while none is selected, so a reload keeps the user's choice.
     */
    private fun TransactionDetailsUiState.withInitialAccount(): TransactionDetailsUiState {
        if (account != null) return this
        val initialAccountId = existingTransaction?.loadedOrNull?.transaction?.accountId ?: newTransactionAccountId
        return copy(account = accounts.loadedOrEmpty.find { it.id == initialAccountId })
    }

    /**
     * The categories, each after its parent, followed by the accounts to transfer to or from, each sorted by name. If
     * either couldn't be read, none are shown.
     */
    private fun transactionCategories(
        categories: Result<List<CategoryWithParent>>,
        accounts: Result<List<Account>>,
    ): LoadState<List<TransactionCategory>> {
        val categories = categories.getOrNull()
        val accounts = accounts.getOrNull()
        if (categories == null || accounts == null) return LoadState.Error

        val sortedCategories = categories.sortedWith(
            compareBy(
                { (it.parent ?: it.category).name.lowercase() },
                { it.parent != null },
                { it.category.name.lowercase() },
            )
        )
        return LoadState.Loaded(
            sortedCategories.map { TransactionCategory.Category(it) } +
                accounts.sortedBy { it.name.lowercase() }.map { TransactionCategory.Transfer(it) }
        )
    }

    /**
     * Selects [account]. A row shown as transferring to the transaction's own account no longer does once the account
     * changes. A transaction cleared in one account hasn't cleared in another, so changing from one account to another
     * unchecks it, and changing back to the saved transaction's account puts back whether it was saved as cleared.
     * Choosing the first account keeps it as the user set it.
     */
    fun onAccountChange(account: Account) {
        _state.update { state ->
            val previousAccount = state.account
            if (account.id == previousAccount?.id) return@update state.copy(isAccountError = false)
            val savedTransaction = state.existingTransaction?.loadedOrNull?.transaction
            val isCleared = when {
                previousAccount == null -> state.isCleared
                else -> savedTransaction?.takeIf { it.accountId == account.id }?.isCleared ?: false
            }
            state.copy(account = account, isAccountError = false, isCleared = isCleared).withEntries { entries ->
                entries.map {
                    val isOwnAccountError = it.categoryError == EntryCategoryError.TransferToOwnAccount
                    if (isOwnAccountError) it.copy(categoryError = null) else it
                }
            }
        }
    }

    fun onPayeeNameChange(payeeName: String) {
        _state.update { it.copy(payeeName = payeeName, payee = it.payees.loadedOrEmpty.matching(payeeName)) }
    }

    fun onPayeeChange(payee: Payee) {
        _state.update { it.copy(payeeName = payee.name, payee = payee) }
    }

    fun onDateChange(date: LocalDate) {
        _state.update { it.copy(date = date) }
    }

    fun onTypeChange(type: TransactionType) {
        _state.update { it.copy(type = type) }
    }

    fun onNumberChange(number: String) {
        _state.update { it.copy(number = number) }
    }

    fun onMemoChange(memo: String) {
        _state.update { it.copy(memo = memo) }
    }

    fun onClearedChange(isCleared: Boolean) {
        _state.update { it.copy(isCleared = isCleared) }
    }

    /**
     * Sets the entry with [key]'s category text, and selects the category or transfer account shown as [categoryText],
     * ignoring case and surrounding whitespace. Text that doesn't match one of the categories is kept, as a new
     * category's name, and leaves the entry without a category.
     */
    fun onEntryCategoryChange(key: Uuid, categoryText: String) {
        _state.update { state ->
            val category = state.categories.loadedOrEmpty.matching(categoryText)
            // A missing category's error clears as soon as one is selected, and a transfer to the transaction's own
            // account's as soon as the category changes.
            state.withEntry(key) { entry ->
                val keepsError = when (entry.categoryError) {
                    EntryCategoryError.Missing -> category == null
                    EntryCategoryError.TransferToOwnAccount -> category == entry.category
                    null -> false
                }
                entry.copy(
                    categoryText = categoryText,
                    category = category,
                    categoryError = entry.categoryError.takeIf { keepsError },
                )
            }
        }
    }

    fun onEntryAmountChange(key: Uuid, amountText: String) {
        _state.update { state ->
            state.copy(isTotalError = false).withEntry(key) {
                // Clear the error as soon as the text becomes valid, but don't show one while still typing.
                it.copy(
                    amountText = amountText,
                    isAmountError = it.isAmountError &&
                        amountText.isNotBlank() && Money.parseOrNull(amountText) == null,
                )
            }
        }
    }

    /**
     * Checks the entry with [key]'s amount once the user leaves its field: a valid amount is reformatted, such as
     * "1234.5" to "1,234.50", text that isn't one is shown as an error, and a blank amount is cleared.
     */
    fun onEntryAmountFocusLost(key: Uuid) {
        _state.update { state -> state.withEntry(key) { it.withAmountChecked() } }
    }

    fun onEntryMemoChange(key: Uuid, memo: String) {
        _state.update { state -> state.withEntry(key) { it.copy(memo = memo) } }
    }

    /** Adds an empty row after the last one. */
    fun onAddEntryClick() {
        _state.update { state -> state.withEntries { it + TransactionEntryInput() } }
    }

    /**
     * Removes the row with [key]. Removing the only row leaves an empty one in its place, so there's always a row to
     * fill in.
     */
    fun onRemoveEntryClick(key: Uuid) {
        _state.update { state ->
            state.copy(isTotalError = false).withEntries { entries ->
                entries.filterNot { it.key == key }.ifEmpty { listOf(TransactionEntryInput()) }
            }
        }
    }

    /** Moves the row with [key] up one place. Does nothing for the first row, or if none has [key]. */
    fun onMoveEntryUpClick(key: Uuid) {
        _state.update { state -> state.withEntries { it.withEntryMoved(key, by = -1) } }
    }

    /** Moves the row with [key] down one place. Does nothing for the last row, or if none has [key]. */
    fun onMoveEntryDownClick(key: Uuid) {
        _state.update { state -> state.withEntries { it.withEntryMoved(key, by = 1) } }
    }

    /** The category shown as [categoryText], or null if there isn't one. */
    private fun List<TransactionCategory>.matching(categoryText: String): TransactionCategory? {
        val text = categoryText.trim()
        if (text.isEmpty()) return null
        return firstOrNull { categoryFormatter.format(it).equals(text, ignoreCase = true) }
    }

    /**
     * Saves the transaction and its entries, then goes back. If any of the fields aren't valid, they're shown as errors
     * instead, and if the transaction can't be written, the form stays open to try again. Does nothing until the form
     * is ready, or while it's already saving.
     */
    fun onSaveClick() {
        val current = _state.value
        val entries = current.entries.loadedOrNull
        if (!current.canSave || entries == null) return

        // Without the existing payees, a typed name can't be matched to one, so saving would add a duplicate.
        val isPayeeUnmatchable = current.payees is LoadState.Error && current.payeeName.isNotBlank()
        val repository = repositoryController.repository
        if (repository == null || isPayeeUnmatchable) {
            _state.update { it.copy(saveState = SaveState.Failed) }
            return
        }

        _state.update { it.copy(saveState = SaveState.Saving) }

        viewModelScope.launch {
            val input = current.toTransactionInput(entries)
            val existingTransaction = current.existingTransaction?.loadedOrNull?.transaction
            val result = if (existingTransaction == null) {
                createTransaction(repository, input)
            } else {
                updateTransaction(repository, existingTransaction, input)
            }
            when (result) {
                is SaveTransactionResult.Success -> navigator.back(from = route)
                is SaveTransactionResult.Invalid -> _state.update { it.withErrors(result.errors, entries) }
                is SaveTransactionResult.Failure -> _state.update { it.copy(saveState = SaveState.Failed) }
            }
        }
    }

    // Leaving while saving would drop the save's result, so the user stays until it finishes.
    fun onBackClick() {
        if (_state.value.saveState == SaveState.Saving) return
        navigator.back(from = route)
    }

    /**
     * Opens the split dialog over the form, to edit the entries there. The entries are remembered as they are, so
     * cancelling the dialog puts them back. Does nothing while the entries aren't loaded, or if the dialog is open.
     */
    fun onSplitClick() {
        if (splitRoute in navigator.backStack.value) return
        entriesBeforeSplit = _state.value.entries.loadedOrNull ?: return
        navigator.navigate { add(splitRoute) }
    }

    /**
     * Removes the empty rows, reformats the amounts as leaving their fields does, since Done can be pressed without
     * leaving the field being typed in, then shows each row's errors as saving would check them: a missing category or
     * amount, an amount that isn't valid, or a transfer to the transaction's own account. If every row is empty, one is
     * kept, as removing the last row does, without errors, since the user hasn't entered anything to check yet. Closes
     * the split dialog either way, keeping the entries as edited there, errors included.
     */
    fun onSplitDoneClick() {
        _state.update { state ->
            val entries = state.entries.loadedOrNull ?: return@update state
            val nonEmptyEntries = entries.filterNot { it.isEmpty }
            if (nonEmptyEntries.isEmpty()) return@update state.copy(entries = LoadState.Loaded(entries.take(1)))

            val checkedEntries = nonEmptyEntries.map { it.withAmountChecked() }
            val errors = state.toTransactionInput(checkedEntries).validationErrors()
            state.copy(entries = LoadState.Loaded(checkedEntries)).withEntryErrors(errors, checkedEntries)
        }
        entriesBeforeSplit = null
        navigator.back(from = splitRoute)
    }

    /**
     * Closes the split dialog, putting the entries back as they were when it opened. Also the dialog's close request,
     * so closing its window discards its changes.
     */
    fun onSplitCancelClick() {
        entriesBeforeSplit?.let { entries -> _state.update { it.copy(entries = LoadState.Loaded(entries)) } }
        entriesBeforeSplit = null
        navigator.back(from = splitRoute)
    }
}

/**
 * This entry with its amount checked: a valid amount is reformatted, such as "1234.5" to "1,234.50", text that isn't
 * one is shown as an error, and a blank amount is cleared.
 */
private fun TransactionEntryInput.withAmountChecked(): TransactionEntryInput {
    val amount = Money.parseOrNull(amountText)
    return when {
        amountText.isBlank() -> copy(amountText = "", isAmountError = false)
        amount == null -> copy(isAmountError = true)
        else -> copy(amountText = amount.toString(asCurrency = false), isAmountError = false)
    }
}

/** Whether nothing has been entered in this row: no category text, amount or memo. */
private val TransactionEntryInput.isEmpty: Boolean
    get() = categoryText.isBlank() && amountText.isBlank() && memo.isBlank()

/**
 * This state with the entry with [key] changed by [transform]. Unchanged if the entries aren't loaded or none has [key],
 * such as a row the user removed.
 */
private fun TransactionDetailsUiState.withEntry(
    key: Uuid,
    transform: (TransactionEntryInput) -> TransactionEntryInput,
): TransactionDetailsUiState = withEntries { entries -> entries.map { if (it.key == key) transform(it) else it } }

/**
 * These rows with the one with [key] moved [by] places, such as -1 for up one place. Unchanged if none has [key], or
 * the move would take it past either end.
 */
private fun List<TransactionEntryInput>.withEntryMoved(key: Uuid, by: Int): List<TransactionEntryInput> {
    val index = indexOfFirst { it.key == key }
    val newIndex = index + by
    if (index < 0 || newIndex !in indices) return this
    return toMutableList().apply { add(newIndex, removeAt(index)) }
}

/**
 * This state with the fields in [errors] shown as invalid, and saving finished. Each entry's errors are for the row at
 * its index in [savedEntries], the rows as they were saved, and are matched to the rows by key.
 */
private fun TransactionDetailsUiState.withErrors(
    errors: Set<TransactionInputError>,
    savedEntries: List<TransactionEntryInput>,
): TransactionDetailsUiState = copy(
    isAccountError = TransactionInputError.MissingAccount in errors,
    isTotalError = TransactionInputError.TotalOutOfRange in errors,
    saveState = SaveState.Idle,
).withEntryErrors(errors, savedEntries)

/**
 * This state with each row's errors in [errors] shown, and any it had before cleared, leaving the errors of the rest
 * of the form as they are. Each entry's errors are for the row at its index in [checkedEntries], the rows as they
 * were checked, and are matched to the rows by key.
 */
private fun TransactionDetailsUiState.withEntryErrors(
    errors: Set<TransactionInputError>,
    checkedEntries: List<TransactionEntryInput>,
): TransactionDetailsUiState {
    // The form always keeps at least one row, so it never has NoEntries to show.
    val categoryErrors = mutableMapOf<Uuid, EntryCategoryError>()
    val amountErrorKeys = mutableSetOf<Uuid>()
    errors.forEach { error ->
        when (error) {
            is TransactionInputError.MissingEntryCategory ->
                checkedEntries.getOrNull(error.index)?.let { categoryErrors[it.key] = EntryCategoryError.Missing }
            is TransactionInputError.TransferToOwnAccount ->
                checkedEntries.getOrNull(error.index)?.let {
                    categoryErrors[it.key] = EntryCategoryError.TransferToOwnAccount
                }
            is TransactionInputError.InvalidEntryAmount ->
                checkedEntries.getOrNull(error.index)?.let { amountErrorKeys += it.key }
            TransactionInputError.MissingAccount, TransactionInputError.NoEntries,
            TransactionInputError.TotalOutOfRange -> Unit
        }
    }
    return withEntries { entries ->
        entries.map { it.copy(categoryError = categoryErrors[it.key], isAmountError = it.key in amountErrorKeys) }
    }
}

/** The values to save from this state, with [entries] as its split. */
private fun TransactionDetailsUiState.toTransactionInput(entries: List<TransactionEntryInput>) = TransactionInput(
    accountId = account?.id,
    payeeName = payeeName,
    payee = payee,
    date = date,
    type = type,
    number = number,
    memo = memo,
    isCleared = isCleared,
    entries = entries.map { it.toEntryInput() },
)

private fun TransactionEntryInput.toEntryInput() = TransactionInput.Entry(
    target = when (val category = category) {
        is TransactionCategory.Category -> TransactionEntryTarget.Category(category.category.category.id)
        is TransactionCategory.Transfer -> TransactionEntryTarget.Transfer(category.account.id)
        null -> null
    },
    amount = amountText,
    memo = memo,
    savedTransfer = savedTransfer,
)

/** This state with its rows changed by [transform]. Unchanged if the entries aren't loaded. */
private fun TransactionDetailsUiState.withEntries(
    transform: (List<TransactionEntryInput>) -> List<TransactionEntryInput>,
): TransactionDetailsUiState {
    val entries = entries.loadedOrNull ?: return this
    return copy(entries = LoadState.Loaded(transform(entries)))
}

/**
 * Typing an existing payee's name selects that payee rather than starting a new one, so the user doesn't
 * end up with a duplicate just because they typed instead of picking from the list.
 */
private fun List<Payee>.matching(payeeName: String): Payee? {
    val name = payeeName.trim()
    return if (name.isEmpty()) null else firstOrNull { it.name.equals(name, ignoreCase = true) }
}

/**
 * The row for this saved entry, with its amount as entered for a transaction of [type], so it saves back unchanged. An
 * entry whose category or account isn't among [categories] or [accounts] has no category, so the user picks one. Its
 * category text is the category formatted by [categoryFormatter], or empty if it has none.
 */
private fun TransactionEntry.toInput(
    type: TransactionType,
    categories: List<CategoryWithParent>,
    accounts: List<Account>,
    categoryFormatter: TransactionCategoryFormatter,
): TransactionEntryInput {
    val amountText = (if (type == TransactionType.Decrease) -amount else amount).toString(asCurrency = false)
    val input = when (this) {
        is CategoryEntry -> TransactionEntryInput(
            category = categories.find { it.category.id == categoryId }?.let { TransactionCategory.Category(it) },
            amountText = amountText,
            memo = memo.orEmpty(),
        )
        is TransferEntry -> TransactionEntryInput(
            category = accounts.find { it.id == accountId }?.let { TransactionCategory.Transfer(it) },
            amountText = amountText,
            memo = memo.orEmpty(),
            savedTransfer = SavedTransfer(accountId, number, status),
        )
    }
    return input.copy(categoryText = input.category?.let(categoryFormatter::format).orEmpty())
}

/** Whether this saved transaction was saved as cleared. */
private val Transaction.isCleared: Boolean
    get() = status.value == TransactionStatusConstant.Cleared
