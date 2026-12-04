package com.munzenberger.money.core.category

import app.cash.turbine.test
import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId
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

class GetCategoryPathUseCaseTest {

    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)

    private val home = Category(name = "Home", type = expense)
    private val utilities = Category(name = "Utilities", parentId = home.id, type = expense)
    private val electric = Category(name = "Electric", parentId = utilities.id, type = expense)
    private val groceries = Category(name = "Groceries", type = expense)

    private val categories = MutableStateFlow(listOf(electric, groceries, utilities, home))

    private val repository = mockk<MoneyRepository> {
        every { categories } returns this@GetCategoryPathUseCaseTest.categories
    }

    private val getCategoryPath = GetCategoryPathUseCase()

    @Test
    fun `emits a top-level category with no ancestors`() = runTest {
        getCategoryPath(repository, groceries.id).test {
            assertEquals(Result.success(CategoryPath(groceries)), awaitItem())
        }
    }

    @Test
    fun `emits a subcategory with its ancestors, from its top-level category down to its parent`() = runTest {
        getCategoryPath(repository, electric.id).test {
            assertEquals(Result.success(CategoryPath(electric, listOf(home, utilities))), awaitItem())
        }
    }

    @Test
    fun `emits the path again when an ancestor is renamed`() = runTest {
        getCategoryPath(repository, electric.id).test {
            awaitItem()

            val renamed = home.copy(name = "House")
            categories.value = listOf(electric, groceries, utilities, renamed)

            assertEquals(Result.success(CategoryPath(electric, listOf(renamed, utilities))), awaitItem())
        }
    }

    @Test
    fun `emits the path again when the category moves to another parent`() = runTest {
        getCategoryPath(repository, utilities.id).test {
            awaitItem()

            val moved = utilities.copy(parentId = groceries.id)
            categories.value = listOf(electric, groceries, moved, home)

            assertEquals(Result.success(CategoryPath(moved, listOf(groceries))), awaitItem())
        }
    }

    @Test
    fun `category whose parent isn't in the repository has no ancestors`() = runTest {
        val orphan = Category(name = "Orphan", parentId = CategoryId(), type = expense)
        categories.value = listOf(orphan)

        getCategoryPath(repository, orphan.id).test {
            assertEquals(Result.success(CategoryPath(orphan)), awaitItem())
        }
    }

    @Test
    fun `emits a not-found failure when there's no such category`() = runTest {
        getCategoryPath(repository, CategoryId()).test {
            assertIs<EntityNotFoundException>(awaitItem().exceptionOrNull())
        }
    }

    @Test
    fun `emits a not-found failure when the category is removed`() = runTest {
        getCategoryPath(repository, groceries.id).test {
            awaitItem()

            categories.value = listOf(electric, utilities, home)

            assertIs<EntityNotFoundException>(awaitItem().exceptionOrNull())
        }
    }

    @Test
    fun `emits failure when the categories flow throws`() = runTest {
        val error = IllegalStateException("query failed")
        every { repository.categories } returns flow { throw error }

        getCategoryPath(repository, groceries.id).test {
            assertEquals(error.message, awaitItem().exceptionOrNull()?.message)
            awaitComplete()
        }
    }
}
