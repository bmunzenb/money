package com.munzenberger.money.data.sqlite.register

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.register.AccountRegisterEntry
import com.munzenberger.money.data.api.register.RegisterTransactionEntry
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionId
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

/** Tests [SqliteRegisterRepository.registerEntriesForAccount]. */
@OptIn(ExperimentalCoroutinesApi::class)
class SqliteRegisterRepositoryTest {

    @Test
    fun `registerEntriesForAccount emits empty list when the account has no entries`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(initialBalance = Money(1000))
        assertTrue(fixture.register(account).isEmpty())
    }

    @Test
    fun `registerEntriesForAccount emits empty list for an unknown account`() = runTest {
        val fixture = createFixture()
        assertTrue(fixture.repository.registerEntriesForAccount(AccountId()).first().isEmpty())
    }

    @Test
    fun `transaction is mapped with its payee, number, memo and status`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(initialBalance = Money(10_000))
        val payee = Payee(name = "Grocer").also { fixture.payees.add(it) }
        val groceries = fixture.createCategory("Groceries")
        val transaction = fixture.createTransaction(
            account = account,
            payee = payee,
            number = "1001",
            memo = "Weekly shop",
            status = cleared,
        )
        val entry = fixture.addCategoryEntry(transaction, groceries, amount = -2500)

        val expected = AccountRegisterEntry.Transaction(
            transactionId = transaction.id,
            payeeId = payee.id,
            payeeName = "Grocer",
            date = transaction.date,
            amount = Money(-2500),
            balance = Money(7500),
            number = "1001",
            memo = "Weekly shop",
            status = cleared,
            entries = listOf(
                RegisterTransactionEntry.Category(
                    categoryEntryId = entry.id,
                    categoryId = groceries.id,
                    categoryName = "Groceries",
                    ancestorCategoryNames = emptyList(),
                    amount = Money(-2500),
                ),
            ),
        )
        assertEquals(listOf<AccountRegisterEntry>(expected), fixture.register(account))
    }

    @Test
    fun `transaction without entries has zero amount and leaves the balance unchanged`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(initialBalance = Money(1000))
        val transaction = fixture.createTransaction(account)

        val entry = fixture.register(account).single() as AccountRegisterEntry.Transaction
        assertEquals(transaction.id, entry.transactionId)
        assertTrue(entry.entries.isEmpty())
        assertEquals(Money(0), entry.amount)
        assertEquals(Money(1000), entry.balance)
    }

    @Test
    fun `category entry includes the names of its category's ancestors, from the top level down`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val auto = fixture.createCategory("Auto")
        val fuel = fixture.createCategory("Fuel", parent = auto)
        val premium = fixture.createCategory("Premium", parent = fuel)
        val transaction = fixture.createTransaction(account)
        fixture.addCategoryEntry(transaction, auto, amount = -100, orderInTransaction = 0)
        fixture.addCategoryEntry(transaction, fuel, amount = -200, orderInTransaction = 1)
        fixture.addCategoryEntry(transaction, premium, amount = -300, orderInTransaction = 2)

        val entries = (fixture.register(account).single() as AccountRegisterEntry.Transaction).entries
            .map { it as RegisterTransactionEntry.Category }
        assertEquals(
            listOf(
                "Auto" to emptyList(),
                "Fuel" to listOf("Auto"),
                "Premium" to listOf("Auto", "Fuel"),
            ),
            entries.map { it.categoryName to it.ancestorCategoryNames },
        )
    }

    @Test
    fun `category entry's ancestors stop before repeating a parent cycle`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val a = fixture.createCategory("A")
        val b = fixture.createCategory("B", parent = a)
        val c = fixture.createCategory("C", parent = b)
        fixture.categories.update(a.copy(parentId = c.id))
        val transaction = fixture.createTransaction(account)
        fixture.addCategoryEntry(transaction, c, amount = -100)

        val entry = (fixture.register(account).single() as AccountRegisterEntry.Transaction).entries.single()
        assertEquals(listOf("A", "B"), (entry as RegisterTransactionEntry.Category).ancestorCategoryNames)
    }

    @Test
    fun `register reflects a renamed ancestor category`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val home = fixture.createCategory("Home")
        val utilities = fixture.createCategory("Utilities", parent = home)
        val electric = fixture.createCategory("Electric", parent = utilities)
        val transaction = fixture.createTransaction(account)
        fixture.addCategoryEntry(transaction, electric, amount = -100)
        val flow = fixture.repository.registerEntriesForAccount(account.id)
        flow.first()

        fixture.categories.update(home.copy(name = "House"))

        val entry = (flow.first().single() as AccountRegisterEntry.Transaction).entries.single()
        assertEquals(
            listOf("House", "Utilities"),
            (entry as RegisterTransactionEntry.Category).ancestorCategoryNames,
        )
    }

    @Test
    fun `transaction entries are interleaved by order in transaction`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(initialBalance = Money(10_000))
        val savings = fixture.createAccount(name = "Savings")
        val groceries = fixture.createCategory("Groceries")
        val dining = fixture.createCategory("Dining")
        val transaction = fixture.createTransaction(account)
        val second = fixture.addCategoryEntry(transaction, dining, amount = -300, orderInTransaction = 2)
        val transfer = fixture.addTransferEntry(transaction, savings, amount = -1000, orderInTransaction = 1)
        val first = fixture.addCategoryEntry(transaction, groceries, amount = -200, orderInTransaction = 0)

        val entry = fixture.register(account).single() as AccountRegisterEntry.Transaction
        assertEquals(
            listOf(
                RegisterTransactionEntry.Category(
                    categoryEntryId = first.id,
                    categoryId = groceries.id,
                    categoryName = "Groceries",
                    ancestorCategoryNames = emptyList(),
                    amount = Money(-200),
                ),
                RegisterTransactionEntry.Transfer(
                    transferEntryId = transfer.id,
                    accountId = savings.id,
                    accountName = "Savings",
                    amount = Money(-1000),
                ),
                RegisterTransactionEntry.Category(
                    categoryEntryId = second.id,
                    categoryId = dining.id,
                    categoryName = "Dining",
                    ancestorCategoryNames = emptyList(),
                    amount = Money(-300),
                ),
            ),
            entry.entries,
        )
        assertEquals(Money(-1500), entry.amount)
        assertEquals(Money(8500), entry.balance)
    }

    @Test
    fun `transfer into the account is negated and takes its number, memo and status from the transfer entry`() =
        runTest {
            val fixture = createFixture()
            val checkingAccount = fixture.createAccount(name = "Checking")
            val savings = fixture.createAccount(name = "Savings", initialBalance = Money(5000))
            val payee = Payee(name = "Bank").also { fixture.payees.add(it) }
            val transaction = fixture.createTransaction(
                account = checkingAccount,
                date = LocalDate(2024, 2, 1),
                payee = payee,
                number = "TXN",
                memo = "Transaction memo",
                status = reconciled,
            )
            val transfer = fixture.addTransferEntry(
                transaction = transaction,
                account = savings,
                amount = -1000,
                number = "XFER",
                memo = "Transfer memo",
                status = cleared,
            )

            val expected = AccountRegisterEntry.Transfer(
                transferEntryId = transfer.id,
                transactionId = transaction.id,
                payeeId = payee.id,
                payeeName = "Bank",
                date = LocalDate(2024, 2, 1),
                amount = Money(1000),
                balance = Money(6000),
                number = "XFER",
                memo = "Transfer memo",
                status = cleared,
                accountId = checkingAccount.id,
                accountName = "Checking",
            )
            assertEquals(listOf<AccountRegisterEntry>(expected), fixture.register(savings))
        }

    @Test
    fun `entries are ordered by date then by creation and accumulate a running balance`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(initialBalance = Money(1000))
        val savings = fixture.createAccount(name = "Savings")
        val category = fixture.createCategory("Misc")

        val march = fixture.createTransaction(account, date = LocalDate(2024, 3, 1))
        fixture.addCategoryEntry(march, category, amount = -400)
        val januarySecond = fixture.createTransaction(account, date = LocalDate(2024, 1, 1))
        fixture.addCategoryEntry(januarySecond, category, amount = 200)
        // Created after januarySecond, on a later date than it, but registered in savings.
        val februaryTransfer = fixture.createTransaction(savings, date = LocalDate(2024, 2, 1))
        val transfer = fixture.addTransferEntry(februaryTransfer, account, amount = -300)
        val januaryThird = fixture.createTransaction(account, date = LocalDate(2024, 1, 1))
        fixture.addCategoryEntry(januaryThird, category, amount = -50)

        val register = fixture.register(account)
        assertEquals(
            listOf<Any>(januarySecond.id, januaryThird.id, transfer.id, march.id),
            register.map {
                when (it) {
                    is AccountRegisterEntry.Transaction -> it.transactionId
                    is AccountRegisterEntry.Transfer -> it.transferEntryId
                }
            },
        )
        assertEquals(
            listOf(Money(1200), Money(1150), Money(1450), Money(1050)),
            register.map { it.balance },
        )
    }

    @Test
    fun `entries created in the same millisecond on the same date are ordered by id`() = runTest {
        val fixture = createFixture(clock = FixedClock)
        val account = fixture.createAccount()
        val category = fixture.createCategory("Misc")
        val (lowerId, higherId) = List(2) { TransactionId() }.sortedBy { it.value }

        // Added in the reverse of id order, so the order they're read back in doesn't decide it.
        val higher = fixture.createTransaction(account, id = higherId)
        fixture.addCategoryEntry(higher, category, amount = -50)
        val lower = fixture.createTransaction(account, id = lowerId)
        fixture.addCategoryEntry(lower, category, amount = 200)

        val register = fixture.register(account)
        assertEquals(
            listOf(lowerId, higherId),
            register.map { (it as AccountRegisterEntry.Transaction).transactionId },
        )
        assertEquals(listOf(Money(200), Money(150)), register.map { it.balance })
    }

    @Test
    fun `register only includes entries for the given account`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val other = fixture.createAccount(name = "Other")
        val category = fixture.createCategory("Misc")
        val transaction = fixture.createTransaction(account)
        fixture.addCategoryEntry(transaction, category, amount = -100)
        val otherTransaction = fixture.createTransaction(other)
        fixture.addCategoryEntry(otherTransaction, category, amount = -200)

        val register = fixture.register(account)
        assertEquals(listOf(transaction.id), register.map { (it as AccountRegisterEntry.Transaction).transactionId })
        assertEquals(Money(-100), register.single().amount)
    }

    @Test
    fun `register reflects later changes to entries and denormalized names`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val payee = Payee(name = "Grocer").also { fixture.payees.add(it) }
        val category = fixture.createCategory("Groceries")
        val transaction = fixture.createTransaction(account, payee = payee)
        val flow = fixture.repository.registerEntriesForAccount(account.id)

        fixture.addCategoryEntry(transaction, category, amount = -100)
        assertEquals(Money(-100), flow.first().single().balance)

        fixture.payees.update(payee.copy(name = "Market"))
        fixture.categories.update(category.copy(name = "Food"))
        val entry = flow.first().single() as AccountRegisterEntry.Transaction
        assertEquals("Market", entry.payeeName)
        assertEquals("Food", (entry.entries.single() as RegisterTransactionEntry.Category).categoryName)
    }

    @Test
    fun `register settles on a transaction with the entries written with it`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(initialBalance = Money(1000))
        val category = fixture.createCategory("Groceries")
        val emissions = mutableListOf<List<AccountRegisterEntry>>()
        backgroundScope.launch(fixture.dispatcher) {
            fixture.repository.registerEntriesForAccount(account.id).toList(emissions)
        }

        fixture.database.transaction {
            val transaction = fixture.createTransaction(account)
            fixture.addCategoryEntry(transaction, category, amount = -100)
        }
        advanceUntilIdle()

        // In-between registers may be emitted as each query rereads, but the first is the empty register and
        // the last has the transaction with its entries.
        assertEquals(emptyList(), emissions.first())
        assertEquals(listOf(Money(900)), emissions.last().map(AccountRegisterEntry::balance))
    }
}
