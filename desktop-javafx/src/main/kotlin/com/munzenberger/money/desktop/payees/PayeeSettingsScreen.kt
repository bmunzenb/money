package com.munzenberger.money.desktop.payees

import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.payees.PayeeSettingsUiState
import com.munzenberger.money.presentation.payees.PayeeSettingsViewModel
import javafx.geometry.Insets
import javafx.scene.layout.VBox
import org.koin.core.parameter.parametersOf

/** Adds a new payee at [Route.NewPayee], or edits an existing one at [Route.PayeeSettings]. Blank for now. */
class PayeeSettingsScreen(scope: ScreenScope, route: Route.PayeeFormRoute) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: PayeeSettingsViewModel = scope.viewModel { parametersOf(route) }

    init {
        padding = Insets(Spacing.SCREEN_PADDING)

        scope.collect(viewModel.state, ::render)
    }

    private fun render(state: PayeeSettingsUiState) = Unit

    fun onCloseRequest() = viewModel.onBackClick()
}
