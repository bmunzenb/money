package com.munzenberger.money.data.sqlite.payee

import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.account.AccountClass
import com.munzenberger.money.data.api.account.AccountClassConstant
import com.munzenberger.money.data.api.account.AccountClassId
import com.munzenberger.money.data.api.account.AccountType
import com.munzenberger.money.data.api.account.AccountTypeConstant
import com.munzenberger.money.data.api.account.AccountTypeId
import com.munzenberger.money.data.api.payee.PayeeWithLastTransactionDate
import com.munzenberger.money.data.api.payee.remove
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransactionStatusId
import com.munzenberger.money.data.sqlite.account.SqliteAccountRepository
import com.munzenberger.money.data.sqlite.createTestDatabase
import com.munzenberger.money.data.sqlite.transaction.SqliteTransactionRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
class SqlitePayeeRepositoryTest {

    private fun createRepository(context: CoroutineDispatcher): SqlitePayeeRepository {
        return SqlitePayeeRepository(createTestDatabase(), context)
    }

    @Test
    fun `payees emits empty list when no payees exist`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        assertTrue(repository.payees.first().isEmpty())
    }

    @Test
    fun `add inserts a payee`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val payee = Payee(name = "Grocery Store", memo = null)
        repository.add(payee)
        assertEquals(listOf(payee), repository.payees.first())
    }

    @Test
    fun `add inserts a payee with a memo`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val payee = Payee(name = "Grocery Store", memo = "A memo")
        repository.add(payee)
        assertEquals(listOf(payee), repository.payees.first())
    }

    @Test
    fun `add inserts multiple payees`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val payee1 = Payee(name = "First Payee", memo = null)
        val payee2 = Payee(name = "Second Payee", memo = "memo")
        repository.add(payee1)
        repository.add(payee2)
        val payees = repository.payees.first()
        assertEquals(2, payees.size)
        assertContains(payees, payee1)
        assertContains(payees, payee2)
    }

    @Test
    fun `update modifies name and memo of an existing payee`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val original = Payee(name = "Original Name", memo = null)
        repository.add(original)
        val updated = original.copy(name = "Updated Name", memo = "new memo")
        repository.update(updated)
        assertEquals(listOf(updated), repository.payees.first())
    }

    @Test
    fun `update does not affect other payees`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val payee1 = Payee(name = "Payee One", memo = null)
        val payee2 = Payee(name = "Payee Two", memo = null)
        repository.add(payee1)
        repository.add(payee2)
        val updatedPayee1 = payee1.copy(name = "Payee One Updated")
        repository.update(updatedPayee1)
        val payees = repository.payees.first()
        assertContains(payees, updatedPayee1)
        assertContains(payees, payee2)
    }

    @Test
    fun `update of unknown ID throws and leaves payees unchanged`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val original = Payee(name = "Original Name", memo = null)
        repository.add(original)
        val updated = original.copy(id = PayeeId(), name = "Updated Name", memo = "new memo")
        assertFailsWith<EntityNotFoundException> { repository.update(updated) }
        assertEquals(listOf(original), repository.payees.first())
    }

    @Test
    fun `removeById removes a payee`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val payee = Payee(name = "To Delete", memo = null)
        repository.add(payee)
        repository.removeById(payee.id)
        assertTrue(repository.payees.first().isEmpty())
    }

    @Test
    fun `removeById only removes the specified payee`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val payee1 = Payee(name = "Keep", memo = null)
        val payee2 = Payee(name = "Delete", memo = null)
        repository.add(payee1)
        repository.add(payee2)
        repository.removeById(payee2.id)
        assertEquals(listOf(payee1), repository.payees.first())
    }

    @Test
    fun `removeById of unknown ID leaves payees unchanged`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val payee = Payee(name = "Existing", memo = null)
        repository.add(payee)
        repository.removeById(PayeeId())
        assertEquals(listOf(payee), repository.payees.first())
    }

    @Test
    fun `remove deletes a payee by reference`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val payee = Payee(name = "To Delete", memo = null)
        repository.add(payee)
        repository.remove(payee)
        assertTrue(repository.payees.first().isEmpty())
    }

    @Test
    fun `payeeById emits null when no payee has the id`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        repository.add(Payee(name = "Other"))
        assertNull(repository.payeeById(PayeeId()).first())
    }

    @Test
    fun `payeeById emits the payee with the id`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val payee = Payee(name = "Grocery Store", memo = "Weekly")
        repository.add(Payee(name = "Utility"))
        repository.add(payee)
        assertEquals(payee, repository.payeeById(payee.id).first())
    }

    @Test
    fun `payeeById re-emits when the payee is updated and null when it's removed`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val payee = Payee(name = "Grocery Store")
        repository.add(payee)
        val emissions = mutableListOf<Payee?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.payeeById(payee.id).toList(emissions)
        }
        val updated = payee.copy(name = "Renamed", memo = "A memo")
        repository.update(updated)
        repository.removeById(payee.id)
        assertEquals(listOf(payee, updated, null), emissions)
    }

    private class LastTransactionFixture(dispatcher: CoroutineDispatcher) {
        private val database = createTestDatabase()
        val repository = SqlitePayeeRepository(database, dispatcher)
        val transactions = SqliteTransactionRepository(database, dispatcher)
        val account = Account(
            name = "Checking",
            accountType = AccountType(
                id = AccountTypeId(2),
                accountClass = AccountClass(id = AccountClassId(1), value = AccountClassConstant.Asset),
                value = AccountTypeConstant.Checking,
            ),
        ).also { SqliteAccountRepository(database, dispatcher).add(it) }

        fun addPayee(name: String): Payee = Payee(name = name).also { repository.add(it) }

        fun addTransaction(payee: Payee?, date: LocalDate): Transaction =
            Transaction(
                accountId = account.id,
                payeeId = payee?.id,
                date = date,
                status = TransactionStatus(
                    id = TransactionStatusId(1),
                    value = TransactionStatusConstant.Unreconciled,
                ),
            ).also { transactions.add(it) }
    }

    private fun TestScope.createLastTransactionFixture() =
        LastTransactionFixture(UnconfinedTestDispatcher(testScheduler))

    @Test
    fun `payeesWithLastTransactionDate emits empty list when no payees exist`() = runTest {
        val fixture = createLastTransactionFixture()
        assertTrue(fixture.repository.payeesWithLastTransactionDate.first().isEmpty())
    }

    @Test
    fun `payeesWithLastTransactionDate has a null date for a payee without transactions`() = runTest {
        val fixture = createLastTransactionFixture()
        val payee = fixture.addPayee("Unused")
        fixture.addTransaction(null, LocalDate(2024, 1, 15))
        assertEquals(
            listOf(PayeeWithLastTransactionDate(payee, null)),
            fixture.repository.payeesWithLastTransactionDate.first(),
        )
    }

    @Test
    fun `payeesWithLastTransactionDate has each payee's most recent transaction date`() = runTest {
        val fixture = createLastTransactionFixture()
        val grocer = fixture.addPayee("Grocer")
        val utility = fixture.addPayee("Utility")
        fixture.addTransaction(grocer, LocalDate(2024, 3, 1))
        fixture.addTransaction(grocer, LocalDate(2024, 5, 20))
        fixture.addTransaction(grocer, LocalDate(2024, 4, 10))
        fixture.addTransaction(utility, LocalDate(2023, 12, 31))

        val payees = fixture.repository.payeesWithLastTransactionDate.first()

        assertEquals(2, payees.size)
        assertContains(payees, PayeeWithLastTransactionDate(grocer, LocalDate(2024, 5, 20)))
        assertContains(payees, PayeeWithLastTransactionDate(utility, LocalDate(2023, 12, 31)))
    }

    @Test
    fun `payeesWithLastTransactionDate emits again when a transaction changes`() = runTest {
        val fixture = createLastTransactionFixture()
        val payee = fixture.addPayee("Grocer")
        val emissions = mutableListOf<List<PayeeWithLastTransactionDate>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            fixture.repository.payeesWithLastTransactionDate.toList(emissions)
        }

        val transaction = fixture.addTransaction(payee, LocalDate(2024, 3, 1))
        fixture.transactions.update(transaction.copy(date = LocalDate(2024, 6, 1)))
        fixture.transactions.removeById(transaction.id)

        assertEquals(
            listOf(null, LocalDate(2024, 3, 1), LocalDate(2024, 6, 1), null),
            emissions.map { it.single().lastTransactionDate },
        )
    }
}
