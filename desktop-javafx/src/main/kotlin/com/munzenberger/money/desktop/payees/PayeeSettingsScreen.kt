package com.munzenberger.money.desktop.payees

import com.munzenberger.money.desktop.components.FormGrid
import com.munzenberger.money.desktop.components.LoadStateContainer
import com.munzenberger.money.desktop.components.setTextIfChanged
import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.payees.PayeeSettingsUiState
import com.munzenberger.money.presentation.payees.PayeeSettingsViewModel
import com.munzenberger.money.presentation.state.LoadState
import javafx.geometry.Insets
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

    private val commentsArea = TextArea().apply {
        isWrapText = true
        prefRowCount = COMMENTS_ROW_COUNT
        textProperty().addListener { _, _, memo -> viewModel.onMemoChange(memo) }
    }

    private val fields = FormGrid().apply {
        addField(strings.getString("payee_name_label"), nameField)
        addField(strings.getString("comments_label"), commentsArea)
    }

    // Shows the fields once the payee being edited loads.
    private val content = LoadStateContainer(fields, strings.getString("payee_load_error_message")).apply {
        setVgrow(this, Priority.ALWAYS)
    }

    init {
        prefWidth = PREF_WIDTH
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(content)
        scope.collect(viewModel.state, ::render)
    }

    fun onCloseRequest() = viewModel.onBackClick()

    private fun render(state: PayeeSettingsUiState) {
        // A new payee has nothing to load.
        content.setLoadState(state.existingPayee ?: LoadState.Loaded(Unit))

        nameField.setTextIfChanged(state.name)
        commentsArea.setTextIfChanged(state.memo)
    }

    private companion object {
        const val PREF_WIDTH = 500.0
        const val COMMENTS_ROW_COUNT = 4
    }
}
