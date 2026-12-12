package com.munzenberger.money.data.sqlite.transaction

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.account.AccountClass
import com.munzenberger.money.data.api.account.AccountClassConstant
import com.munzenberger.money.data.api.account.AccountClassId
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.account.AccountType
import com.munzenberger.money.data.api.account.AccountTypeConstant
import com.munzenberger.money.data.api.account.AccountTypeId
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransactionStatusId
import com.munzenberger.money.data.api.transaction.remove
import com.munzenberger.money.data.sqlite.MoneyDatabase
import com.munzenberger.money.data.sqlite.createMoneyDatabase
import com.munzenberger.money.data.sqlite.account.SqliteAccountRepository
import com.munzenberger.money.data.sqlite.createTestDatabase
import com.munzenberger.money.data.sqlite.createTestJdbcDriver
import com.munzenberger.money.data.sqlite.payee.SqlitePayeeRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SqliteTransactionRepositoryTest {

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
    private val reconciled = TransactionStatus(
        id = TransactionStatusId(3),
        value = TransactionStatusConstant.Reconciled,
    )

    private fun createAccount(database: MoneyDatabase, dispatcher: CoroutineDispatcher): AccountId {
        val account = Account(name = "Checking", accountType = checking)
        SqliteAccountRepository(database, dispatcher).add(account)
        return account.id
    }

    private fun createRepository(database: MoneyDatabase, context: CoroutineDispatcher): SqliteTransactionRepository =
        SqliteTransactionRepository(database, context)

    private class FixedClock(var now: Instant) : Clock {
        override fun now(): Instant = now
    }

    private fun SqlDriver.selectCreated(transactionId: TransactionId): Long =
        executeQuery(
            identifier = null,
            sql = """SELECT created FROM "Transaction" WHERE id = ?""",
            mapper = { cursor ->
                cursor.next()
                QueryResult.Value(cursor.getLong(0)!!)
            },
            parameters = 1,
        ) { bindBytes(0, transactionId.value.toByteArray()) }.value


    @Test
    fun `add inserts a transaction`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        val transaction = Transaction(
            accountId = accountId,
            date = LocalDate(2024, 1, 15),
            memo = "Groceries",
            status = unreconciled,
        )
        repository.add(transaction)
        assertEquals(transaction, repository.transactionById(transaction.id).first())
    }

    @Test
    fun `add inserts a transaction with a payee`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val payee = Payee(name = "Grocery Store")
        SqlitePayeeRepository(database, dispatcher).add(payee)
        val repository = createRepository(database, dispatcher)
        val transaction = Transaction(
            accountId = accountId,
            payeeId = payee.id,
            date = LocalDate(2024, 1, 15),
            status = unreconciled,
        )
        repository.add(transaction)
        assertEquals(transaction, repository.transactionById(transaction.id).first())
    }

    @Test
    fun `add inserts a transaction with a number`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        val transaction = Transaction(
            accountId = accountId,
            date = LocalDate(2024, 1, 15),
            number = "1001",
            status = unreconciled,
        )
        repository.add(transaction)
        assertEquals(transaction, repository.transactionById(transaction.id).first())
    }

    @Test
    fun `add inserts a transaction with a status`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        val transaction = Transaction(
            accountId = accountId,
            date = LocalDate(2024, 1, 15),
            status = reconciled,
        )
        repository.add(transaction)
        assertEquals(transaction, repository.transactionById(transaction.id).first())
    }

    @Test
    fun `add inserts multiple transactions`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        val transaction1 = Transaction(
            accountId = accountId,
            date = LocalDate(2024, 1, 15),
            memo = "First",
            status = unreconciled,
        )
        val transaction2 = Transaction(
            accountId = accountId,
            date = LocalDate(2024, 1, 16),
            memo = "Second",
            status = unreconciled,
        )
        repository.add(transaction1)
        repository.add(transaction2)
        assertEquals(transaction1, repository.transactionById(transaction1.id).first())
        assertEquals(transaction2, repository.transactionById(transaction2.id).first())
    }


    @Test
    fun `transactionById emits null when no transaction has the id`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        repository.add(Transaction(accountId = accountId, date = LocalDate(2024, 1, 15), status = unreconciled))
        assertNull(repository.transactionById(TransactionId()).first())
    }

    @Test
    fun `transactionById emits the transaction with the id`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val payee = Payee(name = "Grocery Store")
        SqlitePayeeRepository(database, dispatcher).add(payee)
        val repository = createRepository(database, dispatcher)
        val transaction = Transaction(
            accountId = accountId,
            payeeId = payee.id,
            date = LocalDate(2024, 1, 15),
            number = "1001",
            memo = "Groceries",
            status = cleared,
        )
        repository.add(transaction)
        repository.add(Transaction(accountId = accountId, date = LocalDate(2024, 1, 16), status = unreconciled))
        assertEquals(transaction, repository.transactionById(transaction.id).first())
    }

    @Test
    fun `transactionById re-emits when the transaction is updated and null when it's removed`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        val transaction = Transaction(accountId = accountId, date = LocalDate(2024, 1, 15), status = unreconciled)
        repository.add(transaction)
        val emissions = mutableListOf<Transaction?>()
        backgroundScope.launch(dispatcher) {
            repository.transactionById(transaction.id).toList(emissions)
        }
        val updated = transaction.copy(memo = "Updated", status = reconciled)
        repository.update(updated)
        repository.removeById(transaction.id)
        assertEquals(listOf(transaction, updated, null), emissions)
    }

    @Test
    fun `update modifies memo and number of an existing transaction`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        val original = Transaction(
            accountId = accountId,
            date = LocalDate(2024, 1, 15),
            memo = "Original",
            status = unreconciled,
        )
        repository.add(original)
        val updated = original.copy(memo = "Updated", number = "1002")
        repository.update(updated)
        assertEquals(updated, repository.transactionById(updated.id).first())
    }

    @Test
    fun `update modifies the date and status of an existing transaction`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        val original = Transaction(accountId = accountId, date = LocalDate(2024, 1, 15), status = unreconciled)
        repository.add(original)
        val updated = original.copy(date = LocalDate(2024, 2, 1), status = cleared)
        repository.update(updated)
        assertEquals(updated, repository.transactionById(updated.id).first())
    }

    @Test
    fun `update modifies the payee of an existing transaction`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val payee = Payee(name = "Grocery Store")
        SqlitePayeeRepository(database, dispatcher).add(payee)
        val repository = createRepository(database, dispatcher)
        val original = Transaction(accountId = accountId, date = LocalDate(2024, 1, 15), status = unreconciled)
        repository.add(original)
        val updated = original.copy(payeeId = payee.id)
        repository.update(updated)
        assertEquals(updated, repository.transactionById(updated.id).first())
    }

    @Test
    fun `update does not affect other transactions`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        val transaction1 = Transaction(
            accountId = accountId,
            date = LocalDate(2024, 1, 15),
            memo = "First",
            status = unreconciled,
        )
        val transaction2 = Transaction(
            accountId = accountId,
            date = LocalDate(2024, 1, 16),
            memo = "Second",
            status = unreconciled,
        )
        repository.add(transaction1)
        repository.add(transaction2)
        val updatedTransaction1 = transaction1.copy(memo = "First Updated")
        repository.update(updatedTransaction1)
        assertEquals(updatedTransaction1, repository.transactionById(transaction1.id).first())
        assertEquals(transaction2, repository.transactionById(transaction2.id).first())
    }

    @Test
    fun `update of unknown ID throws and leaves transactions unchanged`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        val original = Transaction(
            accountId = accountId,
            date = LocalDate(2024, 1, 15),
            memo = "Original",
            status = unreconciled,
        )
        repository.add(original)
        val updated = original.copy(id = TransactionId(), memo = "Updated", number = "1002")
        assertFailsWith<EntityNotFoundException> { repository.update(updated) }
        assertEquals(original, repository.transactionById(original.id).first())
    }

    @Test
    fun `removeById removes a transaction`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        val transaction = Transaction(accountId = accountId, date = LocalDate(2024, 1, 15), status = unreconciled)
        repository.add(transaction)
        repository.removeById(transaction.id)
        assertNull(repository.transactionById(transaction.id).first())
    }

    @Test
    fun `removeById only removes the specified transaction`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        val transaction1 = Transaction(accountId = accountId, date = LocalDate(2024, 1, 15), status = unreconciled)
        val transaction2 = Transaction(accountId = accountId, date = LocalDate(2024, 1, 16), status = unreconciled)
        repository.add(transaction1)
        repository.add(transaction2)
        repository.removeById(transaction2.id)
        assertEquals(transaction1, repository.transactionById(transaction1.id).first())
        assertNull(repository.transactionById(transaction2.id).first())
    }

    @Test
    fun `removeById of unknown ID leaves transactions unchanged`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        val transaction = Transaction(accountId = accountId, date = LocalDate(2024, 1, 15), status = unreconciled)
        repository.add(transaction)
        repository.removeById(TransactionId())
        assertEquals(transaction, repository.transactionById(transaction.id).first())
    }

    @Test
    fun `remove deletes a transaction by reference`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val database = createTestDatabase()
        val accountId = createAccount(database, dispatcher)
        val repository = createRepository(database, dispatcher)
        val transaction = Transaction(accountId = accountId, date = LocalDate(2024, 1, 15), status = unreconciled)
        repository.add(transaction)
        repository.remove(transaction)
        assertNull(repository.transactionById(transaction.id).first())
    }

    @Test
    fun `add records the created time from the clock`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val driver = createTestJdbcDriver()
        MoneyDatabase.Schema.create(driver)
        val database = createMoneyDatabase(driver)
        val accountId = createAccount(database, dispatcher)
        val clock = FixedClock(Instant.fromEpochMilliseconds(1_700_000_000_123))
        val repository = SqliteTransactionRepository(database, dispatcher, clock)
        val transaction = Transaction(accountId = accountId, date = LocalDate(2024, 1, 15), status = unreconciled)
        repository.add(transaction)
        assertEquals(1_700_000_000_123, driver.selectCreated(transaction.id))
    }

    @Test
    fun `update does not change the created time`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val driver = createTestJdbcDriver()
        MoneyDatabase.Schema.create(driver)
        val database = createMoneyDatabase(driver)
        val accountId = createAccount(database, dispatcher)
        val clock = FixedClock(Instant.fromEpochMilliseconds(1_700_000_000_123))
        val repository = SqliteTransactionRepository(database, dispatcher, clock)
        val transaction = Transaction(accountId = accountId, date = LocalDate(2024, 1, 15), status = unreconciled)
        repository.add(transaction)
        clock.now = Instant.fromEpochMilliseconds(1_800_000_000_000)
        repository.update(transaction.copy(memo = "Updated"))
        assertEquals(1_700_000_000_123, driver.selectCreated(transaction.id))
    }
}
