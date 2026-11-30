package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.transaction.CategoryEntry
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionId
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
import io.mockk.verifyOrder
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SaveTransactionTest {

    private val transactionId = TransactionId()

    private val unreconciled = TransactionStatus(TransactionStatusId(1), TransactionStatusConstant.Unreconciled)
    private val cleared = TransactionStatus(TransactionStatusId(2), TransactionStatusConstant.Cleared)
    private val reconciled = TransactionStatus(TransactionStatusId(3), TransactionStatusConstant.Reconciled)

    private val foodEntry = TransactionInput.Entry(
        target = TransactionEntryTarget.Category(CategoryId()),
        amount = "12.34",
        memo = "",
    )
    private val savingsEntry = TransactionInput.Entry(
        target = TransactionEntryTarget.Transfer(AccountId()),
        amount = "5",
        memo = "",
    )

    private val validInput = TransactionInput(
        accountId = AccountId(),
        payeeName = "",
        payee = null,
        date = LocalDate(2026, 11, 30),
        type = TransactionType.Decrease,
        number = "",
        memo = "",
        entries = listOf(foodEntry, savingsEntry),
    )

    private val writer = mockk<MoneyWriter>(relaxUnitFun = true)
    private val repository = mockk<MoneyRepository> {
        every { transactionStatuses } returns flowOf(listOf(unreconciled, cleared, reconciled))
        coEvery { transaction<Unit>(any()) } answers { firstArg<MoneyWriter.() -> Unit>().invoke(writer) }
    }

    /** The transactions passed to the `write` block, in order. */
    private val written = mutableListOf<Transaction>()

    private suspend fun saveTransaction(input: TransactionInput, status: TransactionStatus? = null) =
        repository.saveTransaction(input, transactionId, status) { transaction ->
            written += transaction
            update(transaction)
        }

    @Test
    fun `invalid input is reported without reading or writing`() = runTest {
        val result = saveTransaction(validInput.copy(accountId = null))

        assertEquals(SaveTransactionResult.Invalid(setOf(TransactionInputError.MissingAccount)), result)
        verify(exactly = 0) { repository.transactionStatuses }
        coVerify(exactly = 0) { repository.transaction<Any?>(any()) }
        assertTrue(written.isEmpty())
    }

    @Test
    fun `writes the validated transaction and then its entries`() = runTest {
        val result = saveTransaction(validInput)

        val transaction = written.single()
        assertEquals(transactionId, transaction.id)
        val categoryEntry = slot<CategoryEntry>()
        val transferEntry = slot<TransferEntry>()
        verifyOrder {
            writer.update(transaction)
            writer.add(capture(categoryEntry))
            writer.add(capture(transferEntry))
        }
        assertEquals(
            SaveTransactionResult.Success(
                TransactionWithEntries(transaction, listOf(categoryEntry.captured, transferEntry.captured)),
            ),
            result,
        )
        assertEquals(transactionId, categoryEntry.captured.transactionId)
        assertEquals(transactionId, transferEntry.captured.transactionId)
    }

    @Test
    fun `a transaction without a status is unreconciled`() = runTest {
        saveTransaction(validInput)

        assertEquals(unreconciled, written.single().status)
    }

    @Test
    fun `keeps the given status`() = runTest {
        saveTransaction(validInput, status = reconciled)

        assertEquals(reconciled, written.single().status)
    }

    @Test
    fun `a new transfer is unreconciled`() = runTest {
        saveTransaction(validInput, status = reconciled)

        val transferEntry = slot<TransferEntry>()
        verify { writer.add(capture(transferEntry)) }
        assertEquals(unreconciled, transferEntry.captured.status)
    }

    @Test
    fun `adds a new payee before writing the transaction`() = runTest {
        saveTransaction(validInput.copy(payeeName = "Grocer"))

        val payee = slot<Payee>()
        verifyOrder {
            writer.add(capture(payee))
            writer.update(any<Transaction>())
        }
        assertEquals(payee.captured.id, written.single().payeeId)
    }

    @Test
    fun `does not add an existing payee`() = runTest {
        saveTransaction(validInput.copy(payeeName = "Grocer", payee = Payee(name = "Grocer")))

        verify(exactly = 0) { writer.add(any<Payee>()) }
    }

    @Test
    fun `fails when there's no unreconciled status`() = runTest {
        every { repository.transactionStatuses } returns flowOf(listOf(reconciled))

        val result = saveTransaction(validInput)

        assertIs<SaveTransactionResult.Failure>(result)
        coVerify(exactly = 0) { repository.transaction<Any?>(any()) }
    }

    @Test
    fun `fails when the transaction throws`() = runTest {
        val error = IllegalStateException("write failed")
        coEvery { repository.transaction<Unit>(any()) } throws error

        val result = saveTransaction(validInput)

        assertIs<SaveTransactionResult.Failure>(result)
        assertSame(error, result.cause)
    }
}
