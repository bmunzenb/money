package com.munzenberger.money.desktop.categories

import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.categories.CategorySettingsUiState
import com.munzenberger.money.presentation.categories.CategorySettingsViewModel
import com.munzenberger.money.presentation.navigation.Route
import javafx.geometry.Insets
import javafx.scene.layout.VBox
import org.koin.core.parameter.parametersOf

/** Adds a new category at [Route.NewCategory], or edits an existing one at [Route.CategorySettings]. */
class CategorySettingsScreen(scope: ScreenScope, route: Route.CategoryFormRoute) : VBox(Spacing.CONTROL_SPACING) {
    private val viewModel: CategorySettingsViewModel = scope.viewModel { parametersOf(route) }

    init {
        prefWidth = PREF_WIDTH
        padding = Insets(Spacing.SCREEN_PADDING)
        scope.collect(viewModel.state, ::render)
    }

    /** Goes back from the category form. */
    fun onCloseRequest() = viewModel.onBackClick()

    @Suppress("UnusedParameter") // The form's fields will render the state once they exist.
    private fun render(state: CategorySettingsUiState) = Unit

    private companion object {
        const val PREF_WIDTH = 500.0
    }
}
