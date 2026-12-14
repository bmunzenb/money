package com.munzenberger.money.desktop.payees

import com.munzenberger.money.desktop.components.AccountBalanceView
import com.munzenberger.money.desktop.components.CaptionedScreenHeader
import com.munzenberger.money.desktop.components.ScreenHeading
import com.munzenberger.money.desktop.components.errorLabel
import com.munzenberger.money.desktop.components.smallProgressIndicator
import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.payees.PayeeRegisterUiState
import com.munzenberger.money.presentation.payees.PayeeRegisterViewModel
import com.munzenberger.money.presentation.preferences.UserPreferences
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.loadedOrEmpty
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.scene.control.Button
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
 * A payee's details, headed by the payee's name, with a button to see the payee's settings, a table of the payee's
 * register entries, and the total of the entries below it. Double-clicking an entry opens its transaction's details.
 */
class PayeeRegisterScreen(
    scope: ScreenScope,
    route: Route.PayeeRegister,
) : VBox(Spacing.CONTROL_SPACING), KoinComponent {
    private val viewModel: PayeeRegisterViewModel = scope.viewModel { parametersOf(route) }

    private val preferences: UserPreferences by inject()

    private val headingProgress = smallProgressIndicator()

    private val heading = ScreenHeading("")

    private val headingError = errorLabel(strings.getString("payee_load_error_message"))

    // Below the caption naming the screen's kind, holds the progress indicator while the payee loads, its name once
    // it has, or the error message if it can't be loaded or no longer exists.
    private val header = CaptionedScreenHeader(strings.getString("payee_register_caption"))

    private val payeeSettingsButton = Button(strings.getString("payee_settings_button_title")).apply {
        isDisable = true
        setOnAction { viewModel.onPayeeSettingsClick() }
    }

    // Pushes the button to the end of the row.
    private val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }

    private val controls = HBox(Spacing.CONTROL_SPACING).apply {
        alignment = Pos.CENTER_LEFT
        children.setAll(spacer, payeeSettingsButton)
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
    private val registerTable = PayeeRegisterTable(
        preferences,
        onEntryClick = { entry -> viewModel.onTransactionClick(entry.transactionId) },
        onAccountClick = viewModel::onAccountClick,
        onCategoryClick = viewModel::onCategoryClick,
    ).apply {
        setVgrow(this, Priority.ALWAYS)
    }

    // Stays at the bottom of the screen, since the table above it takes the rest of the height. Its labels inherit the
    // bold font.
    private val registerTotal = AccountBalanceView(strings.getString("payee_register_total_label")).apply {
        styleClass += "total-balance"
    }

    init {
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(header, controls, registerTable, registerTotal)
        scope.collect(viewModel.state, ::render)
    }

    private fun render(state: PayeeRegisterUiState) {
        val headerContent = when (val payee = state.payee) {
            LoadState.Loading -> headingProgress
            LoadState.Error -> headingError
            is LoadState.Loaded -> heading.apply { text = payee.value.name }
        }
        header.show(headerContent)

        payeeSettingsButton.isDisable = !state.canOpenPayeeSettings

        registerTable.placeholder = when (state.register) {
            LoadState.Loading -> loadingProgress
            LoadState.Error -> loadErrorMessage
            is LoadState.Loaded -> emptyMessage
        }
        registerTable.show(state.register.loadedOrEmpty)

        registerTotal.render(state.total)
    }
}
