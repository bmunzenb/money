package com.munzenberger.money.presentation.categories

import com.munzenberger.money.core.category.CategoryGrouping
import com.munzenberger.money.presentation.preferences.PreferenceKey
import com.munzenberger.money.presentation.preferences.UserPreferences
import kotlinx.serialization.serializer

private val categoryGroupingKey = PreferenceKey("category.list.grouping", CategoryGrouping.None, serializer())

/** The grouping last selected on the category list. */
var UserPreferences.categoryGrouping: CategoryGrouping
    get() = get(categoryGroupingKey)
    set(value) = set(categoryGroupingKey, value)
