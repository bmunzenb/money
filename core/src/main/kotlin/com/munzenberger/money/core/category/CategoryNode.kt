package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.category.Category

/** A category in a [CategoryGroup]'s tree, with its child categories sorted by name. */
data class CategoryNode(
    val category: Category,
    val children: List<CategoryNode> = emptyList(),
)
