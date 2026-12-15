package com.munzenberger.money.data.sqlite.reconcile

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.reconcile.ReconciliationEntry
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.sqlite.register.FixedClock
import com.munzenberger.money.data.sqlite.register.RegisterFixture
import com.munzenberger.money.data.sqlite.register.addCategoryEntry
import com.munzenberger.money.data.sqlite.register.addTransferEntry
import com.munzenberger.money.data.sqlite.register.cleared
import com.munzenberger.money.data.sqlite.register.createAccount
import com.munzenberger.money.data.sqlite.register.createCategory
import com.munzenberger.money.data.sqlite.register.createFixture
import com.munzenberger.money.data.sqlite.register.createPayee
import com.munzenberger.money.data.sqlite.register.createTransaction
import com.munzenberger.money.data.sqlite.register.reconciled
import com.munzenberger.money.data.sqlite.register.unreconciled
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalCoroutinesApi::class)
class SqliteReconciliationRepositoryTest {

    private val RegisterFixture.reconciliation get() = SqliteReconciliationRepository(database, dispatcher)

    private suspend fun RegisterFixture.entries(account: Account): List<ReconciliationEntry> =
        reconciliation.reconciliationEntriesForAccount(account.id).first()

    @Test
    fun `emits an empty list for an unknown account`() = runTest {
        val fixture = createFixture()
        assertTrue(fixture.reconciliation.reconciliationEntriesForAccount(AccountId()).first().isEmpty())
    }

    @Test
    fun `transaction is mapped with its payee, number, memo, amount and status`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val payee = fixture.createPayee("Grocer")
        val groceries = fixture.createCategory("Groceries")
        val transaction = fixture.createTransaction(
            account = account,
            payee = payee,
            number = "1001",
            memo = "Weekly shop",
            status = cleared,
        )
        fixture.addCategoryEntry(transaction, groceries, amount = -2500)

