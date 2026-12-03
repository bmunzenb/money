package com.munzenberger.money.core.category

import app.cash.turbine.test
import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.data.api.category.CategoryTypeId
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class GetCategoryUseCaseTest {

    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)

    private val category = Category(name = "Groceries", type = expense)

    private val categoryFlow = MutableStateFlow<Category?>(category)

    private val repository = mockk<MoneyRepository> {
        every { categoryById(category.id) } returns categoryFlow
    }

    private val getCategory = GetCategoryUseCase()

    @Test
    fun `emits the category`() = runTest {
        getCategory(repository, category.id).test {
            assertEquals(Result.success(category), awaitItem())
        }
    }

    @Test
    fun `emits the category again when it changes`() = runTest {
        getCategory(repository, category.id).test {
            awaitItem()

            val renamed = category.copy(name = "Food")
            categoryFlow.value = renamed

            assertEquals(Result.success(renamed), awaitItem())
        }
    }

    @Test
    fun `emits a not-found failure when there's no such category`() = runTest {
        categoryFlow.value = null

        getCategory(repository, category.id).test {
            assertIs<EntityNotFoundException>(awaitItem().exceptionOrNull())
        }
    }

    @Test
    fun `emits failure when the category flow throws`() = runTest {
        val error = IllegalStateException("query failed")
        every { repository.categoryById(category.id) } returns flow { throw error }

        getCategory(repository, category.id).test {
            assertEquals(error.message, awaitItem().exceptionOrNull()?.message)
            awaitComplete()
        }
    }
}
