package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId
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

/** Validating and writing the category is covered by [ValidatedCategoryInputTest] and [SaveCategoryTest]. */
class UpdateCategoryUseCaseTest {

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

    private val updateCategory = UpdateCategoryUseCase()

    @Test
    fun `updates the category with the given id`() = runTest {
        val result = updateCategory(repository, categoryId, validInput)

        val category = slot<Category>()
        verify { writer.update(capture(category)) }
        verify(exactly = 0) { writer.add(any<Category>()) }
        assertEquals(categoryId, category.captured.id)
        assertEquals(SaveCategoryResult.Success(category.captured), result)
    }
}
