package com.munzenberger.money.core.payee

import com.munzenberger.money.data.api.payee.PayeeId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class ValidatedPayeeInputTest {

    private val payeeId = PayeeId()

    private val validInput = PayeeInput(
        name = "Corner Grocery",
        memo = "",
    )

    private fun PayeeInput.validPayee() =
        assertIs<ValidatedPayeeInput.Valid>(validate(payeeId)).payee

    @Test
    fun `a blank name is invalid`() {
        val result = validInput.copy(name = "  ").validate(payeeId)

        assertEquals(ValidatedPayeeInput.Invalid(setOf(PayeeInputError.BlankName)), result)
    }

    @Test
    fun `payee has the given id`() {
        assertEquals(payeeId, validInput.validPayee().id)
    }

    @Test
    fun `trims values and omits blank optionals`() {
        val payee = validInput.copy(name = "  Corner Grocery  ", memo = " \n ").validPayee()

        assertEquals("Corner Grocery", payee.name)
        assertNull(payee.memo)
    }

    @Test
    fun `keeps optional values`() {
        val payee = validInput.copy(memo = "Open late.\nCash only.").validPayee()

        assertEquals("Open late.\nCash only.", payee.memo)
    }
}
