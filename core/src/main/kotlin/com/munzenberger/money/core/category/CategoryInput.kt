package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryType

/** The values entered for a category, as typed into the form. */
data class CategoryInput(
    val name: String,
    val categoryType: CategoryType?,
    /** The parent category's name, as typed: an existing category's, or blank for a top-level category. */
    val parentName: String,
    /** The existing category named by [parentName], or null if it's blank or names none. */
    val parent: Category?,
    val memo: String,
)
