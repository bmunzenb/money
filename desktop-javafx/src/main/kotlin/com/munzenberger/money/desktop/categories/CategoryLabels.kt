package com.munzenberger.money.desktop.categories

import com.munzenberger.money.core.category.CategoryGroup
import com.munzenberger.money.core.category.CategoryGrouping
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.desktop.getString
import com.munzenberger.money.desktop.strings
import javafx.util.StringConverter

/**
 * A category's path as shown to the user: the [names] from its top-level category down to the category itself,
 * separated as the account register shows a subcategory.
 */
fun categoryPathText(names: List<String>): String =
    names.reduce { path, name -> strings.getString("register_subcategory_value", path, name) }

/** The category type's name, as shown to the user. */
val CategoryTypeConstant.label: String
    get() = strings.getString(
        when (this) {
            CategoryTypeConstant.Income -> "category_type_income"
            CategoryTypeConstant.Expense -> "category_type_expense"
        }
    )

/** The group's name, as shown to the user. */
internal fun CategoryGroup.title(): String = when (this) {
    is CategoryGroup.All -> strings.getString("category_group_all_title")
    is CategoryGroup.ByCategoryType -> categoryType.value.label
}

/** Shows each grouping by its name, for a combo box that isn't editable. */
internal object CategoryGroupingConverter : StringConverter<CategoryGrouping>() {
    override fun toString(grouping: CategoryGrouping?): String = grouping?.let {
        strings.getString(
            when (it) {
                CategoryGrouping.None -> "category_grouping_none"
                CategoryGrouping.CategoryType -> "category_grouping_category_type"
            }
        )
    }.orEmpty()

    // The combo box isn't editable, so it never converts text back to a grouping.
    override fun fromString(string: String?): CategoryGrouping? = null
}
