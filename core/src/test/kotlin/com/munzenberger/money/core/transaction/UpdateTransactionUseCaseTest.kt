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
        entries = listOf(
            TransactionInput.Entry(target = TransactionEntryTarget.Category(CategoryId()), amount = "1", memo = ""),
        ),
    )

    private val writer = mockk<MoneyWriter>(relaxUnitFun = true)
    private val repository = mockk<MoneyRepository> {
        every { transactionStatuses } returns flowOf(listOf(unreconciled, cleared))
        coEvery { transaction<Unit>(any()) } answers { firstArg<MoneyWriter.() -> Unit>().invoke(writer) }
    }

    private val updateTransaction = UpdateTransactionUseCase()

    @Test
    fun `updates the existing transaction, keeping its status`() = runTest {
        val result = updateTransaction(repository, existingTransaction, validInput)

        val transaction = slot<Transaction>()
        verify { writer.update(capture(transaction)) }
        verify(exactly = 0) { writer.add(any<Transaction>()) }
        assertEquals(transactionId, transaction.captured.id)
        assertEquals(cleared, transaction.captured.status)
        assertEquals(transaction.captured, assertIs<SaveTransactionResult.Success>(result).transaction.transaction)
    }

    @Test
    fun `a transaction moved to another account is unreconciled`() = runTest {
        updateTransaction(repository, existingTransaction, validInput.copy(accountId = AccountId()))

        val transaction = slot<Transaction>()
        verify { writer.update(capture(transaction)) }
        assertEquals(unreconciled, transaction.captured.status)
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
