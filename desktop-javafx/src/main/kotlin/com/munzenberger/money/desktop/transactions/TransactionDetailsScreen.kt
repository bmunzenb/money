package com.munzenberger.money.desktop.transactions

import com.munzenberger.money.core.transaction.TransactionType
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.desktop.accounts.AccountConverter
import com.munzenberger.money.desktop.components.FilterComboBox
import com.munzenberger.money.desktop.components.DateConverter
import com.munzenberger.money.desktop.components.FormFooter
import com.munzenberger.money.desktop.components.FormGrid
import com.munzenberger.money.desktop.components.LoadStateContainer
import com.munzenberger.money.desktop.components.errorLabel
import com.munzenberger.money.desktop.components.setError
import com.munzenberger.money.desktop.components.setShown
import com.munzenberger.money.desktop.components.setTextIfChanged
import com.munzenberger.money.desktop.components.smallProgressIndicator
import com.munzenberger.money.desktop.components.withError
import com.munzenberger.money.desktop.components.withProgress
import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.register.decreaseTitle
import com.munzenberger.money.desktop.register.increaseTitle
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.register.RegisterAmountColumns
import com.munzenberger.money.presentation.register.registerAmountColumns
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.SaveState
import com.munzenberger.money.presentation.state.loadedOrEmpty
import com.munzenberger.money.presentation.state.loadedOrNull
import com.munzenberger.money.presentation.transactions.EntryCategoryError
import com.munzenberger.money.presentation.transactions.TransactionCategoryFormatter
import com.munzenberger.money.presentation.transactions.TransactionDetailsUiState
import com.munzenberger.money.presentation.transactions.TransactionDetailsViewModel
import com.munzenberger.money.presentation.transactions.TransactionEntryInput
import com.munzenberger.money.presentation.transactions.total
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.scene.control.Button
import javafx.scene.control.ButtonBar
import javafx.scene.control.CheckBox
import javafx.scene.control.ComboBox
import javafx.scene.control.DatePicker
import javafx.scene.control.Label
import javafx.scene.control.RadioButton
import javafx.scene.control.TextField
import javafx.scene.control.ToggleGroup
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.scene.layout.StackPane
import javafx.scene.layout.VBox
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.parameter.parametersOf