        val expected = ReconciliationEntry.Transaction(
            transactionId = transaction.id,
            date = transaction.date,
            number = "1001",
            payeeId = payee.id,
            payeeName = "Grocer",
            memo = "Weekly shop",
            amount = Money(-2500),
            status = cleared,
        )
        assertEquals(listOf<ReconciliationEntry>(expected), fixture.entries(account))
    }

    @Test
    fun `includes unreconciled and cleared transactions but not reconciled ones`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val unreconciledTransaction = fixture.createTransaction(account, status = unreconciled)
        val clearedTransaction = fixture.createTransaction(account, status = cleared)
        fixture.createTransaction(account, status = reconciled)

        assertEquals(
            listOf(unreconciledTransaction.id, clearedTransaction.id),
            fixture.entries(account).map { it.transactionId },
        )
    }

    @Test
    fun `transaction's amount is the sum of its category and transfer entries`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val savings = fixture.createAccount("Savings")
        val groceries = fixture.createCategory("Groceries")
        val household = fixture.createCategory("Household")
        val transaction = fixture.createTransaction(account)
        fixture.addCategoryEntry(transaction, groceries, amount = -2500, orderInTransaction = 0)
        fixture.addCategoryEntry(transaction, household, amount = -1000, orderInTransaction = 1)
        fixture.addTransferEntry(transaction, savings, amount = -5000, orderInTransaction = 2)

        assertEquals(Money(-8500), fixture.entries(account).single().amount)
    }

    @Test
    fun `transaction without entries has a zero amount`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        fixture.createTransaction(account)

        assertEquals(Money(0), fixture.entries(account).single().amount)
    }

    @Test
    fun `transfer into the account is mapped from its transaction, with its amount negated`() = runTest {
        val fixture = createFixture()
        val checking = fixture.createAccount("Checking")
        val savings = fixture.createAccount("Savings")
        val payee = fixture.createPayee("Bank")
        val transaction = fixture.createTransaction(checking, payee = payee, memo = "Parent memo")
        val transfer = fixture.addTransferEntry(
            transaction,
            savings,
            amount = -5000,
            number = "T1",
            memo = "Monthly savings",
            status = cleared,
        )

        val expected = ReconciliationEntry.Transfer(
            transferEntryId = transfer.id,
            transactionId = transaction.id,
            date = transaction.date,
            number = "T1",
            payeeId = payee.id,
            payeeName = "Bank",
            memo = "Monthly savings",
            amount = Money(5000),
            status = cleared,
            accountId = checking.id,
            accountName = "Checking",
        )
        assertEquals(listOf<ReconciliationEntry>(expected), fixture.entries(savings))
    }

    @Test
    fun `transfer goes by its own status, not its transaction's`() = runTest {
        val fixture = createFixture()
        val checking = fixture.createAccount("Checking")
        val savings = fixture.createAccount("Savings")
        val reconciledParent = fixture.createTransaction(checking, status = reconciled)
        val includedTransfer = fixture.addTransferEntry(reconciledParent, savings, amount = -100, status = unreconciled)
        val unreconciledParent = fixture.createTransaction(checking, status = unreconciled)
        fixture.addTransferEntry(unreconciledParent, savings, amount = -200, status = reconciled)

        val entries = fixture.entries(savings)
        assertEquals(
            listOf(includedTransfer.id),
            entries.map { (it as ReconciliationEntry.Transfer).transferEntryId },
        )
    }

    @Test
    fun `leaves out other accounts' transactions and their transfers to other accounts`() = runTest {
        val fixture = createFixture()
        val checking = fixture.createAccount("Checking")
        val savings = fixture.createAccount("Savings")
        val brokerage = fixture.createAccount("Brokerage")
        val savingsTransaction = fixture.createTransaction(savings)
        fixture.addTransferEntry(savingsTransaction, brokerage, amount = -100)

        assertTrue(fixture.entries(checking).isEmpty())
    }

    @Test
    fun `orders transactions and transfers by date, then by when their transaction was created`() = runTest {
        val fixture = createFixture()
        val checking = fixture.createAccount("Checking")
        val savings = fixture.createAccount("Savings")
        val later = fixture.createTransaction(checking, date = LocalDate(2024, 2, 1))
        val transferParent = fixture.createTransaction(savings, date = LocalDate(2024, 1, 15))
        fixture.addTransferEntry(transferParent, checking, amount = -100)
        val sameDayAfterTransfer = fixture.createTransaction(checking, date = LocalDate(2024, 1, 15))
        val earlier = fixture.createTransaction(checking, date = LocalDate(2024, 1, 1))

        assertEquals(
            listOf(earlier.id, transferParent.id, sameDayAfterTransfer.id, later.id),
            fixture.entries(checking).map { it.transactionId },
        )
    }

    @OptIn(ExperimentalUuidApi::class)
    @Test
    fun `entries created in the same millisecond are ordered by id`() = runTest {
        val fixture = createFixture(clock = FixedClock)
        val account = fixture.createAccount()
        val second = fixture.createTransaction(account, id = TransactionId(Uuid.parse(SECOND_ID)))
        val first = fixture.createTransaction(account, id = TransactionId(Uuid.parse(FIRST_ID)))

        assertEquals(listOf(first.id, second.id), fixture.entries(account).map { it.transactionId })
    }

    @Test
    fun `emits again when an entry is reconciled or its amount changes`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val groceries = fixture.createCategory("Groceries")
        val transaction = fixture.createTransaction(account)
        val entry = fixture.addCategoryEntry(transaction, groceries, amount = -100)

        val emissions = mutableListOf<List<ReconciliationEntry>>()
        val job = launch { fixture.reconciliation.reconciliationEntriesForAccount(account.id).toList(emissions) }
        advanceUntilIdle()

        fixture.categoryEntries.update(entry.copy(amount = Money(-300)))
        advanceUntilIdle()
        assertEquals(listOf(Money(-300)), emissions.last().map { it.amount })

        fixture.transactions.update(transaction.copy(status = reconciled))
        advanceUntilIdle()
        assertTrue(emissions.last().isEmpty())

        job.cancel()
    }

    private companion object {
        const val FIRST_ID = "00000000-0000-7000-8000-000000000001"
        const val SECOND_ID = "00000000-0000-7000-8000-000000000002"
    }
}
