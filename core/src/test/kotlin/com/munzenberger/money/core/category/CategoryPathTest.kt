package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.data.api.category.CategoryTypeId
import kotlin.test.Test
import kotlin.test.assertEquals

class CategoryPathTest {

    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)

    private val home = Category(name = "Home", type = expense)
    private val utilities = Category(name = "Utilities", parentId = home.id, type = expense)
    private val electric = Category(name = "Electric", parentId = utilities.id, type = expense)

    @Test
    fun `categories of a top-level category is just the category`() {
        assertEquals(listOf(home), CategoryPath(home).categories)
    }

    @Test
    fun `categories are the ancestors from the top level down, then the category`() {
        assertEquals(listOf(home, utilities, electric), CategoryPath(electric, listOf(home, utilities)).categories)
    }
}
