package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.transaction.CategoryEntry
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransactionStatusId
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Validating and writing the transaction is covered by [ValidatedTransactionInputTest] and [SaveTransactionTest]. */
class UpdateTransactionUseCaseTest {

    private val unreconciled = TransactionStatus(TransactionStatusId(1), TransactionStatusConstant.Unreconciled)
    private val cleared = TransactionStatus(TransactionStatusId(2), TransactionStatusConstant.Cleared)
    private val reconciled = TransactionStatus(TransactionStatusId(3), TransactionStatusConstant.Reconciled)

    private val existingTransaction = Transaction(accountId = AccountId(), status = cleared)
    private val transactionId = existingTransaction.id

    private val validInput = TransactionInput(
        accountId = existingTransaction.accountId,
        payeeName = "",
        payee = null,
        date = LocalDate(2026, 11, 30),
        type = TransactionType.Decrease,
        number = "",
        memo = "",
        isCleared = false,
        entries = listOf(
            TransactionInput.Entry(target = TransactionEntryTarget.Category(CategoryId()), amount = "1", memo = ""),
        ),
    )

    private val writer = mockk<MoneyWriter>(relaxUnitFun = true)
    private val repository = mockk<MoneyRepository> {
        every { transactionStatuses } returns flowOf(listOf(unreconciled, cleared, reconciled))
        coEvery { transaction<Unit>(any()) } answers { firstArg<MoneyWriter.() -> Unit>().invoke(writer) }
    }

    private val updateTransaction = UpdateTransactionUseCase()

    /** The status the existing transaction is updated with. */
    private suspend fun updatedStatus(existing: Transaction, input: TransactionInput): TransactionStatus {
        updateTransaction(repository, existing, input)
        val transaction = slot<Transaction>()
        verify { writer.update(capture(transaction)) }
        return transaction.captured.status
    }

    @Test
    fun `updates the existing transaction`() = runTest {
        val result = updateTransaction(repository, existingTransaction, validInput.copy(isCleared = true))

        val transaction = slot<Transaction>()
        verify { writer.update(capture(transaction)) }
        verify(exactly = 0) { writer.add(any<Transaction>()) }
        assertEquals(transactionId, transaction.captured.id)
        assertEquals(cleared, transaction.captured.status)
        assertEquals(transaction.captured, assertIs<SaveTransactionResult.Success>(result).transaction.transaction)
    }

    @Test
    fun `a transaction that's no longer cleared is unreconciled`() = runTest {
        assertEquals(unreconciled, updatedStatus(existingTransaction, validInput.copy(isCleared = false)))
    }

    @Test
    fun `an unreconciled transaction can be cleared`() = runTest {
        val existing = existingTransaction.copy(status = unreconciled)

        assertEquals(cleared, updatedStatus(existing, validInput.copy(isCleared = true)))
    }

    @Test
    fun `a reconciled transaction stays reconciled in the same account`() = runTest {
        val existing = existingTransaction.copy(status = reconciled)

        assertEquals(reconciled, updatedStatus(existing, validInput.copy(isCleared = false)))
    }

    @Test
    fun `a reconciled transaction moved to another account takes the input's status`() = runTest {
        val existing = existingTransaction.copy(status = reconciled)
        val moved = validInput.copy(accountId = AccountId())

        assertEquals(unreconciled, updatedStatus(existing, moved.copy(isCleared = false)))
    }

    @Test
    fun `a cleared transaction moved to another account can stay cleared`() = runTest {
        val moved = validInput.copy(accountId = AccountId(), isCleared = true)

        assertEquals(cleared, updatedStatus(existingTransaction, moved))
    }

    @Test
    fun `replaces the transaction's entries`() = runTest {
        updateTransaction(repository, existingTransaction, validInput)

        verifyOrder {
            writer.removeCategoryEntriesByTransactionId(transactionId)
            writer.removeTransferEntriesByTransactionId(transactionId)
            writer.add(any<CategoryEntry>())
        }
    }
}
