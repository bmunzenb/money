package com.munzenberger.money.desktop.categories

import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.desktop.components.AutoCompleteComboBox
import com.munzenberger.money.desktop.components.FormGrid
import com.munzenberger.money.desktop.components.LoadStateContainer
import com.munzenberger.money.desktop.components.errorLabel
import com.munzenberger.money.desktop.components.setShown
import com.munzenberger.money.desktop.components.setTextIfChanged
import com.munzenberger.money.desktop.components.smallProgressIndicator
import com.munzenberger.money.desktop.components.withError
import com.munzenberger.money.desktop.components.withProgress
import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.categories.CategoryPathFormatter
import com.munzenberger.money.presentation.categories.CategorySettingsUiState
import com.munzenberger.money.presentation.categories.CategorySettingsViewModel
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.loadedOrEmpty
import javafx.geometry.Insets
import javafx.scene.control.RadioButton
import javafx.scene.control.TextArea
import javafx.scene.control.TextField
import javafx.scene.control.ToggleGroup
import javafx.scene.layout.Priority
import javafx.scene.layout.VBox
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.parameter.parametersOf

/** Adds a new category at [Route.NewCategory], or edits an existing one at [Route.CategorySettings]. */
class CategorySettingsScreen(scope: ScreenScope, route: Route.CategoryFormRoute) :
    VBox(Spacing.CONTROL_SPACING),
    KoinComponent {
    private val viewModel: CategorySettingsViewModel = scope.viewModel { parametersOf(route) }

    private val categoryPathFormatter: CategoryPathFormatter by inject()

    private val nameField = TextField().apply {
        promptText = strings.getString("required_prompt")
        textProperty().addListener { _, _, name -> viewModel.onNameChange(name) }
    }

    // Selecting the type the state already has, as render does, leaves the ViewModel's type unchanged. Replacing the
    // radio buttons clears the selection, which the ViewModel ignores.
    private val typeToggleGroup = ToggleGroup().apply {
        selectedToggleProperty().addListener { _, _, toggle ->
            (toggle?.userData as? CategoryType)?.let(viewModel::onTypeChange)
        }
    }

    // Holds a radio button for each category type, built by render once the types load.
    private val typeRadioButtons = VBox(Spacing.CONTROL_SPACING)

    private val categoryTypesProgress = smallProgressIndicator()

    private val categoryTypesError = errorLabel(strings.getString("category_type_load_error_message"))

    // Holds the parent categories' paths. The ViewModel matches the text to a parent category, so picking one from the
    // list, which sets the text, selects that category, and clearing the text makes this a top-level category.
    private val parentComboBox = AutoCompleteComboBox<String>().apply {
        maxWidth = Double.MAX_VALUE
        editor.textProperty().addListener { _, _, parentName -> viewModel.onParentNameChange(parentName) }
    }

    private val parentCategoriesProgress = smallProgressIndicator()

    private val parentCategoriesError = errorLabel(strings.getString("parent_category_load_error_message"))

    private val commentsArea = TextArea().apply {
        isWrapText = true
        prefRowCount = COMMENTS_ROW_COUNT
        textProperty().addListener { _, _, memo -> viewModel.onMemoChange(memo) }
    }

    private val fields = FormGrid().apply {
        addField(strings.getString("category_name_label"), nameField)
        // A radio button's text has no padding of its own, so its label takes none either.
        addField(
            strings.getString("category_type_label"),
            typeRadioButtons,
            typeRadioButtons.withProgress(categoryTypesProgress).withError(categoryTypesError),
            labelPadding = Insets.EMPTY,
        )
        addField(
            strings.getString("parent_category_label"),
            parentComboBox,
            parentComboBox.withProgress(parentCategoriesProgress).withError(parentCategoriesError),
        )
        addField(strings.getString("comments_label"), commentsArea)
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
        renderType(state)
        renderParent(state)
        commentsArea.setTextIfChanged(state.memo)
    }

    private fun renderType(state: CategorySettingsUiState) {
        val categoryTypes = state.categoryTypes.loadedOrEmpty
        if (typeToggleGroup.toggles.map { it.userData } != categoryTypes) {
            val radioButtons = categoryTypes.map { type ->
                RadioButton(type.value.label).apply {
                    userData = type
                    toggleGroup = typeToggleGroup
                }
            }
            typeToggleGroup.toggles.setAll(radioButtons)
            typeRadioButtons.children.setAll(radioButtons)
        }
        typeToggleGroup.selectToggle(typeToggleGroup.toggles.firstOrNull { it.userData == state.type })
        categoryTypesProgress.setShown(state.categoryTypes is LoadState.Loading)
        categoryTypesError.setShown(state.categoryTypes is LoadState.Error)
    }

    private fun renderParent(state: CategorySettingsUiState) {
        val parentNames = state.parentCategories.loadedOrEmpty.map(categoryPathFormatter::format)
        if (parentComboBox.items != parentNames) {
            parentComboBox.items.setAll(parentNames)
        }
        parentComboBox.editor.setTextIfChanged(state.parentName)
        parentCategoriesProgress.setShown(state.parentCategories is LoadState.Loading)
        parentCategoriesError.setShown(state.parentCategories is LoadState.Error)
    }

    private companion object {
        const val PREF_WIDTH = 500.0
        const val COMMENTS_ROW_COUNT = 4
    }
}
