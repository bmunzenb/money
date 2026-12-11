package com.munzenberger.money.core.payee

import app.cash.turbine.test
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeWithLastTransactionDate
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class GetPayeesUseCaseTest {

    private val grocer = PayeeWithLastTransactionDate(Payee(name = "grocer"), LocalDate(2024, 3, 1))
    private val bank = PayeeWithLastTransactionDate(Payee(name = "Bank"), null)
    private val utility = PayeeWithLastTransactionDate(Payee(name = "Utility"), LocalDate(2024, 1, 15))

    private val payees = MutableStateFlow(listOf(utility, grocer, bank))

    private val repository = mockk<MoneyRepository> {
        every { payeesWithLastTransactionDate } returns this@GetPayeesUseCaseTest.payees
    }

    private val getPayees = GetPayeesUseCase()

    @Test
    fun `emits the payees with their last transaction dates sorted by name ignoring case`() = runTest {
        getPayees(repository).test {
            assertEquals(Result.success(listOf(bank, grocer, utility)), awaitItem())
        }
    }

    @Test
    fun `emits new payees when they change`() = runTest {
        getPayees(repository).test {
            awaitItem()

            val updatedGrocer = grocer.copy(lastTransactionDate = LocalDate(2024, 4, 2))
            payees.value = listOf(updatedGrocer, bank)

            assertEquals(Result.success(listOf(bank, updatedGrocer)), awaitItem())
        }
    }

    @Test
    fun `emits failure when payees flow throws`() = runTest {
        val error = IllegalStateException("query failed")
        every { repository.payeesWithLastTransactionDate } returns flow { throw error }

        getPayees(repository).test {
            assertEquals(error.message, awaitItem().exceptionOrNull()?.message)
            awaitComplete()
        }
    }
}
