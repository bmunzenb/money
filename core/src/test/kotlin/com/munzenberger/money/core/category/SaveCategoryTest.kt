package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.data.api.category.CategoryTypeId
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SaveCategoryTest {

    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)

    private val categoryId = CategoryId()

    private val validInput = CategoryInput(
        name = "Groceries",
        categoryType = expense,
        parentName = "",
        parent = null,
        memo = "",
    )

    private val writer = mockk<MoneyWriter>(relaxUnitFun = true)
    private val repository = mockk<MoneyRepository> {
        coEvery { transaction<Unit>(any()) } answers { firstArg<MoneyWriter.() -> Unit>().invoke(writer) }
    }

    /** The categories passed to the `write` block, in order. */
    private val written = mutableListOf<Category>()

    private suspend fun saveCategory(input: CategoryInput) =
        repository.saveCategory(input, categoryId) { category ->
            written += category
            update(category)
        }

    @Test
    fun `invalid input is reported without writing`() = runTest {
        val result = saveCategory(validInput.copy(name = ""))

        assertEquals(SaveCategoryResult.Invalid(setOf(CategoryInputError.BlankName)), result)
        coVerify(exactly = 0) { repository.transaction<Any?>(any()) }
        assertTrue(written.isEmpty())
    }

    @Test
    fun `writes the validated category`() = runTest {
        val result = saveCategory(validInput.copy(name = "  Groceries  "))

        val category = written.single()
        assertEquals(SaveCategoryResult.Success(category), result)
        assertEquals(categoryId, category.id)
        assertEquals("Groceries", category.name)
        verify { writer.update(category) }
    }

    @Test
    fun `fails when the transaction throws`() = runTest {
        val error = IllegalStateException("write failed")
        coEvery { repository.transaction<Unit>(any()) } throws error
        val result = saveCategory(validInput)

        assertIs<SaveCategoryResult.Failure>(result)
        assertSame(error, result.cause)
    }
}
