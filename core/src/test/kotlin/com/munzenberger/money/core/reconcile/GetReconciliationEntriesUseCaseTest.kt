package com.munzenberger.money.core.reconcile

import app.cash.turbine.test
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.reconcile.ReconciliationEntry
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransactionStatusId
import com.munzenberger.money.data.api.transaction.TransferEntryId
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class GetReconciliationEntriesUseCaseTest {

    private val accountId = AccountId()

    private val unreconciled = TransactionStatus(TransactionStatusId(1), TransactionStatusConstant.Unreconciled)
    private val cleared = TransactionStatus(TransactionStatusId(2), TransactionStatusConstant.Cleared)

    private val deposit = ReconciliationEntry.Transaction(
        transactionId = TransactionId(),
        date = LocalDate(2024, 3, 1),
        number = null,
        payeeId = null,
        payeeName = "Employer",
        memo = null,
        amount = Money(100_00),
        status = cleared,
    )

    private val transfer = ReconciliationEntry.Transfer(
        transferEntryId = TransferEntryId(),
        transactionId = TransactionId(),
        date = LocalDate(2024, 3, 2),
        number = "101",
        payeeId = null,
        payeeName = null,
        memo = "Savings",
        amount = Money(-25_00),
        status = unreconciled,
        accountId = AccountId(),
        accountName = "Savings",
    )

    private val entries = MutableStateFlow<List<ReconciliationEntry>>(listOf(deposit, transfer))

    private val repository = mockk<MoneyRepository> {
        every { reconciliationEntriesForAccount(accountId) } returns this@GetReconciliationEntriesUseCaseTest.entries
    }

    private val getReconciliationEntries = GetReconciliationEntriesUseCase()

    @Test
    fun `emits the account's entries in the repository's order`() = runTest {
        getReconciliationEntries(repository, accountId).test {
            assertEquals(Result.success(listOf(deposit, transfer)), awaitItem())
        }
    }

    @Test
    fun `emits new entries when they change`() = runTest {
        getReconciliationEntries(repository, accountId).test {
            awaitItem()

            val clearedTransfer = transfer.copy(status = cleared)
            entries.value = listOf(deposit, clearedTransfer)

            assertEquals(Result.success(listOf(deposit, clearedTransfer)), awaitItem())
        }
    }

    @Test
    fun `emits failure when entries flow throws`() = runTest {
        val error = IllegalStateException("query failed")
        every { repository.reconciliationEntriesForAccount(accountId) } returns flow { throw error }

        getReconciliationEntries(repository, accountId).test {
            assertEquals(error.message, awaitItem().exceptionOrNull()?.message)
            awaitComplete()
        }
    }
}
