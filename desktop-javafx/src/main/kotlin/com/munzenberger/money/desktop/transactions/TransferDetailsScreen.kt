package com.munzenberger.money.desktop.transactions

import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.transactions.TransferDetailsViewModel
import javafx.geometry.Insets
import javafx.scene.layout.VBox
import org.koin.core.parameter.parametersOf

/** The transfer details form, for the transfer entry at [Route.TransferDetails.transferEntryId]. Empty for now. */
class TransferDetailsScreen(
    scope: ScreenScope,
    route: Route.TransferDetails,
) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: TransferDetailsViewModel = scope.viewModel { parametersOf(route) }

    init {
        padding = Insets(Spacing.SCREEN_PADDING)
    }
}
