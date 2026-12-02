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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class GetCategoryGroupsUseCaseTest {

    private val income = CategoryType(id = CategoryTypeId(1), value = CategoryTypeConstant.Income)
    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)

    private val utilities = Category(name = "Utilities", type = expense)
    private val water = Category(name = "water", parentId = utilities.id, type = expense)
    private val electric = Category(name = "Electric", parentId = utilities.id, type = expense)
    private val groceries = Category(name = "groceries", type = expense)
    private val salary = Category(name = "Salary", type = income)
    private val bonus = Category(name = "Bonus", parentId = salary.id, type = income)

    private val categories = MutableStateFlow(listOf(water, salary, utilities, bonus, electric, groceries))

    private val repository = mockk<MoneyRepository> {
        every { categories } returns this@GetCategoryGroupsUseCaseTest.categories
    }

    private val getCategoryGroups = GetCategoryGroupsUseCase()

    private fun node(category: Category, vararg children: CategoryNode) = CategoryNode(category, children.toList())

    @Test
    fun `None groups all categories in tree order`() = runTest {
        getCategoryGroups(repository, flowOf(CategoryGrouping.None)).test {
            assertEquals(
                Result.success(
                    listOf(
                        CategoryGroup.All(
                            listOf(
                                node(groceries),
                                node(salary, node(bonus)),
                                node(
                                    utilities,
                                    node(electric),
                                    node(water),
                                ),
                            )
                        )
                    )
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `CategoryType groups by type in constant order`() = runTest {
        getCategoryGroups(repository, flowOf(CategoryGrouping.CategoryType)).test {
            assertEquals(
                Result.success(
                    listOf(
                        CategoryGroup.ByCategoryType(
                            income,
                            listOf(node(salary, node(bonus))),
                        ),
                        CategoryGroup.ByCategoryType(
                            expense,
                            listOf(
                                node(groceries),
                                node(
                                    utilities,
                                    node(electric),
                                    node(water),
                                ),
                            ),
                        ),
                    )
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `grandchildren are children of their parent`() = runTest {
        val meters = Category(name = "Meters", parentId = water.id, type = expense)
        categories.value = listOf(meters, water, electric, utilities)

        getCategoryGroups(repository, flowOf(CategoryGrouping.None)).test {
            assertEquals(
                Result.success(
                    listOf(
                        CategoryGroup.All(
                            listOf(
                                node(
                                    utilities,
                                    node(electric),
                                    node(water, node(meters)),
                                ),
                            )
                        )
                    )
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `category whose parent isn't in its group is at the top level`() = runTest {
        val refund = Category(name = "Refund", parentId = groceries.id, type = income)
        val orphan = Category(name = "Orphan", parentId = CategoryId(), type = expense)
        categories.value = listOf(refund, groceries, orphan, salary)

        getCategoryGroups(repository, flowOf(CategoryGrouping.CategoryType)).test {
            assertEquals(
                Result.success(
                    listOf(
                        CategoryGroup.ByCategoryType(
                            income,
                            listOf(node(refund), node(salary)),
                        ),
                        CategoryGroup.ByCategoryType(
                            expense,
                            listOf(node(groceries), node(orphan)),
                        ),
                    )
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `parent cycle is a tree after the others, rooted at its first category by name`() = runTest {
        val first = Category(id = CategoryId(), name = "First", type = expense)
        val second = Category(name = "Second", parentId = first.id, type = expense)
        val cycleFirst = first.copy(parentId = second.id)
        categories.value = listOf(second, cycleFirst, groceries)

        getCategoryGroups(repository, flowOf(CategoryGrouping.None)).test {
            assertEquals(
                Result.success(
                    listOf(
                        CategoryGroup.All(
                            listOf(
                                node(groceries),
                                node(cycleFirst, node(second)),
                            )
                        )
                    )
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `emits no groups when there are no categories`() = runTest {
        categories.value = emptyList()

        getCategoryGroups(repository, flowOf(CategoryGrouping.None)).test {
            assertEquals(Result.success(emptyList()), awaitItem())
        }
        getCategoryGroups(repository, flowOf(CategoryGrouping.CategoryType)).test {
            assertEquals(Result.success(emptyList()), awaitItem())
        }
    }

    @Test
    fun `regroups without reading categories again when grouping changes`() = runTest {
        var categoryReads = 0
        val counting = mockk<MoneyRepository> {
            every { categories } returns this@GetCategoryGroupsUseCaseTest.categories.onStart { categoryReads++ }
        }
        val grouping = MutableStateFlow(CategoryGrouping.None)
        categories.value = listOf(bonus, salary)

        getCategoryGroups(counting, grouping).test {
            awaitItem()

            grouping.value = CategoryGrouping.CategoryType

            assertEquals(
                Result.success(
                    listOf(
                        CategoryGroup.ByCategoryType(
                            income,
                            listOf(node(salary, node(bonus))),
                        )
                    )
                ),
                awaitItem(),
            )
            assertEquals(1, categoryReads)
        }
    }

    @Test
    fun `emits failure when categories flow throws`() = runTest {
        val error = IllegalStateException("query failed")
        every { repository.categories } returns flow { throw error }

        getCategoryGroups(repository, flowOf(CategoryGrouping.None)).test {
            // Coroutines' stack trace recovery may copy the exception as it crosses combine.
            assertEquals(error.message, awaitItem().exceptionOrNull()?.message)
            awaitComplete()
        }
    }
}
