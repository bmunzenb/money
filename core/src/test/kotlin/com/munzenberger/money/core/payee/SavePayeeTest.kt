package com.munzenberger.money.core.payee

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeId
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SavePayeeTest {

    private val payeeId = PayeeId()

    private val validInput = PayeeInput(
        name = "Corner Grocery",
        memo = "",
    )

    private val writer = mockk<MoneyWriter>(relaxUnitFun = true)
    private val repository = mockk<MoneyRepository> {
        coEvery { transaction<Unit>(any()) } answers { firstArg<MoneyWriter.() -> Unit>().invoke(writer) }
    }

    /** The payees passed to the `write` block, in order. */
    private val written = mutableListOf<Payee>()

    private suspend fun savePayee(input: PayeeInput) =
        repository.savePayee(input, payeeId) { payee ->
            written += payee
            update(payee)
        }

    @Test
    fun `invalid input is reported without writing`() = runTest {
        val result = savePayee(validInput.copy(name = ""))

        assertEquals(SavePayeeResult.Invalid(setOf(PayeeInputError.BlankName)), result)
        coVerify(exactly = 0) { repository.transaction<Any?>(any()) }
        assertTrue(written.isEmpty())
    }

    @Test
    fun `writes the validated payee`() = runTest {
        val result = savePayee(validInput.copy(name = "  Corner Grocery  "))

        val payee = written.single()
        assertEquals(SavePayeeResult.Success(payee), result)
        assertEquals(payeeId, payee.id)
        assertEquals("Corner Grocery", payee.name)
        verify { writer.update(payee) }
    }

    @Test
    fun `fails when the transaction throws`() = runTest {
        val error = IllegalStateException("write failed")
        coEvery { repository.transaction<Unit>(any()) } throws error
        val result = savePayee(validInput)

        assertIs<SavePayeeResult.Failure>(result)
        assertSame(error, result.cause)
    }
}
