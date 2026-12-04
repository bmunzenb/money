package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.category.Category

/** A category in a tree of categories, with its child categories sorted by name. */
internal data class CategoryNode(
    val category: Category,
    val children: List<CategoryNode> = emptyList(),
)
