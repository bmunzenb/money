package com.munzenberger.money.core.payee

import app.cash.turbine.test
import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.payee.Payee
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class GetPayeeUseCaseTest {

    private val payee = Payee(name = "Grocery Store", memo = "Weekly")

    private val payeeFlow = MutableStateFlow<Payee?>(payee)

    private val repository = mockk<MoneyRepository> {
        every { payeeById(payee.id) } returns payeeFlow
    }

    private val getPayee = GetPayeeUseCase()

    @Test
    fun `emits the payee`() = runTest {
        getPayee(repository, payee.id).test {
            assertEquals(Result.success(payee), awaitItem())
        }
    }

    @Test
    fun `emits the payee again when it changes`() = runTest {
        getPayee(repository, payee.id).test {
            awaitItem()

            val renamed = payee.copy(name = "Supermarket")
            payeeFlow.value = renamed

            assertEquals(Result.success(renamed), awaitItem())
        }
    }

    @Test
    fun `emits a not-found failure when there's no such payee`() = runTest {
        payeeFlow.value = null

        getPayee(repository, payee.id).test {
            assertIs<EntityNotFoundException>(awaitItem().exceptionOrNull())
        }
    }

    @Test
    fun `emits failure when the payee flow throws`() = runTest {
        val error = IllegalStateException("query failed")
        every { repository.payeeById(payee.id) } returns flow { throw error }

        getPayee(repository, payee.id).test {
            assertEquals(error.message, awaitItem().exceptionOrNull()?.message)
            awaitComplete()
        }
    }
}
