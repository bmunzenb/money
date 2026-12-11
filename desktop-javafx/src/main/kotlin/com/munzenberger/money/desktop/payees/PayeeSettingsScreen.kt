package com.munzenberger.money.desktop.payees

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
import com.munzenberger.money.presentation.payees.PayeeSettingsUiState
import com.munzenberger.money.presentation.payees.PayeeSettingsViewModel
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.SaveState
import javafx.geometry.Insets
import javafx.scene.control.Button
import javafx.scene.control.ButtonBar
import javafx.scene.control.TextArea
import javafx.scene.control.TextField
import javafx.scene.layout.Priority
import javafx.scene.layout.VBox
import org.koin.core.parameter.parametersOf

/** Adds a new payee at [Route.NewPayee], or edits an existing one at [Route.PayeeSettings]. */
class PayeeSettingsScreen(scope: ScreenScope, route: Route.PayeeFormRoute) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: PayeeSettingsViewModel = scope.viewModel { parametersOf(route) }

    private val nameField = TextField().apply {
        promptText = strings.getString("required_prompt")
        textProperty().addListener { _, _, name -> viewModel.onNameChange(name) }
    }

    private val nameError = errorLabel(strings.getString("payee_name_error_message"))

    private val commentsArea = TextArea().apply {
        isWrapText = true
        prefRowCount = COMMENTS_ROW_COUNT
        textProperty().addListener { _, _, memo -> viewModel.onMemoChange(memo) }
    }

    private val fields = FormGrid().apply {
        addField(strings.getString("payee_name_label"), nameField, nameField.withError(nameError))
        addField(strings.getString("comments_label"), commentsArea)
    }

    private val saveError = errorLabel(strings.getString("save_payee_error_message"))

    private val saveButton = Button(strings.getString("save_button_title")).apply {
        isDefaultButton = true
        ButtonBar.setButtonData(this, ButtonBar.ButtonData.OK_DONE)
        setOnAction { viewModel.onSaveClick() }
    }

    private val cancelButton = Button(strings.getString("cancel_button_title")).apply {
        isCancelButton = true
        ButtonBar.setButtonData(this, ButtonBar.ButtonData.CANCEL_CLOSE)
        setOnAction { viewModel.onBackClick() }
    }

    private val footer = FormFooter(fields, saveButton, cancelButton)

    // The fields take the form's extra height, so the save error and the footer stay at the bottom of the screen.
    private val form = VBox(Spacing.CONTROL_SPACING, fields, saveError, footer).apply {
        setVgrow(fields, Priority.ALWAYS)
    }

    // Shows the form once the payee being edited loads.
    private val content = LoadStateContainer(form, strings.getString("payee_load_error_message")).apply {
        setVgrow(this, Priority.ALWAYS)
    }

    init {
        prefWidth = PREF_WIDTH
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(content)
        scope.collect(viewModel.state, ::render)
    }

    /** Goes back as Cancel does, unless the payee is saving. */
    fun onCloseRequest() = viewModel.onBackClick()

    private fun render(state: PayeeSettingsUiState) {
        // A new payee has nothing to load.
        content.setLoadState(state.existingPayee ?: LoadState.Loaded(Unit))

        // The form is locked while saving, so what's saved is what's on screen.
        val isSaving = state.saveState == SaveState.Saving
        fields.isDisable = isSaving
        saveButton.isDisable = !state.canSave
        cancelButton.isDisable = isSaving
        footer.setProgressShown(isSaving)
        saveError.setShown(state.saveState == SaveState.Failed)

        nameField.setTextIfChanged(state.name)
        nameField.setError(state.isNameError)
        nameError.setShown(state.isNameError)
        commentsArea.setTextIfChanged(state.memo)
    }

    private companion object {
        const val PREF_WIDTH = 500.0
        const val COMMENTS_ROW_COUNT = 4
    }
}
