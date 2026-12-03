package com.munzenberger.money.desktop.categories

import com.munzenberger.money.desktop.components.FormGrid
import com.munzenberger.money.desktop.components.LoadStateContainer
import com.munzenberger.money.desktop.components.setTextIfChanged
import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.categories.CategorySettingsUiState
import com.munzenberger.money.presentation.categories.CategorySettingsViewModel
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import javafx.geometry.Insets
import javafx.scene.control.TextField
import javafx.scene.layout.Priority
import javafx.scene.layout.VBox
import org.koin.core.parameter.parametersOf

/** Adds a new category at [Route.NewCategory], or edits an existing one at [Route.CategorySettings]. */
class CategorySettingsScreen(scope: ScreenScope, route: Route.CategoryFormRoute) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: CategorySettingsViewModel = scope.viewModel { parametersOf(route) }

    private val nameField = TextField().apply {
        promptText = strings.getString("required_prompt")
        textProperty().addListener { _, _, name -> viewModel.onNameChange(name) }
    }

    private val fields = FormGrid().apply {
        addField(strings.getString("category_name_label"), nameField)
    }

    // Shows the form once the category being edited loads.
    private val content = LoadStateContainer(fields, strings.getString("category_load_error_message")).apply {
        setVgrow(this, Priority.ALWAYS)
    }

    init {
        prefWidth = PREF_WIDTH
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(content)
        scope.collect(viewModel.state, ::render)
    }

    /** Goes back from the category form. */
    fun onCloseRequest() = viewModel.onBackClick()

    private fun render(state: CategorySettingsUiState) {
        // A new category has nothing to load.
        content.setLoadState(state.existingCategory ?: LoadState.Loaded(Unit))

        nameField.setTextIfChanged(state.name)
    }

    private companion object {
        const val PREF_WIDTH = 500.0
    }
}
