package com.munzenberger.money.presentation.categories

/** The category form, for adding a new category or editing an existing one. */
data class CategorySettingsUiState(
    /** Whether the form edits an existing category, rather than adding a new one. */
    val isEditing: Boolean = false,
    /** The text in the category's name field. A category must have a name. */
    val name: String = "",
)
