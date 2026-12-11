package com.munzenberger.money.desktop.payees

import com.munzenberger.money.desktop.components.ScreenHeading
import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.payees.PayeeListUiState
import com.munzenberger.money.presentation.payees.PayeeListViewModel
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

/** Lists the payees, with a heading and a row of controls to add a new one. */
class PayeeListScreen(scope: ScreenScope) : VBox(Spacing.CONTROL_SPACING), KoinComponent {
    private val viewModel: PayeeListViewModel = scope.viewModel()

    private val preferences: UserPreferences by inject()

    private val heading = ScreenHeading(strings.getString("payee_list_title"))

    private val newPayeeButton = Button(strings.getString("new_payee_button_title")).apply {
        setOnAction { viewModel.onAddPayeeClick() }
    }

    // Pushes the new payee button to the end of the row.
    private val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }

    private val controls = HBox(Spacing.CONTROL_SPACING).apply {
        alignment = Pos.CENTER_LEFT
        children.setAll(spacer, newPayeeButton)
    }

    // The table's placeholder while the payees load.
    private val loadingProgress = ProgressIndicator()

    // The table's placeholder when the payees fail to load.
    private val loadErrorMessage = Label(strings.getString("payee_list_load_error_message")).apply {
        styleClass += "error-message"
        isWrapText = true
    }

    // The table's placeholder when the payees have loaded with none.
    private val emptyMessage = Label(strings.getString("payee_list_empty_message"))

    private val payeeTable = PayeeListTable(
        preferences = preferences,
        onPayeeClick = viewModel::onPayeeClick,
        onPayeeSettingsClick = viewModel::onPayeeSettingsClick,
    ).apply {
        setVgrow(this, Priority.ALWAYS)
    }

    init {
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(heading, controls, payeeTable)
        scope.collect(viewModel.state, ::render)
    }

    private fun render(state: PayeeListUiState) {
        payeeTable.placeholder = when (state.payees) {
            LoadState.Loading -> loadingProgress
            LoadState.Error -> loadErrorMessage
            is LoadState.Loaded -> emptyMessage
        }
        payeeTable.show(state.payees.loadedOrEmpty)
    }
}
