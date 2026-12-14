package com.munzenberger.money.desktop.register

import com.munzenberger.money.core.register.RegisterDateFilter
import com.munzenberger.money.core.register.RegisterStatusFilter
import com.munzenberger.money.data.api.register.AccountRegisterEntry
import com.munzenberger.money.desktop.components.AccountBalanceView
import com.munzenberger.money.desktop.components.CaptionedScreenHeader
import com.munzenberger.money.desktop.components.ScreenHeading
import com.munzenberger.money.desktop.components.errorLabel
import com.munzenberger.money.desktop.components.smallProgressIndicator
import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.preferences.UserPreferences
import com.munzenberger.money.presentation.register.AccountRegisterUiState
import com.munzenberger.money.presentation.register.AccountRegisterViewModel
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.loadedOrEmpty
import com.munzenberger.money.presentation.state.loadedOrNull
import com.munzenberger.money.presentation.state.map
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.scene.control.Button
import javafx.scene.control.ComboBox
import javafx.scene.control.Label
import javafx.scene.control.ProgressIndicator
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.scene.layout.Region
import javafx.scene.layout.VBox
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.parameter.parametersOf

/**
 * An account's register, headed by the account's name, with a row of controls to filter its entries by status and
 * date, add a transaction, balance the account, and see the account's settings, a table of its entries, and the
 * account's balance below them.
 */
class AccountRegisterScreen(
    scope: ScreenScope,
    route: Route.AccountRegister,
) : VBox(Spacing.CONTROL_SPACING), KoinComponent {
    private val viewModel: AccountRegisterViewModel = scope.viewModel { parametersOf(route) }

    private val preferences: UserPreferences by inject()

    private val headingProgress = smallProgressIndicator()

    private val heading = ScreenHeading("")

    private val headingError = errorLabel(strings.getString("account_load_error_message"))

    // Below the caption naming the screen's kind, holds the progress indicator while the account loads, its name once
    // it has, or the error message if it can't be loaded or no longer exists.
    private val header = CaptionedScreenHeader(strings.getString("account_register_caption"))

    // Choosing the filter the state already has, as render does, leaves the ViewModel's filter unchanged.
    private val statusFilterComboBox = ComboBox<RegisterStatusFilter>().apply {
        items.setAll(RegisterStatusFilter.entries)
        converter = RegisterStatusFilterConverter
        setOnAction { value?.let(viewModel::onStatusFilterChange) }
    }

    private val statusFilterLabel = Label(strings.getString("register_status_filter_label")).apply {
        labelFor = statusFilterComboBox
    }

    private val dateFilterComboBox = ComboBox<RegisterDateFilter>().apply {
        items.setAll(RegisterDateFilter.entries)
        converter = RegisterDateFilterConverter
        setOnAction { value?.let(viewModel::onDateFilterChange) }
    }

    private val dateFilterLabel = Label(strings.getString("register_date_filter_label")).apply {
        labelFor = dateFilterComboBox
    }

    private val newTransactionButton = Button(strings.getString("new_transaction_button_title")).apply {
        isDisable = true
        setOnAction { viewModel.onNewTransactionClick() }
    }

    private val balanceAccountButton = Button(strings.getString("balance_account_button_title")).apply {
        isDisable = true
        setOnAction { viewModel.onBalanceAccountClick() }
    }

    private val accountSettingsButton = Button(strings.getString("account_settings_button_title")).apply {
        isDisable = true
        setOnAction { viewModel.onAccountSettingsClick() }
    }

    // Pushes the buttons to the end of the row.
    private val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }

    private val controls = HBox(Spacing.CONTROL_SPACING).apply {
        alignment = Pos.CENTER_LEFT
        children.setAll(
            statusFilterLabel,
            statusFilterComboBox,
            dateFilterLabel,
            dateFilterComboBox,
            spacer,
            newTransactionButton,
            balanceAccountButton,
            accountSettingsButton,
        )
    }

    // The table's placeholder while the entries load.
    private val loadingProgress = ProgressIndicator()

    // The table's placeholder when the entries fail to load.
    private val loadErrorMessage = errorLabel(strings.getString("register_load_error_message")).apply {
        isWrapText = true
    }

    // The table's placeholder when the entries have loaded and there are none.
    private val emptyMessage = Label(strings.getString("register_empty_message"))

    // Takes the rest of the screen's height.
    private val registerTable = AccountRegisterTable(
        preferences,
        onEntryClick = { entry ->
            when (entry) {
                is AccountRegisterEntry.Transaction -> viewModel.onTransactionClick(entry.transactionId)
                is AccountRegisterEntry.Transfer -> viewModel.onTransferClick(entry.transferEntryId)
            }
        },
        onDeleteTransactionClick = viewModel::onDeleteTransactionClick,
        onTransferTransactionClick = viewModel::onTransactionClick,
        onPayeeClick = viewModel::onPayeeClick,
        onAccountClick = viewModel::onAccountClick,
        onCategoryClick = viewModel::onCategoryClick,
    ).apply {
        setVgrow(this, Priority.ALWAYS)
    }

    // Stays at the bottom of the screen, since the table above it takes the rest of the height. Its labels inherit the
    // bold font.
    private val accountBalance = AccountBalanceView(strings.getString("register_balance_label")).apply {
        styleClass += "total-balance"
    }

    private val deleteTransactionAlert = DeleteTransactionAlert(
        onConfirm = viewModel::onDeleteTransactionConfirm,
        onDismiss = viewModel::onDeleteTransactionDismiss,
    )

    init {
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(header, controls, registerTable, accountBalance)
        scope.collect(viewModel.state, ::render)
    }

    private fun render(state: AccountRegisterUiState) {
        val register = state.register
        val headerContent = when (register) {
            LoadState.Loading -> headingProgress
            LoadState.Error -> headingError
            is LoadState.Loaded -> heading.apply { text = register.value.account.name }
        }
        header.show(headerContent)

        statusFilterComboBox.value = state.statusFilter
        dateFilterComboBox.value = state.dateFilter

        newTransactionButton.isDisable = !state.canAddTransaction
        balanceAccountButton.isDisable = !state.canBalanceAccount
        accountSettingsButton.isDisable = !state.canOpenAccountSettings

        registerTable.placeholder = when (register) {
            LoadState.Loading -> loadingProgress
            LoadState.Error -> loadErrorMessage
            is LoadState.Loaded -> emptyMessage
        }
        registerTable.show(
            entries = register.map { it.entries }.loadedOrEmpty,
            amountColumns = state.amountColumns.loadedOrNull,
            balanceOwed = state.showsBalanceOwed.loadedOrNull,
        )

        accountBalance.render(state.balance)

        deleteTransactionAlert.render(state.pendingDeletion, scene?.window)
    }
}
