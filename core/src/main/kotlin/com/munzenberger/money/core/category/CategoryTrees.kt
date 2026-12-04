package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId

private val byName: Comparator<Category> = compareBy { it.name.lowercase() }

/**
 * These categories as trees of [CategoryNode]s: the top-level categories are sorted by name, and each has its child
 * categories, sorted by name. A category whose parent isn't among these categories is at the top level, and categories
 * in a parent cycle follow the other trees, each cycle rooted at its first category by name.
 */
internal fun List<Category>.toTrees(): List<CategoryNode> {
    val ids = mapTo(HashSet()) { it.id }
    val (roots, children) = partition { it.parentId?.takeIf { id -> id in ids } == null }
    val childrenByParentId: Map<CategoryId?, List<Category>> =
        children.groupBy { it.parentId }.mapValues { (_, children) -> children.sortedWith(byName) }

    val visited = HashSet<CategoryId>()
    // Returns null for a category already in a tree, so a parent cycle doesn't recurse forever.
    fun node(category: Category): CategoryNode? {
        if (!visited.add(category.id)) return null
        val children = childrenByParentId[category.id].orEmpty().mapNotNull(::node)
        return CategoryNode(category, children)
    }
    val trees = roots.sortedWith(byName).mapNotNull(::node)
    // Categories in a parent cycle aren't reachable from a root, so each cycle becomes a tree of its own, rooted at
    // its first category by name, after the other trees.
    val cycles = filter { it.id !in visited }.sortedWith(byName).mapNotNull(::node)
    return trees + cycles
}

/**
 * The paths to these categories, in the tree order of [toTrees]: each category is followed by its descendants, and the
 * categories at each level are sorted by name. Each category's ancestors are looked up among these categories, so a
 * category whose parent isn't among them has no ancestors.
 */
internal fun List<Category>.toPaths(): List<CategoryPath> = toTrees().flatMap { it.paths(ancestors = emptyList()) }

// The path to this node's category, under [ancestors], followed by the paths to its descendants, in tree order.
private fun CategoryNode.paths(ancestors: List<Category>): List<CategoryPath> =
    listOf(CategoryPath(category, ancestors)) + children.flatMap { it.paths(ancestors + category) }
