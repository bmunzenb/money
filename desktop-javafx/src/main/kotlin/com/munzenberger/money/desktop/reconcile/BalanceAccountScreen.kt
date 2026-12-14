package com.munzenberger.money.desktop.reconcile

import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.reconcile.BalanceAccountUiState
import com.munzenberger.money.presentation.reconcile.BalanceAccountViewModel
import com.munzenberger.money.presentation.navigation.Route
import javafx.geometry.Insets
import javafx.scene.layout.VBox
import org.koin.core.parameter.parametersOf

/** Begins balancing an account against a statement, at [Route.BalanceAccount]. It has no content yet. */
class BalanceAccountScreen(scope: ScreenScope, route: Route.BalanceAccount) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: BalanceAccountViewModel = scope.viewModel { parametersOf(route) }

    init {
        prefWidth = PREF_WIDTH
        padding = Insets(Spacing.SCREEN_PADDING)
        scope.collect(viewModel.state, ::render)
    }

    /** Goes back from the dialog when its window is closed. */
    fun onCloseRequest() = viewModel.onBackClick()

    @Suppress("UNUSED_PARAMETER") // Nothing to render yet.
    private fun render(state: BalanceAccountUiState) = Unit

    private companion object {
        const val PREF_WIDTH = 500.0
    }
}
