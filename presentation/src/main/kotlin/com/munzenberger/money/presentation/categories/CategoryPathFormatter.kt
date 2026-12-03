package com.munzenberger.money.presentation.categories

import com.munzenberger.money.core.category.CategoryPath

/**
 * Formats a [CategoryPath] as the UI shows it. The UI module supplies the implementation, since the text comes from its
 * string resources.
 */
fun interface CategoryPathFormatter {
    fun format(path: CategoryPath): String
}
