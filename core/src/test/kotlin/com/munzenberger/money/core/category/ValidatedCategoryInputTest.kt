package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.data.api.category.CategoryTypeId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class ValidatedCategoryInputTest {

    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)

    private val categoryId = CategoryId()

    private val validInput = CategoryInput(
        name = "Groceries",
        categoryType = expense,
        parentName = "",
        parent = null,
        memo = "",
    )

    private fun CategoryInput.validCategory() =
        assertIs<ValidatedCategoryInput.Valid>(validate(categoryId)).category

    @Test
    fun `invalid input reports every error`() {
        val result = validInput.copy(name = "  ", categoryType = null, parentName = "Nowhere")
            .validate(categoryId)

        assertEquals(
            ValidatedCategoryInput.Invalid(
                setOf(
                    CategoryInputError.BlankName,
                    CategoryInputError.MissingCategoryType,
                    CategoryInputError.UnknownParent,
                )
            ),
            result,
        )
    }

    @Test
    fun `category has the given id`() {
        assertEquals(categoryId, validInput.validCategory().id)
    }

    @Test
    fun `trims values and omits blank optionals`() {
        val category = validInput.copy(name = "  Groceries  ", parentName = "  ", memo = " \n ").validCategory()

        assertEquals("Groceries", category.name)
        assertEquals(expense, category.type)
        assertNull(category.parentId)
        assertNull(category.memo)
    }

    @Test
    fun `keeps optional values`() {
        val category = validInput.copy(memo = "Food and household.\nNot dining out.").validCategory()

        assertEquals("Food and household.\nNot dining out.", category.memo)
    }

    @Test
    fun `uses the existing parent`() {
        val food = Category(name = "Food", type = expense)

        val category = validInput.copy(parentName = "Food", parent = food).validCategory()

        assertEquals(food.id, category.parentId)
    }

    @Test
    fun `a blank parent name makes a top-level category`() {
        val food = Category(name = "Food", type = expense)

        val category = validInput.copy(parentName = "", parent = food).validCategory()

        assertNull(category.parentId)
    }
}
