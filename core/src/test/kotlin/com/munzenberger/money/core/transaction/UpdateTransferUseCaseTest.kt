package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransactionStatusId
import com.munzenberger.money.data.api.transaction.TransferEntry
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class UpdateTransferUseCaseTest {

    private val unreconciled = TransactionStatus(TransactionStatusId(1), TransactionStatusConstant.Unreconciled)
    private val cleared = TransactionStatus(TransactionStatusId(2), TransactionStatusConstant.Cleared)
    private val reconciled = TransactionStatus(TransactionStatusId(3), TransactionStatusConstant.Reconciled)

    private val transaction = Transaction(accountId = AccountId(), status = unreconciled)

    private val existingTransfer = TransferEntry(
        transactionId = transaction.id,
        accountId = AccountId(),
        amount = Money(-100),
        number = "1001",
        memo = "To savings",
        status = cleared,
        orderInTransaction = 2,
    )

    private val validInput = TransferInput(
        accountId = existingTransfer.accountId,
        type = TransactionType.Increase,
        number = "1001",
        amount = "1.00",
        memo = "To savings",
        isCleared = true,
    )

    private val writer = mockk<MoneyWriter>(relaxUnitFun = true)
    private val repository = mockk<MoneyRepository> {
        every { transactionById(transaction.id) } returns flowOf(transaction)
        every { transactionStatuses } returns flowOf(listOf(unreconciled, cleared, reconciled))
        coEvery { transaction<Unit>(any()) } answers { firstArg<MoneyWriter.() -> Unit>().invoke(writer) }
    }

    private val updateTransfer = UpdateTransferUseCase()

    /** The transfer the existing one is updated with. */
    private suspend fun updatedTransfer(
        existing: TransferEntry = existingTransfer,
        input: TransferInput = validInput,
    ): TransferEntry {
        updateTransfer(repository, existing, input)
        val transfer = slot<TransferEntry>()
        verify { writer.update(capture(transfer)) }
        return transfer.captured
    }

    @Test
    fun `updates the existing transfer`() = runTest {
        val accountId = AccountId()
        val input = validInput.copy(accountId = accountId, number = " 1002 ", amount = "2.50", memo = " Rent ")

        val result = updateTransfer(repository, existingTransfer, input)

        val transfer = slot<TransferEntry>()
        verify { writer.update(capture(transfer)) }
        verify(exactly = 0) { writer.add(any<TransferEntry>()) }
        val expected = existingTransfer.copy(
            accountId = accountId,
            amount = Money(-250),
            number = "1002",
            memo = "Rent",
            status = cleared,
        )
        assertEquals(expected, transfer.captured)
        assertEquals(expected, assertIs<UpdateTransferResult.Success>(result).transfer)
    }

    @Test
    fun `an increase in the transfer's account is negative for the entry`() = runTest {
        assertEquals(Money(-100), updatedTransfer(input = validInput.copy(type = TransactionType.Increase)).amount)
    }

    @Test
    fun `a decrease in the transfer's account is positive for the entry`() = runTest {
        assertEquals(Money(100), updatedTransfer(input = validInput.copy(type = TransactionType.Decrease)).amount)
    }

    @Test
    fun `a blank number and memo are saved as none`() = runTest {
        val transfer = updatedTransfer(input = validInput.copy(number = " ", memo = ""))

        assertNull(transfer.number)
        assertNull(transfer.memo)
    }

    @Test
    fun `a transfer that's no longer cleared is unreconciled`() = runTest {
        assertEquals(unreconciled, updatedTransfer(input = validInput.copy(isCleared = false)).status)
    }

    @Test
    fun `an unreconciled transfer can be cleared`() = runTest {
        val existing = existingTransfer.copy(status = unreconciled)

        assertEquals(cleared, updatedTransfer(existing, validInput.copy(isCleared = true)).status)
    }

    @Test
    fun `a reconciled transfer stays reconciled in the same account`() = runTest {
        val existing = existingTransfer.copy(status = reconciled)

        assertEquals(reconciled, updatedTransfer(existing, validInput.copy(isCleared = false)).status)
    }

    @Test
    fun `a reconciled transfer moved to another account takes the input's status`() = runTest {
        val existing = existingTransfer.copy(status = reconciled)
        val moved = validInput.copy(accountId = AccountId(), isCleared = false)

        assertEquals(unreconciled, updatedTransfer(existing, moved).status)
    }

    @Test
    fun `a cleared transfer moved to another account can stay cleared`() = runTest {
        val moved = validInput.copy(accountId = AccountId(), isCleared = true)

        assertEquals(cleared, updatedTransfer(input = moved).status)
    }

    @Test
    fun `a transfer without an account is invalid`() = runTest {
        assertInvalid(validInput.copy(accountId = null), TransferInputError.MissingAccount)
    }

    @Test
    fun `a transfer to the transaction's own account is invalid`() = runTest {
        assertInvalid(validInput.copy(accountId = transaction.accountId), TransferInputError.TransferToOwnAccount)
    }

    @Test
    fun `a blank amount is invalid`() = runTest {
        assertInvalid(validInput.copy(amount = " "), TransferInputError.InvalidAmount)
    }

    @Test
    fun `an amount that isn't a number is invalid`() = runTest {
        assertInvalid(validInput.copy(amount = "abc"), TransferInputError.InvalidAmount)
    }

    @Test
    fun `reports every invalid field`() = runTest {
        val result = updateTransfer(repository, existingTransfer, validInput.copy(accountId = null, amount = ""))

        assertEquals(
            setOf(TransferInputError.MissingAccount, TransferInputError.InvalidAmount),
            assertIs<UpdateTransferResult.Invalid>(result).errors,
        )
    }

    @Test
    fun `fails when the transfer's transaction isn't found`() = runTest {
        every { repository.transactionById(transaction.id) } returns flowOf(null)

        val result = updateTransfer(repository, existingTransfer, validInput)

        assertIs<EntityNotFoundException>(assertIs<UpdateTransferResult.Failure>(result).cause)
        coVerify(exactly = 0) { repository.transaction<Unit>(any()) }
    }

    @Test
    fun `fails when the write fails`() = runTest {
        val error = IllegalStateException("write failed")
        every { writer.update(any<TransferEntry>()) } throws error

        val result = updateTransfer(repository, existingTransfer, validInput)

        assertEquals(error, assertIs<UpdateTransferResult.Failure>(result).cause)
    }

    private suspend fun assertInvalid(input: TransferInput, error: TransferInputError) {
        val result = updateTransfer(repository, existingTransfer, input)

        assertEquals(setOf(error), assertIs<UpdateTransferResult.Invalid>(result).errors)
        coVerify(exactly = 0) { repository.transaction<Unit>(any()) }
    }
}
