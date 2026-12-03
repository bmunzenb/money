package com.munzenberger.money.desktop.categories

import com.munzenberger.money.desktop.components.FormGrid
import com.munzenberger.money.desktop.components.setTextIfChanged
import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.categories.CategorySettingsUiState
import com.munzenberger.money.presentation.categories.CategorySettingsViewModel
import com.munzenberger.money.presentation.navigation.Route
import javafx.geometry.Insets
import javafx.scene.control.TextField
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

    init {
        prefWidth = PREF_WIDTH
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(fields)
        scope.collect(viewModel.state, ::render)
    }

    /** Goes back from the category form. */
    fun onCloseRequest() = viewModel.onBackClick()

    private fun render(state: CategorySettingsUiState) {
        nameField.setTextIfChanged(state.name)
    }

    private companion object {
        const val PREF_WIDTH = 500.0
    }
}
