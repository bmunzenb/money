package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.transaction.TransactionId
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verifyOrder
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DeleteTransactionUseCaseTest {

    private val transactionId = TransactionId()

    private val writer = mockk<MoneyWriter>(relaxUnitFun = true)
    private val repository = mockk<MoneyRepository> {
        coEvery { transaction<Unit>(any()) } answers { firstArg<MoneyWriter.() -> Unit>().invoke(writer) }
    }

    private val deleteTransaction = DeleteTransactionUseCase()

    @Test
    fun `removes the transaction's entries, then the transaction`() = runTest {
        val result = deleteTransaction(repository, transactionId)

        assertTrue(result.isSuccess)
        verifyOrder {
            writer.removeCategoryEntriesByTransactionId(transactionId)
            writer.removeTransferEntriesByTransactionId(transactionId)
            writer.removeById(transactionId)
        }
    }

    @Test
    fun `a failed write is returned as a failure`() = runTest {
        val error = IllegalStateException("write failed")
        every { writer.removeById(transactionId) } throws error

        val result = deleteTransaction(repository, transactionId)

        assertSame(error, result.exceptionOrNull())
    }
}
