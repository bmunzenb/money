package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransactionStatusId
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Validating and writing the transaction is covered by [ValidatedTransactionInputTest] and [SaveTransactionTest]. */
class CreateTransactionUseCaseTest {

    private val unreconciled = TransactionStatus(TransactionStatusId(1), TransactionStatusConstant.Unreconciled)

    private val validInput = TransactionInput(
        accountId = AccountId(),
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
        every { transactionStatuses } returns flowOf(listOf(unreconciled))
        coEvery { transaction<Unit>(any()) } answers { firstArg<MoneyWriter.() -> Unit>().invoke(writer) }
    }

    private val createTransaction = CreateTransactionUseCase()

    @Test
    fun `adds a new unreconciled transaction`() = runTest {
        val result = createTransaction(repository, validInput)

        val transaction = slot<Transaction>()
        verify { writer.add(capture(transaction)) }
        verify(exactly = 0) { writer.update(any<Transaction>()) }
        assertEquals(unreconciled, transaction.captured.status)
        assertEquals(transaction.captured, assertIs<SaveTransactionResult.Success>(result).transaction.transaction)
    }

    @Test
    fun `each new transaction gets its own id`() = runTest {
        createTransaction(repository, validInput)
        createTransaction(repository, validInput)

        val transactions = mutableListOf<Transaction>()
        verify { writer.add(capture(transactions)) }
        assertEquals(2, transactions.map { it.id }.distinct().size)
    }
}
