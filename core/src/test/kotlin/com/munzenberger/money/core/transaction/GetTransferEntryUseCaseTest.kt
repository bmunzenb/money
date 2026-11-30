package com.munzenberger.money.core.transaction

import app.cash.turbine.test
import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransactionStatusId
import com.munzenberger.money.data.api.transaction.TransferEntry
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class GetTransferEntryUseCaseTest {

    private val unreconciled = TransactionStatus(TransactionStatusId(1), TransactionStatusConstant.Unreconciled)

    private val transferEntry = TransferEntry(
        transactionId = TransactionId(),
        accountId = AccountId(),
        amount = Money(-100),
        number = "1001",
        status = unreconciled,
        orderInTransaction = 0,
    )

    private val transferEntryFlow = MutableStateFlow<TransferEntry?>(transferEntry)

    private val repository = mockk<MoneyRepository> {
        every { transferEntryById(transferEntry.id) } returns transferEntryFlow
    }

    private val getTransferEntry = GetTransferEntryUseCase()

    @Test
    fun `emits the transfer entry`() = runTest {
        getTransferEntry(repository, transferEntry.id).test {
            assertEquals(Result.success(transferEntry), awaitItem())
        }
    }

    @Test
    fun `emits the transfer entry again when it changes`() = runTest {
        getTransferEntry(repository, transferEntry.id).test {
            awaitItem()

            val withMemo = transferEntry.copy(memo = "To savings")
            transferEntryFlow.value = withMemo

            assertEquals(withMemo, awaitItem().getOrThrow())
        }
    }

    @Test
    fun `emits a not-found failure when there's no such transfer entry`() = runTest {
        transferEntryFlow.value = null

        getTransferEntry(repository, transferEntry.id).test {
            assertIs<EntityNotFoundException>(awaitItem().exceptionOrNull())
        }
    }

    @Test
    fun `emits failure when the transfer entry flow throws`() = runTest {
        val error = IllegalStateException("query failed")
        every { repository.transferEntryById(transferEntry.id) } returns flow { throw error }

        getTransferEntry(repository, transferEntry.id).test {
            assertEquals(error.message, awaitItem().exceptionOrNull()?.message)
            awaitComplete()
        }
    }
}
