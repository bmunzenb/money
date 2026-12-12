package com.munzenberger.money.data.sqlite.transaction

import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.account.AccountClass
import com.munzenberger.money.data.api.account.AccountClassConstant
import com.munzenberger.money.data.api.account.AccountClassId
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.account.AccountType
import com.munzenberger.money.data.api.account.AccountTypeConstant
import com.munzenberger.money.data.api.account.AccountTypeId
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransactionStatusId
import com.munzenberger.money.data.api.transaction.TransferEntry
import com.munzenberger.money.data.api.transaction.TransferEntryId
import com.munzenberger.money.data.api.transaction.remove
import com.munzenberger.money.data.sqlite.MoneyDatabase
import com.munzenberger.money.data.sqlite.account.SqliteAccountRepository
import com.munzenberger.money.data.sqlite.createTestDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SqliteTransferEntryRepositoryTest {

    private val checking = AccountType(
        id = AccountTypeId(2),
        accountClass = AccountClass(id = AccountClassId(1), value = AccountClassConstant.Asset),
        value = AccountTypeConstant.Checking,
    )

    private val unreconciled = TransactionStatus(
        id = TransactionStatusId(1),
        value = TransactionStatusConstant.Unreconciled,
    )
    private val cleared = TransactionStatus(id = TransactionStatusId(2), value = TransactionStatusConstant.Cleared)

    private fun createAccount(database: MoneyDatabase, dispatcher: CoroutineDispatcher): AccountId {
        val account = Account(name = "Checking", accountType = checking)
        SqliteAccountRepository(database, dispatcher).add(account)
        return account.id
    }

    private fun createTransaction(
        database: MoneyDatabase,
        dispatcher: CoroutineDispatcher,
        accountId: AccountId,
    ): TransactionId {
        val transaction = Transaction(accountId = accountId, date = LocalDate(2024, 1, 15), status = unreconciled)
        SqliteTransactionRepository(database, dispatcher).add(transaction)
        return transaction.id
    }

    private fun createRepository(database: MoneyDatabase, context: CoroutineDispatcher): SqliteTransferEntryRepository =
        SqliteTransferEntryRepository(database, context)

    @Test
    fun `transferEntriesByTransactionId emits empty list when no transfer entries exist`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        assertTrue(repository.transferEntriesByTransactionId(transactionId).first().isEmpty())
    }

    @Test
    fun `transferEntryById emits null when no transfer entry has the id`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        repository.add(
            TransferEntry(
                transactionId = transactionId,
                accountId = accountId,
                amount = Money(1000),
                status = unreconciled,
                orderInTransaction = 0,
            )
        )
        assertNull(repository.transferEntryById(TransferEntryId()).first())
    }

    @Test
    fun `transferEntryById emits the transfer entry with the id`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val transferEntry = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(-500),
            number = "1001",
            memo = "Transfer",
            status = cleared,
            orderInTransaction = 0,
        )
        repository.add(transferEntry)
        repository.add(transferEntry.copy(id = TransferEntryId(), number = "1002", orderInTransaction = 1))
        assertEquals(transferEntry, repository.transferEntryById(transferEntry.id).first())
    }

    @Test
    fun `transferEntryById re-emits when the transfer entry is updated and null when it's removed`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val transferEntry = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(1000),
            status = unreconciled,
            orderInTransaction = 0,
        )
        repository.add(transferEntry)
        val emissions = mutableListOf<TransferEntry?>()
        backgroundScope.launch(dispatcher) {
            repository.transferEntryById(transferEntry.id).toList(emissions)
        }
        val updated = transferEntry.copy(number = "1003", status = cleared)
        repository.update(updated)
        repository.removeById(transferEntry.id)
        assertEquals(listOf(transferEntry, updated, null), emissions)
    }

    @Test
    fun `add inserts a transfer entry`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val transferEntry = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(1000),
            status = unreconciled,
            orderInTransaction = 0,
        )
        repository.add(transferEntry)
        assertEquals(listOf(transferEntry), repository.transferEntriesByTransactionId(transactionId).first())
    }

    @Test
    fun `add inserts a transfer entry with a number and memo`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val transferEntry = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(-500),
            number = "1001",
            memo = "Transfer",
            status = unreconciled,
            orderInTransaction = 0,
        )
        repository.add(transferEntry)
        assertEquals(listOf(transferEntry), repository.transferEntriesByTransactionId(transactionId).first())
    }

    @Test
    fun `add inserts multiple transfer entries`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val entry1 = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(1000),
            status = unreconciled,
            orderInTransaction = 0,
        )
        val entry2 = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(-1000),
            status = unreconciled,
            orderInTransaction = 1,
        )
        repository.add(entry1)
        repository.add(entry2)
        val entries = repository.transferEntriesByTransactionId(transactionId).first()
        assertEquals(2, entries.size)
        assertContains(entries, entry1)
        assertContains(entries, entry2)
    }

    @Test
    fun `transferEntriesByTransactionId only returns entries for the specified transaction`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId1 = createTransaction(database, dispatcher, accountId)
        val transactionId2 = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val entry1 = TransferEntry(
            transactionId = transactionId1,
            accountId = accountId,
            amount = Money(1000),
            status = unreconciled,
            orderInTransaction = 0,
        )
        val entry2 = TransferEntry(
            transactionId = transactionId2,
            accountId = accountId,
            amount = Money(2000),
            status = unreconciled,
            orderInTransaction = 0,
        )
        repository.add(entry1)
        repository.add(entry2)
        assertEquals(listOf(entry1), repository.transferEntriesByTransactionId(transactionId1).first())
    }

    @Test
    fun `update modifies the amount and status of an existing transfer entry`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val original = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(1000),
            status = unreconciled,
            orderInTransaction = 0,
        )
        repository.add(original)
        val updated = original.copy(amount = Money(2000), status = cleared)
        repository.update(updated)
        assertEquals(listOf(updated), repository.transferEntriesByTransactionId(transactionId).first())
    }

    @Test
    fun `update does not affect other transfer entries`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val entry1 = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(1000),
            status = unreconciled,
            orderInTransaction = 0,
        )
        val entry2 = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(2000),
            status = unreconciled,
            orderInTransaction = 1,
        )
        repository.add(entry1)
        repository.add(entry2)
        val updatedEntry1 = entry1.copy(memo = "Updated")
        repository.update(updatedEntry1)
        val entries = repository.transferEntriesByTransactionId(transactionId).first()
        assertContains(entries, updatedEntry1)
        assertContains(entries, entry2)
    }

    @Test
    fun `update of unknown ID throws and leaves transfer entries unchanged`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val original = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(1000),
            status = unreconciled,
            orderInTransaction = 0,
        )
        repository.add(original)
        val updated = original.copy(id = TransferEntryId(), amount = Money(2000), status = cleared)
        assertFailsWith<EntityNotFoundException> { repository.update(updated) }
        assertEquals(listOf(original), repository.transferEntriesByTransactionId(transactionId).first())
    }

    @Test
    fun `removeById removes a transfer entry`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val transferEntry = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(1000),
            status = unreconciled,
            orderInTransaction = 0,
        )
        repository.add(transferEntry)
        repository.removeById(transferEntry.id)
        assertTrue(repository.transferEntriesByTransactionId(transactionId).first().isEmpty())
    }

    @Test
    fun `removeById only removes the specified transfer entry`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val entry1 = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(1000),
            status = unreconciled,
            orderInTransaction = 0,
        )
        val entry2 = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(2000),
            status = unreconciled,
            orderInTransaction = 1,
        )
        repository.add(entry1)
        repository.add(entry2)
        repository.removeById(entry2.id)
        assertEquals(listOf(entry1), repository.transferEntriesByTransactionId(transactionId).first())
    }

    @Test
    fun `removeById of unknown ID leaves transfer entries unchanged`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val transferEntry = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(1000),
            status = unreconciled,
            orderInTransaction = 0,
        )
        repository.add(transferEntry)
        repository.removeById(TransferEntryId())
        assertEquals(listOf(transferEntry), repository.transferEntriesByTransactionId(transactionId).first())
    }

    @Test
    fun `remove deletes a transfer entry by reference`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val transferEntry = TransferEntry(
            transactionId = transactionId,
            accountId = accountId,
            amount = Money(1000),
            status = unreconciled,
            orderInTransaction = 0,
        )
        repository.add(transferEntry)
        repository.remove(transferEntry)
        assertTrue(repository.transferEntriesByTransactionId(transactionId).first().isEmpty())
    }

    @Test
    fun `removeTransferEntriesByTransactionId removes only that transaction's transfer entries`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val transactionId1 = createTransaction(database, dispatcher, accountId)
        val transactionId2 = createTransaction(database, dispatcher, accountId)
        val repository = createRepository(database, dispatcher)
        val entry1 = TransferEntry(
            transactionId = transactionId1,
            accountId = accountId,
            amount = Money(1000),
            status = unreconciled,
            orderInTransaction = 0,
        )
        val entry2 = entry1.copy(id = TransferEntryId(), amount = Money(2000), orderInTransaction = 1)
        val otherEntry = entry1.copy(id = TransferEntryId(), transactionId = transactionId2)
        repository.add(entry1)
        repository.add(entry2)
        repository.add(otherEntry)
        repository.removeTransferEntriesByTransactionId(transactionId1)
        assertTrue(repository.transferEntriesByTransactionId(transactionId1).first().isEmpty())
        assertEquals(listOf(otherEntry), repository.transferEntriesByTransactionId(transactionId2).first())
    }
}
