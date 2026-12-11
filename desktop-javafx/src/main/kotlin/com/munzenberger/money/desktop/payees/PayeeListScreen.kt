package com.munzenberger.money.desktop.payees

import com.munzenberger.money.desktop.components.ScreenHeading
import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.payees.PayeeListUiState
import com.munzenberger.money.presentation.payees.PayeeListViewModel
import javafx.geometry.Insets
import javafx.scene.layout.VBox

/** Lists the payees. */
class PayeeListScreen(scope: ScreenScope) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: PayeeListViewModel = scope.viewModel()

    private val heading = ScreenHeading(strings.getString("payee_list_title"))

    init {
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(heading)
        scope.collect(viewModel.state, ::render)
    }

    @Suppress("UnusedParameter")
    private fun render(state: PayeeListUiState) {
        // The screen's content will render the state here.
    }
}
