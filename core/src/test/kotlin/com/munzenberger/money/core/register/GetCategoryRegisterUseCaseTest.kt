package com.munzenberger.money.core.register

import app.cash.turbine.test
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.register.CategoryRegisterEntry
import com.munzenberger.money.data.api.transaction.CategoryEntryId
import com.munzenberger.money.data.api.transaction.TransactionId
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class GetCategoryRegisterUseCaseTest {

    private val categoryId = CategoryId()
    private val subcategoryId = CategoryId()

    private val groceries = registerEntry(LocalDate(2026, 5, 1), categoryId, "Groceries", emptyList())
    private val produce = registerEntry(LocalDate(2026, 5, 2), subcategoryId, "Produce", listOf("Groceries"))
    private val moreGroceries = registerEntry(LocalDate(2026, 5, 3), categoryId, "Groceries", emptyList())

    private val entriesFlow = MutableStateFlow(listOf(groceries, produce, moreGroceries))

    private val repository = mockk<MoneyRepository> {
        every { registerEntriesForCategory(categoryId) } returns entriesFlow
    }

    private val getCategoryRegister = GetCategoryRegisterUseCase()

    @Test
    fun `including subcategories emits the entries in the category and its subcategories`() = runTest {
        getCategoryRegister(repository, categoryId, flowOf(true)).test {
            assertEquals(Result.success(listOf(groceries, produce, moreGroceries)), awaitItem())
        }
    }

    @Test
    fun `excluding subcategories emits only the entries in the category itself`() = runTest {
        getCategoryRegister(repository, categoryId, flowOf(false)).test {
            assertEquals(Result.success(listOf(groceries, moreGroceries)), awaitItem())
        }
    }

    @Test
    fun `emits the filtered entries again when they change`() = runTest {
        getCategoryRegister(repository, categoryId, flowOf(false)).test {
            awaitItem()

            val added = registerEntry(LocalDate(2026, 5, 4), categoryId, "Groceries", emptyList())
            val addedToSubcategory = registerEntry(LocalDate(2026, 5, 4), subcategoryId, "Produce", listOf("Groceries"))
            entriesFlow.value = listOf(groceries, produce, moreGroceries, added, addedToSubcategory)

            assertEquals(Result.success(listOf(groceries, moreGroceries, added)), awaitItem())
        }
    }

    @Test
    fun `refilters without reading entries again when including subcategories changes`() = runTest {
        var entryReads = 0
        every { repository.registerEntriesForCategory(categoryId) } returns entriesFlow.onStart { entryReads++ }
        val includeSubcategories = MutableStateFlow(true)

        getCategoryRegister(repository, categoryId, includeSubcategories).test {
            awaitItem()

            includeSubcategories.value = false
            assertEquals(Result.success(listOf(groceries, moreGroceries)), awaitItem())

            includeSubcategories.value = true
            assertEquals(Result.success(listOf(groceries, produce, moreGroceries)), awaitItem())

            assertEquals(1, entryReads)
        }
    }

    @Test
    fun `emits an empty list when the category has no entries`() = runTest {
        entriesFlow.value = emptyList()

        getCategoryRegister(repository, categoryId, flowOf(true)).test {
            assertEquals(Result.success(emptyList()), awaitItem())
        }
    }

    @Test
    fun `emits an empty list when only subcategories have entries and they're excluded`() = runTest {
        entriesFlow.value = listOf(produce)

        getCategoryRegister(repository, categoryId, flowOf(false)).test {
            assertEquals(Result.success(emptyList()), awaitItem())
        }
    }

    @Test
    fun `emits failure when the entries flow throws`() = runTest {
        val error = IllegalStateException("query failed")
        every { repository.registerEntriesForCategory(categoryId) } returns flow { throw error }

        getCategoryRegister(repository, categoryId, flowOf(true)).test {
            assertEquals(error.message, awaitItem().exceptionOrNull()?.message)
            awaitComplete()
        }
    }

    private fun registerEntry(
        date: LocalDate,
        categoryId: CategoryId,
        categoryName: String,
        ancestorCategoryNames: List<String>,
    ) = CategoryRegisterEntry(
        transactionId = TransactionId(),
        accountId = AccountId(),
        accountName = "Checking",
        date = date,
        payeeId = null,
        payeeName = null,
        categoryEntryId = CategoryEntryId(),
        categoryId = categoryId,
        categoryName = categoryName,
        ancestorCategoryNames = ancestorCategoryNames,
        amount = Money(-25),
    )
}
