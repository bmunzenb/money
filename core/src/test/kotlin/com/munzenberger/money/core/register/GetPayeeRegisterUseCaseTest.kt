package com.munzenberger.money.core.register

import app.cash.turbine.test
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.register.PayeeRegisterEntry
import com.munzenberger.money.data.api.transaction.TransactionId
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class GetPayeeRegisterUseCaseTest {

    private val payeeId = PayeeId()

    private val first = registerEntry(LocalDate(2026, 5, 1))
    private val second = registerEntry(LocalDate(2026, 5, 2))

    private val entriesFlow = MutableStateFlow(listOf(first, second))

    private val repository = mockk<MoneyRepository> {
        every { registerEntriesForPayee(payeeId) } returns entriesFlow
    }

    private val getPayeeRegister = GetPayeeRegisterUseCase()

    @Test
    fun `emits the payee's entries`() = runTest {
        getPayeeRegister(repository, payeeId).test {
            assertEquals(Result.success(listOf(first, second)), awaitItem())
        }
    }

    @Test
    fun `emits the entries again when they change`() = runTest {
        getPayeeRegister(repository, payeeId).test {
            awaitItem()

            val added = registerEntry(LocalDate(2026, 5, 3))
            entriesFlow.value = listOf(first, second, added)

            assertEquals(Result.success(listOf(first, second, added)), awaitItem())
        }
    }

    @Test
    fun `emits an empty list when the payee has no entries`() = runTest {
        entriesFlow.value = emptyList()

        getPayeeRegister(repository, payeeId).test {
            assertEquals(Result.success(emptyList()), awaitItem())
        }
    }

    @Test
    fun `emits failure when the entries flow throws`() = runTest {
        val error = IllegalStateException("query failed")
        every { repository.registerEntriesForPayee(payeeId) } returns flow { throw error }

        getPayeeRegister(repository, payeeId).test {
            assertEquals(error.message, awaitItem().exceptionOrNull()?.message)
            awaitComplete()
        }
    }

    private fun registerEntry(date: LocalDate) = PayeeRegisterEntry(
        transactionId = TransactionId(),
        accountId = AccountId(),
        accountName = "Checking",
        date = date,
        payeeId = payeeId,
        payeeName = "Grocer",
        amount = Money(-25),
        entries = emptyList(),
    )
}
