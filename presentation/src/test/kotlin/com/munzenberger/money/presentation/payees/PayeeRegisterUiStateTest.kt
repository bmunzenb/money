package com.munzenberger.money.presentation.payees

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.register.PayeeRegisterEntry
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.presentation.state.LoadState
import kotlinx.datetime.LocalDate
import java.util.Currency
import kotlin.test.Test
import kotlin.test.assertEquals

class PayeeRegisterUiStateTest {

    @Test
    fun `total is loading while the register loads`() {
        assertEquals(LoadState.Loading, PayeeRegisterUiState(register = LoadState.Loading).total)
    }

    @Test
    fun `total is an error when the register can't be read`() {
        assertEquals(LoadState.Error, PayeeRegisterUiState(register = LoadState.Error).total)
    }

    @Test
    fun `total is zero when the register has no entries`() {
        val state = PayeeRegisterUiState(register = LoadState.Loaded(emptyList()))

        assertEquals(LoadState.Loaded(Money(0)), state.total)
    }

    @Test
    fun `total is the sum of the register's entries' amounts`() {
        val state = PayeeRegisterUiState(
            register = LoadState.Loaded(listOf(registerEntry(Money(-2500)), registerEntry(Money(1000)))),
        )

        assertEquals(LoadState.Loaded(Money(-1500)), state.total)
    }

    @Test
    fun `total is an error when it overflows`() {
        val state = PayeeRegisterUiState(
            register = LoadState.Loaded(listOf(registerEntry(Money(Long.MAX_VALUE)), registerEntry(Money(1)))),
        )

        assertEquals(LoadState.Error, state.total)
    }

    @Test
    fun `total is an error when the amounts mix currencies`() {
        val state = PayeeRegisterUiState(
            register = LoadState.Loaded(
                listOf(registerEntry(Money(100)), registerEntry(Money(100, Currency.getInstance("EUR")))),
            ),
        )

        assertEquals(LoadState.Error, state.total)
    }

    private fun registerEntry(amount: Money) = PayeeRegisterEntry(
        transactionId = TransactionId(),
        accountId = AccountId(),
        accountName = "Checking",
        date = LocalDate(2026, 5, 1),
        payeeId = PayeeId(),
        payeeName = "Grocery Store",
        amount = amount,
        entries = emptyList(),
    )
}
