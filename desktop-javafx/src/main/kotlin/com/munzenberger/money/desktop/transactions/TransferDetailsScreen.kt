package com.munzenberger.money.desktop.transactions

import com.munzenberger.money.core.transaction.TransactionType
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.desktop.accounts.AccountConverter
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
import com.munzenberger.money.presentation.state.loadedOrEmpty
import com.munzenberger.money.presentation.transactions.TransferDetailsUiState
import com.munzenberger.money.presentation.transactions.TransferDetailsViewModel
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.scene.control.CheckBox
import javafx.scene.control.ComboBox
import javafx.scene.control.Label
import javafx.scene.control.RadioButton
import javafx.scene.control.TextField
import javafx.scene.control.ToggleGroup
import javafx.scene.layout.Priority
import javafx.scene.layout.StackPane
import javafx.scene.layout.VBox
import org.koin.core.parameter.parametersOf

/** The transfer details form, for the transfer entry at [Route.TransferDetails.transferEntryId]. */
class TransferDetailsScreen(
    scope: ScreenScope,
    route: Route.TransferDetails,
) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: TransferDetailsViewModel = scope.viewModel { parametersOf(route) }

    // Choosing the account the state already has, as render does, leaves the ViewModel's account unchanged.
    private val accountComboBox = ComboBox<Account>().apply {
        converter = AccountConverter
        setOnAction { value?.let(viewModel::onAccountChange) }
    }

    private val accountsProgress = smallProgressIndicator()

    private val accountsError = errorLabel(strings.getString("accounts_load_error_message"))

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

    private val amountField = TextField().apply {
        maxWidth = AMOUNT_MAX_WIDTH
        promptText = strings.getString("required_prompt")
        textProperty().addListener { _, _, amountText -> viewModel.onAmountChange(amountText) }
        focusedProperty().addListener { _, _, focused -> if (!focused) viewModel.onAmountFocusLost() }
    }

    private val amountError = errorLabel(strings.getString("transaction_amount_error_message"))

    private val memoField = TextField().apply {
        textProperty().addListener { _, _, memo -> viewModel.onMemoChange(memo) }
    }

    // Setting the value the state already has, as render does, leaves the ViewModel's value unchanged.
    private val clearedCheckBox = CheckBox(strings.getString("transaction_cleared_label")).apply {
        selectedProperty().addListener { _, _, isCleared -> viewModel.onClearedChange(isCleared) }
    }

    // Takes the checkbox's place for a reconciled transfer, whose status only reconciling it can change.
    private val reconciledLabel = Label(strings.getString("transaction_reconciled_value"))

    private val statusField = StackPane(clearedCheckBox, reconciledLabel).apply {
        alignment = Pos.CENTER_LEFT
    }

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

    // The fields take the form's extra height.
    private val form = VBox(Spacing.CONTROL_SPACING, fields).apply {
        setVgrow(fields, Priority.ALWAYS)
    }

    private val content = LoadStateContainer(form, strings.getString("transfer_load_error_message")).apply {
        setVgrow(this, Priority.ALWAYS)
    }

    init {
        prefWidth = PREF_WIDTH
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(content)
        scope.collect(viewModel.state, ::render)
    }

    private fun render(state: TransferDetailsUiState) {
        content.setLoadState(state.existingTransfer)
        renderAccount(state)
        renderType(state)
        numberField.setTextIfChanged(state.number)
        amountField.setTextIfChanged(state.amountText)
        amountField.setError(state.isAmountError)
        amountError.setShown(state.isAmountError)
        memoField.setTextIfChanged(state.memo)
        renderStatus(state)
    }

    private fun renderAccount(state: TransferDetailsUiState) {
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
        accountComboBox.setError(state.accounts is LoadState.Error)
        accountsError.setShown(state.accounts is LoadState.Error)
    }

    private fun renderType(state: TransferDetailsUiState) {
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

    private fun renderStatus(state: TransferDetailsUiState) {
        clearedCheckBox.isSelected = state.isCleared
        clearedCheckBox.setShown(!state.isReconciled)
        reconciledLabel.setShown(state.isReconciled)
    }

    private companion object {
        const val PREF_WIDTH = 500.0
        const val NUMBER_MAX_WIDTH = 150.0
        const val AMOUNT_MAX_WIDTH = 150.0
    }
}