/** Adds a new transaction at [Route.NewTransaction], or edits an existing one at [Route.TransactionDetails]. */
class TransactionDetailsScreen(scope: ScreenScope, route: Route.TransactionFormRoute) :
    VBox(Spacing.CONTROL_SPACING),
    KoinComponent {
    private val viewModel: TransactionDetailsViewModel = scope.viewModel { parametersOf(route) }

    // Formats the categories as the ViewModel matches them, so text picked from the list selects that category.
    private val categoryFormatter: TransactionCategoryFormatter by inject()

    // Choosing the account the state already has, as render does, leaves the ViewModel's account unchanged.
    private val accountComboBox = ComboBox<Account>().apply {
        converter = AccountConverter
        setOnAction { value?.let(viewModel::onAccountChange) }
    }

    // Setting the date the state already has, as render does, leaves the ViewModel's date unchanged. Clearing the text
    // puts back the state's date, since the form always has one.
    private val datePicker = DatePicker().apply {
        converter = DateConverter
        valueProperty().addListener { _, _, date ->
            if (date != null) {
                viewModel.onDateChange(date.toKotlinLocalDate())
            } else {
                value = viewModel.state.value.date.toJavaLocalDate()
            }
        }
    }

    // Titled for the selected account's type, as the register's amount columns are, and in the same order.
    private val decreaseRadioButton = RadioButton().apply { userData = TransactionType.Decrease }
    private val increaseRadioButton = RadioButton().apply { userData = TransactionType.Increase }

    // Selecting the type the state already has, as render does, leaves the ViewModel's type unchanged.
    private val typeToggleGroup = ToggleGroup().apply {
        toggles.setAll(decreaseRadioButton, increaseRadioButton)
        selectedToggleProperty().addListener { _, _, toggle ->
            (toggle?.userData as? TransactionType)?.let(viewModel::onTypeChange)
        }
    }

    private val typeRadioButtons = VBox(Spacing.CONTROL_SPACING, decreaseRadioButton, increaseRadioButton)

    private val numberField = TextField().apply {
        maxWidth = NUMBER_MAX_WIDTH
        textProperty().addListener { _, _, number -> viewModel.onNumberChange(number) }
    }

    // Holds the payees' names, so the user can pick an existing payee or type a new one. The ViewModel matches the text
    // to an existing payee, so picking one from the list, which sets the text, selects that payee. Typing filters the
    // list to the payees whose names contain the text.
    private val payeeComboBox = FilterComboBox().apply {
        maxWidth = Double.MAX_VALUE
        editor.textProperty().addListener { _, _, payeeName -> viewModel.onPayeeNameChange(payeeName) }
    }

    private val payeesProgress = smallProgressIndicator()

    // Holds the categories' and transfer accounts' text, so the user can pick one or type a new category's name. The
    // ViewModel matches the text to a category, so picking one from the list, which sets the text, selects that
    // category. It edits the only entry, and is read-only when the transaction is split, so the text render sets for a
    // split changes nothing. Typing filters the list to the categories whose text contains it.
    private val categoryComboBox = FilterComboBox().apply {
        maxWidth = Double.MAX_VALUE
        promptText = strings.getString("required_prompt")
        editor.textProperty().addListener { _, _, categoryText ->
            viewModel.state.value.singleEntry?.let { viewModel.onEntryCategoryChange(it.key, categoryText) }
        }
    }

    private val splitButton = Button(strings.getString("split_button_title")).apply {
        setOnAction { viewModel.onSplitClick() }
    }

    // The combo box takes the width the split button and progress indicator leave it.
    private val categoryRow = HBox(Spacing.CONTROL_SPACING, categoryComboBox, splitButton).apply {
        alignment = Pos.CENTER_LEFT
        HBox.setHgrow(categoryComboBox, Priority.ALWAYS)
    }

    private val categoriesProgress = smallProgressIndicator()

    // Like the category field, it edits the only entry, and is read-only when the transaction is split, so the total
    // render sets for a split changes nothing.
    private val amountField = TextField().apply {
        maxWidth = AMOUNT_MAX_WIDTH
        promptText = strings.getString("required_prompt")
        textProperty().addListener { _, _, amountText ->
            viewModel.state.value.singleEntry?.let { viewModel.onEntryAmountChange(it.key, amountText) }
        }
        focusedProperty().addListener { _, _, focused ->
            if (!focused) viewModel.state.value.singleEntry?.let { viewModel.onEntryAmountFocusLost(it.key) }
        }
    }

    // Says which amount isn't valid: the only entry's, or one of the split's.
    private val amountError = errorLabel()

    // The transaction's own memo, not its entries'.
    private val memoField = TextField().apply {
        textProperty().addListener { _, _, memo -> viewModel.onMemoChange(memo) }
    }

    // Says why there's no category: the categories failed to load, or one isn't chosen for the only entry or the split.
    private val categoriesError = errorLabel()

    // Setting the value the state already has, as render does, leaves the ViewModel's value unchanged.
    private val clearedCheckBox = CheckBox(strings.getString("transaction_cleared_label")).apply {
        selectedProperty().addListener { _, _, isCleared -> viewModel.onClearedChange(isCleared) }
    }

    // Takes the checkbox's place for a reconciled transaction, whose status only reconciling it can change.
    private val reconciledLabel = Label(strings.getString("transaction_reconciled_value"))

    private val statusField = StackPane(clearedCheckBox, reconciledLabel).apply {
        alignment = Pos.CENTER_LEFT
    }

    private val payeesError = errorLabel(strings.getString("payees_load_error_message"))

    private val accountsProgress = smallProgressIndicator()

    // Says why there's no account: the accounts failed to load, or one isn't chosen.
    private val accountsError = errorLabel()

    private val fields = FormGrid().apply {
        addField(
            strings.getString("transaction_account_label"),
            accountComboBox,
            accountComboBox.withProgress(accountsProgress).withError(accountsError),
        )
        // A radio button's text has no padding of its own, so its label takes none either.
        addField(
            strings.getString("transaction_type_label"),
            decreaseRadioButton,
            typeRadioButtons,
            labelPadding = Insets.EMPTY,
        )
        addField(strings.getString("transaction_number_label"), numberField)
        addField(strings.getString("transaction_date_label"), datePicker)
        addField(
            strings.getString("transaction_payee_label"),
            payeeComboBox,
            payeeComboBox.withProgress(payeesProgress).withError(payeesError),
        )
        addField(
            strings.getString("transaction_category_label"),
            categoryComboBox,
            categoryRow.withProgress(categoriesProgress).withError(categoriesError),
        )
        addField(
            strings.getString("transaction_amount_label"),
            amountField,
            amountField.withError(amountError),
        )
        addField(strings.getString("transaction_memo_label"), memoField)
        // A checkbox's or label's text has no padding of its own, so its label takes none either.
        addField(
            strings.getString("transaction_status_label"),
            clearedCheckBox,
            statusField,
            labelPadding = Insets.EMPTY,
        )
    }

    private val saveError = errorLabel(strings.getString("save_transaction_error_message"))

    private val saveButton = Button(strings.getString("save_button_title")).apply {
        isDefaultButton = true
        ButtonBar.setButtonData(this, ButtonBar.ButtonData.OK_DONE)
        setOnAction { viewModel.onSaveClick() }
    }

    private val cancelButton = Button(strings.getString("cancel_button_title")).apply {
        isCancelButton = true
        ButtonBar.setButtonData(this, ButtonBar.ButtonData.CANCEL_CLOSE)
        setOnAction { viewModel.onBackClick() }
    }

    private val footer = FormFooter(fields, saveButton, cancelButton)

    // The fields take the form's extra height, so the save error and the footer stay at the bottom of the screen.
    private val form = VBox(Spacing.CONTROL_SPACING, fields, saveError, footer).apply {
        setVgrow(fields, Priority.ALWAYS)
    }

    private val content = LoadStateContainer(form, strings.getString("transaction_load_error_message")).apply {
        setVgrow(this, Priority.ALWAYS)
    }

    init {
        prefWidth = PREF_WIDTH
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(content)
        scope.collect(viewModel.state, ::render)
    }

    /** Goes back as Cancel does, unless the transaction is saving. */
    fun onCloseRequest() = viewModel.onBackClick()

    private fun render(state: TransactionDetailsUiState) {
        // A new transaction has nothing to load.
        content.setLoadState(state.existingTransaction ?: LoadState.Loaded(Unit))

        // The form is locked while saving, so what's saved is what's on screen.
        val isSaving = state.saveState == SaveState.Saving
        fields.isDisable = isSaving
        saveButton.isDisable = !state.canSave
        cancelButton.isDisable = isSaving
        footer.setProgressShown(isSaving)
        saveError.setShown(state.saveState == SaveState.Failed)

        renderAccount(state)
        datePicker.value = state.date.toJavaLocalDate()
        renderType(state)
        numberField.setTextIfChanged(state.number)
        renderPayee(state)
        renderCategory(state)
        renderAmount(state)
        memoField.setTextIfChanged(state.memo)
        renderStatus(state)
    }

    private fun renderAmount(state: TransactionDetailsUiState) {
        // A split's amounts are changed in its entries, so the field shows their total.
        val entry = state.singleEntry
        amountField.isEditable = entry != null
        amountField.setTextIfChanged(
            entry?.amountText ?: state.entries.loadedOrNull?.total()?.toString(asCurrency = false).orEmpty()
        )

        // A split's amounts are shown as errors in its entries, so the field only says one of them is. Only a split's
        // total can be too large, since a single amount that fits in a Money is its own total.
        val isEntryError = state.entries.loadedOrEmpty.any { it.isAmountError }
        val isError = isEntryError || state.isTotalError
        amountField.setError(isError)
        amountError.text = strings.getString(
            when {
                !isEntryError && state.isTotalError -> "transaction_total_error_message"
                entry != null -> "transaction_amount_error_message"
                else -> "transaction_split_amount_error_message"
            }
        )
        amountError.setShown(isError)
    }

    private fun renderCategory(state: TransactionDetailsUiState) {
        val categoryTexts = state.categories.loadedOrEmpty.map(categoryFormatter::format)
        if (categoryComboBox.allItems != categoryTexts) {
            categoryComboBox.allItems = categoryTexts
        }

        // A split's categories are changed in its entries, so the field only says it's split.
        val entry = state.singleEntry
        val isSplit = state.entries.loadedOrEmpty.size > 1
        categoryComboBox.isReadOnly = entry == null
        categoryComboBox.editor.setTextIfChanged(
            when {
                entry != null -> entry.categoryText
                isSplit -> strings.getString("register_split_value")
                else -> ""
            }
        )

        // The split edits the entries, so it can't open until they're loaded.
        splitButton.isDisable = state.entries !is LoadState.Loaded

        categoriesProgress.setShown(state.categories is LoadState.Loading)

        // A failed load leaves nothing to choose, so its message takes the place of the missing category's. A split's
        // categories are shown as errors in its entries, so the field only says one of them is.
        val isLoadError = state.categories is LoadState.Error
        val categoryError = state.entries.loadedOrEmpty.firstNotNullOfOrNull { it.categoryError }
        categoryComboBox.setError(isLoadError || categoryError != null)
        categoriesError.text = strings.getString(
            if (isLoadError) "categories_load_error_message" else categoryError.messageKey(isSplit = entry == null)
        )
        categoriesError.setShown(isLoadError || categoryError != null)
    }

    private fun renderStatus(state: TransactionDetailsUiState) {
        clearedCheckBox.isSelected = state.isCleared
        clearedCheckBox.setShown(!state.isReconciled)
        reconciledLabel.setShown(state.isReconciled)
    }

    // The field can still take a new payee's name while the existing payees load, or if they fail to.
    private fun renderPayee(state: TransactionDetailsUiState) {
        val payeeNames = state.payees.loadedOrEmpty.map { it.name }
        if (payeeComboBox.allItems != payeeNames) {
            payeeComboBox.allItems = payeeNames
        }
        payeeComboBox.editor.setTextIfChanged(state.payeeName)
        payeesProgress.setShown(state.payees is LoadState.Loading)
        payeesError.setShown(state.payees is LoadState.Error)
    }

    private fun renderType(state: TransactionDetailsUiState) {
        // Until an account is selected, the types take the titles for an account of any other type.
        val amountColumns = state.account?.registerAmountColumns ?: RegisterAmountColumns.Other
        decreaseRadioButton.text = amountColumns.decreaseTitle
        increaseRadioButton.text = amountColumns.increaseTitle
        typeToggleGroup.selectToggle(
            when (state.type) {
                TransactionType.Decrease -> decreaseRadioButton
                TransactionType.Increase -> increaseRadioButton
            }
        )
    }

    private fun renderAccount(state: TransactionDetailsUiState) {
        val accounts = state.accounts.loadedOrEmpty
        if (accountComboBox.items != accounts) {
            accountComboBox.items.setAll(accounts)
        }
        accountComboBox.value = state.account
        accountComboBox.isDisable = state.accounts is LoadState.Loading
        accountComboBox.promptText = if (state.accounts is LoadState.Loading) {
            strings.getString("loading_prompt")
        } else {
            null
        }
        accountsProgress.setShown(state.accounts is LoadState.Loading)

        // A failed load leaves nothing to choose, so its message takes the place of the missing account's.
        val isLoadError = state.accounts is LoadState.Error
        accountComboBox.setError(isLoadError || state.isAccountError)
        accountsError.text = strings.getString(
            if (isLoadError) "accounts_load_error_message" else "transaction_account_error_message"
        )
        accountsError.setShown(isLoadError || state.isAccountError)
    }

    private companion object {
        const val PREF_WIDTH = 500.0
        const val NUMBER_MAX_WIDTH = 150.0
        const val AMOUNT_MAX_WIDTH = 150.0
    }
}

/**
 * The key of the message for this category error, for the only entry's or, if [isSplit], one of the split's. A
 * missing category's message stands in for no error, since it's then hidden.
 */
private fun EntryCategoryError?.messageKey(isSplit: Boolean): String = when (this) {
    EntryCategoryError.TransferToOwnAccount ->
        if (isSplit) "transaction_split_own_account_error_message" else "transaction_own_account_error_message"
    EntryCategoryError.Missing, null ->
        if (isSplit) "transaction_split_category_error_message" else "transaction_category_error_message"
}

/** The transaction's only entry, or null while its entries aren't loaded or if it's split into more than one. */
private val TransactionDetailsUiState.singleEntry: TransactionEntryInput?
    get() = entries.loadedOrEmpty.singleOrNull()
