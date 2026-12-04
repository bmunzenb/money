package com.munzenberger.money.presentation.categories

import com.munzenberger.money.presentation.preferences.PreferenceKey
import com.munzenberger.money.presentation.preferences.UserPreferences
import kotlinx.serialization.serializer

private val includeSubcategoriesKey = PreferenceKey("register.include.subcategories", true, serializer())

/**
 * Whether the register of the category these preferences are for (see forCategory) was last set to include the entries
 * in its subcategories, which it does until it's set.
 */
var UserPreferences.registerIncludesSubcategories: Boolean
    get() = get(includeSubcategoriesKey)
    set(value) = set(includeSubcategoriesKey, value)
