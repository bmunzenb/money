package com.munzenberger.money.presentation.preferences

import com.munzenberger.money.data.api.category.CategoryId

/**
 * The preferences for the category with [categoryId], in a child node named by its id, beside the accounts' nodes (see
 * forAccount). Ids are unique across accounts and categories, so their nodes don't collide.
 */
fun UserPreferences.forCategory(categoryId: CategoryId): UserPreferences = node(categoryId.value.toString())
