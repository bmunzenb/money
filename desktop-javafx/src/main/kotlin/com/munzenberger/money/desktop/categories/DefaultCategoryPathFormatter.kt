package com.munzenberger.money.desktop.categories

import com.munzenberger.money.core.category.CategoryPath
import com.munzenberger.money.presentation.categories.CategoryPathFormatter

/** Formats a category as its full path from its top-level category, as the transaction form does. */
class DefaultCategoryPathFormatter : CategoryPathFormatter {
    override fun format(path: CategoryPath): String = categoryPathText((path.ancestors + path.category).map { it.name })
}
