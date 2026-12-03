package com.munzenberger.money.core.category

import app.cash.turbine.test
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

class GetCategoriesUseCaseTest {

    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)

    private val home = Category(name = "Home", type = expense)
    private val utilities = Category(name = "Utilities", parentId = home.id, type = expense)
    private val electric = Category(name = "Electric", parentId = utilities.id, type = expense)
    private val water = Category(name = "water", parentId = utilities.id, type = expense)
    private val groceries = Category(name = "Groceries", type = expense)
    private val orphan = Category(name = "Orphan", parentId = CategoryId(), type = expense)

    private val categories = MutableStateFlow(listOf(water, electric, utilities, groceries, home))

    private val repository = mockk<MoneyRepository> {
        every { categories } returns this@GetCategoriesUseCaseTest.categories
    }

    private val getCategories = GetCategoriesUseCase()

    @Test
    fun `emits each category with its ancestors, after its parent, sorted by name at each level`() = runTest {
        getCategories(repository).test {
            assertEquals(
                Result.success(
                    listOf(
                        CategoryPath(groceries),
                        CategoryPath(home),
                        CategoryPath(utilities, listOf(home)),
                        CategoryPath(electric, listOf(home, utilities)),
                        CategoryPath(water, listOf(home, utilities)),
                    )
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `category whose parent isn't in the repository is at the top level`() = runTest {
        categories.value = listOf(orphan, groceries)

        getCategories(repository).test {
            assertEquals(Result.success(listOf(CategoryPath(groceries), CategoryPath(orphan))), awaitItem())
        }
    }

    @Test
    fun `parent cycle is rooted at its first category by name, after the other categories`() = runTest {
        val bId = CategoryId()
        val a = Category(name = "A", parentId = bId, type = expense)
        val b = Category(id = bId, name = "B", parentId = a.id, type = expense)
        categories.value = listOf(b, a, groceries)

        getCategories(repository).test {
            assertEquals(
                Result.success(listOf(CategoryPath(groceries), CategoryPath(a), CategoryPath(b, listOf(a)))),
                awaitItem(),
            )
        }
    }

    @Test
    fun `emits no categories when there are none`() = runTest {
        categories.value = emptyList()

        getCategories(repository).test {
            assertEquals(Result.success(emptyList()), awaitItem())
        }
    }

    @Test
    fun `emits new ancestors when categories change`() = runTest {
        val renamed = home.copy(name = "House")

        getCategories(repository).test {
            awaitItem()

            categories.value = listOf(electric, utilities, renamed)

            assertEquals(
                Result.success(
                    listOf(
                        CategoryPath(renamed),
                        CategoryPath(utilities, listOf(renamed)),
                        CategoryPath(electric, listOf(renamed, utilities)),
                    )
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `emits failure when categories flow throws`() = runTest {
        val error = IllegalStateException("query failed")
        every { repository.categories } returns flow { throw error }

        getCategories(repository).test {
            assertEquals(error.message, awaitItem().exceptionOrNull()?.message)
            awaitComplete()
        }
    }
}
