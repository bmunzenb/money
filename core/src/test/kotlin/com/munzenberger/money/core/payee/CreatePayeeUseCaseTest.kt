package com.munzenberger.money.core.payee

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.payee.Payee
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** Validating and writing the payee is covered by [ValidatedPayeeInputTest] and [SavePayeeTest]. */
class CreatePayeeUseCaseTest {

    private val validInput = PayeeInput(
        name = "Corner Grocery",
        memo = "",
    )

    private val writer = mockk<MoneyWriter>(relaxUnitFun = true)
    private val repository = mockk<MoneyRepository> {
        coEvery { transaction<Unit>(any()) } answers { firstArg<MoneyWriter.() -> Unit>().invoke(writer) }
    }

    private val createPayee = CreatePayeeUseCase()

    @Test
    fun `adds the payee`() = runTest {
        val result = createPayee(repository, validInput)

        val payee = slot<Payee>()
        verify { writer.add(capture(payee)) }
        verify(exactly = 0) { writer.update(any<Payee>()) }
        assertEquals(SavePayeeResult.Success(payee.captured), result)
    }

    @Test
    fun `each payee gets a new id`() = runTest {
        createPayee(repository, validInput)
        createPayee(repository, validInput)

        val payees = mutableListOf<Payee>()
        verify(exactly = 2) { writer.add(capture(payees)) }
        assertNotEquals(payees[0].id, payees[1].id)
    }
}
