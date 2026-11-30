package com.munzenberger.money.desktop.transactions

import com.munzenberger.money.desktop.components.FormGrid
import com.munzenberger.money.desktop.components.LoadStateContainer
import com.munzenberger.money.desktop.components.errorLabel
import com.munzenberger.money.desktop.components.setError
import com.munzenberger.money.desktop.components.setShown
import com.munzenberger.money.desktop.components.setTextIfChanged
import com.munzenberger.money.desktop.components.withError
import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.transactions.TransferDetailsUiState
import com.munzenberger.money.presentation.transactions.TransferDetailsViewModel
import javafx.geometry.Insets
import javafx.scene.control.TextField
import javafx.scene.layout.Priority
import javafx.scene.layout.VBox
import org.koin.core.parameter.parametersOf

/** The transfer details form, for the transfer entry at [Route.TransferDetails.transferEntryId]. */
class TransferDetailsScreen(
    scope: ScreenScope,
    route: Route.TransferDetails,
) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: TransferDetailsViewModel = scope.viewModel { parametersOf(route) }

    private val numberField = TextField().apply {
        maxWidth = NUMBER_MAX_WIDTH
        textProperty().addListener { _, _, number -> viewModel.onNumberChange(number) }
    }

    private val amountField = TextField().apply {
        maxWidth = AMOUNT_MAX_WIDTH
        promptText = strings.getString("required_prompt")
        textProperty().addListener { _, _, amountText -> viewModel.onAmountChange(amountText) }
        focusedProperty().addListener { _, _, focused -> if (!focused) viewModel.onAmountFocusLost() }
    }

    private val amountError = errorLabel(strings.getString("transaction_amount_error_message"))

    private val memoField = TextField().apply {
        textProperty().addListener { _, _, memo -> viewModel.onMemoChange(memo) }
    }

    private val fields = FormGrid().apply {
        addField(strings.getString("transaction_number_label"), numberField)
        addField(
            strings.getString("transaction_amount_label"),
            amountField,
            amountField.withError(amountError),
        )
        addField(strings.getString("transaction_memo_label"), memoField)
    }

    // The fields take the form's extra height.
    private val form = VBox(Spacing.CONTROL_SPACING, fields).apply {
        setVgrow(fields, Priority.ALWAYS)
    }

    private val content = LoadStateContainer(form, strings.getString("transfer_load_error_message")).apply {
        setVgrow(this, Priority.ALWAYS)
    }

    init {
        prefWidth = PREF_WIDTH
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(content)
        scope.collect(viewModel.state, ::render)
    }

    private fun render(state: TransferDetailsUiState) {
        content.setLoadState(state.existingTransfer)
        numberField.setTextIfChanged(state.number)
        amountField.setTextIfChanged(state.amountText)
        amountField.setError(state.isAmountError)
        amountError.setShown(state.isAmountError)
        memoField.setTextIfChanged(state.memo)
    }

    private companion object {
        const val PREF_WIDTH = 500.0
        const val NUMBER_MAX_WIDTH = 150.0
        const val AMOUNT_MAX_WIDTH = 150.0
    }
}
