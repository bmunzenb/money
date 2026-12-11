package com.munzenberger.money.desktop.payees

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
import com.munzenberger.money.presentation.state.LoadState
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.scene.control.Button
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.scene.layout.Region
import javafx.scene.layout.VBox
import org.koin.core.parameter.parametersOf

/** A payee's details, headed by the payee's name, with a button to see the payee's settings. */
class PayeeRegisterScreen(
    scope: ScreenScope,
    route: Route.PayeeRegister,
) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: PayeeRegisterViewModel = scope.viewModel { parametersOf(route) }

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

    init {
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(header, controls)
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
    }
}
