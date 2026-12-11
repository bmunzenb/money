package com.munzenberger.money.desktop.payees

import com.munzenberger.money.desktop.components.ScreenHeading
import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.payees.PayeeListUiState
import com.munzenberger.money.presentation.payees.PayeeListViewModel
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.scene.control.Button
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.scene.layout.Region
import javafx.scene.layout.VBox

/** Lists the payees, with a heading and a row of controls to add a new one. */
class PayeeListScreen(scope: ScreenScope) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: PayeeListViewModel = scope.viewModel()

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

    init {
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(heading, controls)
        scope.collect(viewModel.state, ::render)
    }

    @Suppress("UnusedParameter")
    private fun render(state: PayeeListUiState) {
        // The screen's content will render the state here.
    }
}
