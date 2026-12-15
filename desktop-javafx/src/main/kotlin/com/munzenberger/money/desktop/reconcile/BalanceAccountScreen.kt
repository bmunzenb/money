package com.munzenberger.money.desktop.reconcile

import com.munzenberger.money.desktop.components.DateConverter
import com.munzenberger.money.desktop.components.FormFooter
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
import com.munzenberger.money.presentation.reconcile.BalanceAccountUiState
import com.munzenberger.money.presentation.reconcile.BalanceAccountViewModel
import com.munzenberger.money.presentation.state.SaveState
import javafx.geometry.Insets
import javafx.scene.control.Button
import javafx.scene.control.ButtonBar
import javafx.scene.control.DatePicker
import javafx.scene.control.TextField
import javafx.scene.layout.Priority
import javafx.scene.layout.VBox
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import org.koin.core.parameter.parametersOf

/** Begins balancing an account against its current statement, at [Route.BalanceAccount]. */
class BalanceAccountScreen(scope: ScreenScope, route: Route.BalanceAccount) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: BalanceAccountViewModel = scope.viewModel { parametersOf(route) }

    // Setting the date the state already has, as render does, leaves the ViewModel's date unchanged. Clearing the text
    // puts back the state's date, since the statement always has one.
    private val closingDatePicker = DatePicker().apply {
        converter = DateConverter
        valueProperty().addListener { _, _, date ->
            if (date != null) {
                viewModel.onClosingDateChange(date.toKotlinLocalDate())
            } else {
                value = viewModel.state.value.closingDate?.toJavaLocalDate()
            }
        }
    }

    // Each balance field reformats its amount, or shows it as invalid, once the user leaves it.
    private val startingBalanceField = TextField().apply {
        textProperty().addListener { _, _, balance -> viewModel.onStartingBalanceChange(balance) }
        focusedProperty().addListener { _, _, focused -> if (!focused) viewModel.onStartingBalanceFocusLost() }
        maxWidth = BALANCE_FIELD_MAX_WIDTH
    }

    private val startingBalanceError = errorLabel(strings.getString("statement_balance_error_message"))

    private val endingBalanceField = TextField().apply {
        textProperty().addListener { _, _, balance -> viewModel.onEndingBalanceChange(balance) }
        focusedProperty().addListener { _, _, focused -> if (!focused) viewModel.onEndingBalanceFocusLost() }
        maxWidth = BALANCE_FIELD_MAX_WIDTH
    }

    private val endingBalanceError = errorLabel(strings.getString("statement_balance_error_message"))

    private val fields = FormGrid().apply {
        addField(strings.getString("statement_date_label"), closingDatePicker)
        addField(
            strings.getString("statement_opening_balance_label"),
            startingBalanceField,
            startingBalanceField.withError(startingBalanceError),
        )
        addField(
            strings.getString("statement_closing_balance_label"),
            endingBalanceField,
            endingBalanceField.withError(endingBalanceError),
        )
    }

    private val continueError = errorLabel(strings.getString("start_reconciliation_error_message"))

    private val continueButton = Button(strings.getString("continue_button_title")).apply {
        isDefaultButton = true
        ButtonBar.setButtonData(this, ButtonBar.ButtonData.OK_DONE)
        setOnAction { viewModel.onContinueClick() }
    }

    private val cancelButton = Button(strings.getString("cancel_button_title")).apply {
        isCancelButton = true
        ButtonBar.setButtonData(this, ButtonBar.ButtonData.CANCEL_CLOSE)
        setOnAction { viewModel.onBackClick() }
    }

    private val footer = FormFooter(fields, continueButton, cancelButton)

    // The fields take the form's extra height, so the error and the footer stay at the bottom of the screen.
    private val form = VBox(Spacing.CONTROL_SPACING, fields, continueError, footer).apply {
        setVgrow(fields, Priority.ALWAYS)
    }

    // Shows the form once the statement loads.
    private val content = LoadStateContainer(form, strings.getString("statement_load_error_message")).apply {
        setVgrow(this, Priority.ALWAYS)
    }

    init {
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(content)
        scope.collect(viewModel.state, ::render)
    }

    /** Goes back as Cancel does, unless the statement is saving. */
    fun onCloseRequest() = viewModel.onBackClick()

    private fun render(state: BalanceAccountUiState) {
        content.setLoadState(state.currentStatement)

        // The form is locked while saving, so what's saved is what's on screen.
        val isSaving = state.saveState == SaveState.Saving
        fields.isDisable = isSaving
        continueButton.isDisable = !state.canContinue
        cancelButton.isDisable = isSaving
        footer.setProgressShown(isSaving)
        continueError.setShown(state.saveState == SaveState.Failed)

        closingDatePicker.value = state.closingDate?.toJavaLocalDate()
        startingBalanceField.setTextIfChanged(state.startingBalance)
        startingBalanceField.setError(state.isStartingBalanceError)
        startingBalanceError.setShown(state.isStartingBalanceError)
        endingBalanceField.setTextIfChanged(state.endingBalance)
        endingBalanceField.setError(state.isEndingBalanceError)
        endingBalanceError.setShown(state.isEndingBalanceError)
    }

    private companion object {
        const val BALANCE_FIELD_MAX_WIDTH = 150.0
    }
}
