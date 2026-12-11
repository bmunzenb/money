package com.munzenberger.money.presentation.categories

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.register.CategoryRegisterEntry
import com.munzenberger.money.data.api.transaction.CategoryEntryId
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.presentation.state.LoadState
import kotlinx.datetime.LocalDate
import java.util.Currency
import kotlin.test.Test
import kotlin.test.assertEquals

class CategoryRegisterUiStateTest {

    @Test
    fun `total is loading while the register loads`() {
        assertEquals(LoadState.Loading, CategoryRegisterUiState(register = LoadState.Loading).total)
    }

    @Test
    fun `total is an error when the register can't be read`() {
        assertEquals(LoadState.Error, CategoryRegisterUiState(register = LoadState.Error).total)
    }

    @Test
    fun `total is zero when the register has no entries`() {
        val state = CategoryRegisterUiState(register = LoadState.Loaded(emptyList()))

        assertEquals(LoadState.Loaded(Money(0)), state.total)
    }

    @Test
    fun `total is the sum of the register's entries' amounts`() {
        val state = CategoryRegisterUiState(
            register = LoadState.Loaded(listOf(registerEntry(Money(-2500)), registerEntry(Money(1000)))),
        )

        assertEquals(LoadState.Loaded(Money(-1500)), state.total)
    }

    @Test
    fun `total is an error when it overflows`() {
        val state = CategoryRegisterUiState(
            register = LoadState.Loaded(listOf(registerEntry(Money(Long.MAX_VALUE)), registerEntry(Money(1)))),
        )

        assertEquals(LoadState.Error, state.total)
    }

    @Test
    fun `total is an error when the amounts mix currencies`() {
        val state = CategoryRegisterUiState(
            register = LoadState.Loaded(
                listOf(registerEntry(Money(100)), registerEntry(Money(100, Currency.getInstance("EUR")))),
            ),
        )

        assertEquals(LoadState.Error, state.total)
    }

    private fun registerEntry(amount: Money) = CategoryRegisterEntry(
        transactionId = TransactionId(),
        accountId = AccountId(),
        accountName = "Checking",
        date = LocalDate(2026, 5, 1),
        payeeId = null,
        payeeName = null,
        categoryEntryId = CategoryEntryId(),
        categoryId = CategoryId(),
        categoryName = "Groceries",
        ancestorCategoryNames = emptyList(),
        amount = amount,
    )
}
