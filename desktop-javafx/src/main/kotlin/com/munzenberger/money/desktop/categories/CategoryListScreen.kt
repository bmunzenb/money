package com.munzenberger.money.desktop.categories

import com.munzenberger.money.core.category.CategoryGrouping
import com.munzenberger.money.desktop.components.ScreenHeading
import com.munzenberger.money.desktop.navigation.ScreenScope
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.presentation.categories.CategoryListUiState
import com.munzenberger.money.presentation.categories.CategoryListViewModel
import com.munzenberger.money.presentation.preferences.UserPreferences
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.loadedOrEmpty
import javafx.geometry.Insets
import javafx.geometry.Pos
import javafx.scene.control.Button
import javafx.scene.control.ComboBox
import javafx.scene.control.Label
import javafx.scene.control.ProgressIndicator
import javafx.scene.layout.HBox
import javafx.scene.layout.Priority
import javafx.scene.layout.Region
import javafx.scene.layout.VBox
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Lists the categories by their full paths, with a heading and a row of controls to group them and add a new one. */
class CategoryListScreen(scope: ScreenScope) : VBox(Spacing.CONTROL_SPACING), KoinComponent {
    private val viewModel: CategoryListViewModel = scope.viewModel()

    private val preferences: UserPreferences by inject()

    private val heading = ScreenHeading(strings.getString("category_list_title"))

    // Choosing the grouping the state already has, as render does, leaves the ViewModel's grouping unchanged. A new
    // grouping clears the table's selection, since the selected row moves to another group.
    private val groupingComboBox = ComboBox<CategoryGrouping>().apply {
        items.setAll(CategoryGrouping.entries)
        converter = CategoryGroupingConverter
        setOnAction {
            categoryTable.selectionModel.clearSelection()
            value?.let(viewModel::onGroupingChange)
        }
    }

    private val groupingLabel = Label(strings.getString("category_grouping_label")).apply {
        labelFor = groupingComboBox
    }

    private val newCategoryButton = Button(strings.getString("new_category_button_title")).apply {
        setOnAction { viewModel.onAddCategoryClick() }
    }

    // Pushes the new category button to the end of the row.
    private val spacer = Region().apply { HBox.setHgrow(this, Priority.ALWAYS) }

    private val controls = HBox(Spacing.CONTROL_SPACING).apply {
        alignment = Pos.CENTER_LEFT
        children.setAll(groupingLabel, groupingComboBox, spacer, newCategoryButton)
    }

    // The table's placeholder while the groups load.
    private val loadingProgress = ProgressIndicator()

    // The table's placeholder when the groups fail to load.
    private val loadErrorMessage = Label(strings.getString("category_list_load_error_message")).apply {
        styleClass += "error-message"
        isWrapText = true
    }

    // The table's placeholder when the groups have loaded with no categories.
    private val emptyMessage = Label(strings.getString("category_list_empty_message"))

    private val categoryTable = CategoryListTable(
        preferences = preferences,
        onCategoryClick = viewModel::onCategoryClick,
        onCategorySettingsClick = viewModel::onCategorySettingsClick,
    ).apply {
        setVgrow(this, Priority.ALWAYS)
    }

    init {
        padding = Insets(Spacing.SCREEN_PADDING)
        children.setAll(heading, controls, categoryTable)
        scope.collect(viewModel.state, ::render)
    }

    private fun render(state: CategoryListUiState) {
        groupingComboBox.value = state.grouping

        categoryTable.placeholder = when (state.groups) {
            LoadState.Loading -> loadingProgress
            LoadState.Error -> loadErrorMessage
            is LoadState.Loaded -> emptyMessage
        }

        // A state that changes only the grouping leaves the table's rows as they are.
        categoryTable.show(state.groups.loadedOrEmpty)
    }
}
