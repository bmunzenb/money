package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.data.api.category.CategoryTypeId
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** Validating and writing the category is covered by [ValidatedCategoryInputTest] and [SaveCategoryTest]. */
class CreateCategoryUseCaseTest {

    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)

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

    private val createCategory = CreateCategoryUseCase()

    @Test
    fun `adds the category`() = runTest {
        val result = createCategory(repository, validInput)

        val category = slot<Category>()
        verify { writer.add(capture(category)) }
        verify(exactly = 0) { writer.update(any<Category>()) }
        assertEquals(SaveCategoryResult.Success(category.captured), result)
    }

    @Test
    fun `each category gets a new id`() = runTest {
        createCategory(repository, validInput)
        createCategory(repository, validInput)

        val categories = mutableListOf<Category>()
        verify(exactly = 2) { writer.add(capture(categories)) }
        assertNotEquals(categories[0].id, categories[1].id)
    }
}
