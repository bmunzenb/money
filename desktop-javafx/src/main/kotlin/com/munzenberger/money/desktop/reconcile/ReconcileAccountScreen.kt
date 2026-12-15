package com.munzenberger.money.desktop.reconcile

import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.reconcile.ReconcileAccountUiState
import com.munzenberger.money.presentation.reconcile.ReconcileAccountViewModel
import javafx.geometry.Insets
import javafx.scene.layout.VBox
import org.koin.core.parameter.parametersOf

/** Reconciles an account against a statement, at [Route.ReconcileAccount]. It has no content yet. */
class ReconcileAccountScreen(scope: ScreenScope, route: Route.ReconcileAccount) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: ReconcileAccountViewModel = scope.viewModel { parametersOf(route) }

    init {
        padding = Insets(Spacing.SCREEN_PADDING)
        scope.collect(viewModel.state, ::render)
    }

    @Suppress("UNUSED_PARAMETER") // Nothing to render yet.
    private fun render(state: ReconcileAccountUiState) = Unit
}
