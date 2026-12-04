package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.category.Category

/** A category with its [ancestors], from its top-level category down to its parent, or none if it's at the top. */
data class CategoryPath(
    val category: Category,
    val ancestors: List<Category> = emptyList(),
) {
    /** The categories on the path, from its top-level category down to [category]. */
    val categories: List<Category>
        get() = ancestors + category
}
