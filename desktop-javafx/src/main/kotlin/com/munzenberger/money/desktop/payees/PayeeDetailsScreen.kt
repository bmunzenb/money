package com.munzenberger.money.desktop.payees

import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.payees.PayeeDetailsUiState
import com.munzenberger.money.presentation.payees.PayeeDetailsViewModel
import javafx.geometry.Insets
import javafx.scene.layout.VBox
import org.koin.core.parameter.parametersOf

/** A payee's details, shown blank for now. */
class PayeeDetailsScreen(
    scope: ScreenScope,
    route: Route.PayeeDetails,
) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: PayeeDetailsViewModel = scope.viewModel { parametersOf(route) }

    init {
        padding = Insets(Spacing.SCREEN_PADDING)
        scope.collect(viewModel.state, ::render)
    }

    @Suppress("UnusedParameter") // The screen's content will render the state once it exists.
    private fun render(state: PayeeDetailsUiState) = Unit
}
