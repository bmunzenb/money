package com.munzenberger.money.core.payee

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeId
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Validating and writing the payee is covered by [ValidatedPayeeInputTest] and [SavePayeeTest]. */
class UpdatePayeeUseCaseTest {

    private val payeeId = PayeeId()

    private val validInput = PayeeInput(
        name = "Corner Grocery",
        memo = "",
    )

    private val writer = mockk<MoneyWriter>(relaxUnitFun = true)
    private val repository = mockk<MoneyRepository> {
        coEvery { transaction<Unit>(any()) } answers { firstArg<MoneyWriter.() -> Unit>().invoke(writer) }
    }

    private val updatePayee = UpdatePayeeUseCase()

    @Test
    fun `updates the payee with the given id`() = runTest {
        val result = updatePayee(repository, payeeId, validInput)

        val payee = slot<Payee>()
        verify { writer.update(capture(payee)) }
        verify(exactly = 0) { writer.add(any<Payee>()) }
        assertEquals(payeeId, payee.captured.id)
        assertEquals(SavePayeeResult.Success(payee.captured), result)
    }
}
