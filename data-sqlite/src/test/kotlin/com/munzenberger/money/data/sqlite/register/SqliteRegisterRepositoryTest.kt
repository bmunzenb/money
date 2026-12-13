package com.munzenberger.money.data.sqlite.register

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.account.AccountClass
import com.munzenberger.money.data.api.account.AccountClassConstant
import com.munzenberger.money.data.api.account.AccountClassId
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.account.AccountType
import com.munzenberger.money.data.api.account.AccountTypeConstant
import com.munzenberger.money.data.api.account.AccountTypeId
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.data.api.category.CategoryTypeId
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.register.CategoryRegisterEntry
import com.munzenberger.money.data.api.register.PayeeRegisterEntry
import com.munzenberger.money.data.api.register.AccountRegisterEntry
import com.munzenberger.money.data.api.register.RegisterTransactionEntry
import com.munzenberger.money.data.api.transaction.CategoryEntry
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransactionStatusId
import com.munzenberger.money.data.api.transaction.TransferEntry
import com.munzenberger.money.data.sqlite.MoneyDatabase
import com.munzenberger.money.data.sqlite.account.SqliteAccountRepository
import com.munzenberger.money.data.sqlite.category.SqliteCategoryRepository
import com.munzenberger.money.data.sqlite.createTestDatabase
import com.munzenberger.money.data.sqlite.payee.SqlitePayeeRepository
import com.munzenberger.money.data.sqlite.transaction.SqliteCategoryEntryRepository
import com.munzenberger.money.data.sqlite.transaction.SqliteTransactionRepository
import com.munzenberger.money.data.sqlite.transaction.SqliteTransferEntryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SqliteRegisterRepositoryTest {

    private val checking = AccountType(
        id = AccountTypeId(2),
        accountClass = AccountClass(id = AccountClassId(1), value = AccountClassConstant.Asset),
        value = AccountTypeConstant.Checking,
    )

    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)

    private val unreconciled = TransactionStatus(
        id = TransactionStatusId(1),
        value = TransactionStatusConstant.Unreconciled,
    )
    private val cleared = TransactionStatus(id = TransactionStatusId(2), value = TransactionStatusConstant.Cleared)
    private val reconciled = TransactionStatus(
        id = TransactionStatusId(3),
        value = TransactionStatusConstant.Reconciled,
    )

    /** Advances by one millisecond on every call, so transactions are created in the order they're added. */
    private class SteppingClock : Clock {
        private var millis = 1_700_000_000_000

        override fun now(): Instant = Instant.fromEpochMilliseconds(millis++)
    }

    /** Always returns the same instant, so every transaction is created in the same millisecond. */
    private object FixedClock : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(1_700_000_000_000)
    }

    private class Fixture(
        val database: MoneyDatabase,
        val dispatcher: CoroutineDispatcher,
        clock: Clock = SteppingClock(),
    ) {
        val accounts = SqliteAccountRepository(database, dispatcher)
        val payees = SqlitePayeeRepository(database, dispatcher)
        val categories = SqliteCategoryRepository(database, dispatcher)
        val transactions = SqliteTransactionRepository(database, dispatcher, clock)
        val categoryEntries = SqliteCategoryEntryRepository(database, dispatcher)
        val transferEntries = SqliteTransferEntryRepository(database, dispatcher)
        val repository = SqliteRegisterRepository(database, dispatcher)
    }

    private fun TestScope.createFixture(clock: Clock = SteppingClock()): Fixture =
        Fixture(createTestDatabase(), UnconfinedTestDispatcher(testScheduler), clock)

    private fun Fixture.createAccount(name: String = "Checking", initialBalance: Money = Money(0)): Account =
        Account(name = name, accountType = checking, initialBalance = initialBalance).also { accounts.add(it) }

    private fun Fixture.createCategory(name: String, parent: Category? = null): Category =
        Category(name = name, parentId = parent?.id, type = expense).also { categories.add(it) }

    private fun Fixture.createTransaction(
        account: Account,
        id: TransactionId = TransactionId(),
        date: LocalDate = LocalDate(2024, 1, 15),
        payee: Payee? = null,
        number: String? = null,
        memo: String? = null,
        status: TransactionStatus = unreconciled,
    ): Transaction =
        Transaction(
            id = id,
            accountId = account.id,
            payeeId = payee?.id,
            date = date,
            number = number,
            memo = memo,
            status = status,
        ).also { transactions.add(it) }

    private fun Fixture.addCategoryEntry(
        transaction: Transaction,
        category: Category,
        amount: Long,
        orderInTransaction: Int = 0,
    ): CategoryEntry =
        CategoryEntry(
            transactionId = transaction.id,
            categoryId = category.id,
            amount = Money(amount),
            orderInTransaction = orderInTransaction,
        ).also { categoryEntries.add(it) }

    private fun Fixture.addTransferEntry(
        transaction: Transaction,
        account: Account,
        amount: Long,
        orderInTransaction: Int = 0,
        number: String? = null,
        memo: String? = null,
        status: TransactionStatus = unreconciled,
    ): TransferEntry =
        TransferEntry(
            transactionId = transaction.id,
            accountId = account.id,
            amount = Money(amount),
            number = number,
            memo = memo,
            status = status,
            orderInTransaction = orderInTransaction,
        ).also { transferEntries.add(it) }

    private suspend fun Fixture.register(account: Account): List<AccountRegisterEntry> =
        repository.registerEntriesForAccount(account.id).first()

    private suspend fun Fixture.register(category: Category): List<CategoryRegisterEntry> =
        repository.registerEntriesForCategory(category.id).first()

    private suspend fun Fixture.register(payee: Payee): List<PayeeRegisterEntry> =
        repository.registerEntriesForPayee(payee.id).first()

    private fun Fixture.createPayee(name: String): Payee = Payee(name = name).also { payees.add(it) }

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

    @Test
    fun `payee register collector settles on later entries and renamed accounts and categories`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(name = "Checking")
        val savings = fixture.createAccount(name = "Savings")
        val payee = fixture.createPayee("Grocer")
        val food = fixture.createCategory("Food")
        val groceries = fixture.createCategory("Groceries", parent = food)
        val transaction = fixture.createTransaction(account, payee = payee)
        val emissions = mutableListOf<List<PayeeRegisterEntry>>()
        backgroundScope.launch(fixture.dispatcher) {
            fixture.repository.registerEntriesForPayee(payee.id).toList(emissions)
        }
        advanceUntilIdle()

        fixture.addCategoryEntry(transaction, groceries, amount = -100, orderInTransaction = 0)
        fixture.addTransferEntry(transaction, savings, amount = -50, orderInTransaction = 1)
        fixture.accounts.update(savings.copy(name = "Reserve"))
        fixture.categories.update(food.copy(name = "Household"))
        fixture.categories.update(groceries.copy(name = "Supplies"))
        advanceUntilIdle()

        val entry = emissions.last().single()
        assertEquals(Money(-150), entry.amount)
        val (categoryEntry, transferEntry) = entry.entries
        assertEquals("Supplies", (categoryEntry as RegisterTransactionEntry.Category).categoryName)
        assertEquals(listOf("Household"), categoryEntry.ancestorCategoryNames)
        assertEquals("Reserve", (transferEntry as RegisterTransactionEntry.Transfer).accountName)
    }

    @Test
    fun `registerEntriesForCategory emits empty list for an unknown category`() = runTest {
        val fixture = createFixture()
        assertTrue(fixture.repository.registerEntriesForCategory(CategoryId()).first().isEmpty())
    }

    @Test
    fun `category register entry is mapped with its transaction's account, date and payee`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(name = "Checking")
        val payee = Payee(name = "Grocer").also { fixture.payees.add(it) }
        val groceries = fixture.createCategory("Groceries")
        val transaction = fixture.createTransaction(account, date = LocalDate(2024, 2, 3), payee = payee)
        val entry = fixture.addCategoryEntry(transaction, groceries, amount = -2500)

        val expected = CategoryRegisterEntry(
            transactionId = transaction.id,
            accountId = account.id,
            accountName = "Checking",
            date = LocalDate(2024, 2, 3),
            payeeId = payee.id,
            payeeName = "Grocer",
            categoryEntryId = entry.id,
            categoryId = groceries.id,
            categoryName = "Groceries",
            ancestorCategoryNames = emptyList(),
            amount = Money(-2500),
        )
        assertEquals(listOf(expected), fixture.register(groceries))
    }

    @Test
    fun `category register includes entries in descendant categories but not in ancestors or siblings`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val auto = fixture.createCategory("Auto")
        val fuel = fixture.createCategory("Fuel", parent = auto)
        val premium = fixture.createCategory("Premium", parent = fuel)
        val repairs = fixture.createCategory("Repairs", parent = auto)
        val transaction = fixture.createTransaction(account)
        fixture.addCategoryEntry(transaction, auto, amount = -100, orderInTransaction = 0)
        fixture.addCategoryEntry(transaction, fuel, amount = -200, orderInTransaction = 1)
        fixture.addCategoryEntry(transaction, premium, amount = -300, orderInTransaction = 2)
        fixture.addCategoryEntry(transaction, repairs, amount = -400, orderInTransaction = 3)

        assertEquals(
            listOf(
                "Fuel" to listOf("Auto"),
                "Premium" to listOf("Auto", "Fuel"),
            ),
            fixture.register(fuel).map { it.categoryName to it.ancestorCategoryNames },
        )
    }

    @Test
    fun `category register entries from every account are ordered by date, creation, then order in transaction`() =
        runTest {
            val fixture = createFixture()
            val checkingAccount = fixture.createAccount(name = "Checking")
            val savings = fixture.createAccount(name = "Savings")
            val category = fixture.createCategory("Misc")

            val march = fixture.createTransaction(checkingAccount, date = LocalDate(2024, 3, 1))
            val marchEntry = fixture.addCategoryEntry(march, category, amount = -400)
            val jan1 = fixture.createTransaction(savings, date = LocalDate(2024, 1, 1))
            val jan1Second = fixture.addCategoryEntry(jan1, category, amount = -20, orderInTransaction = 1)
            val jan1First = fixture.addCategoryEntry(jan1, category, amount = -10, orderInTransaction = 0)
            val jan1Later = fixture.createTransaction(checkingAccount, date = LocalDate(2024, 1, 1))
            val jan1LaterEntry = fixture.addCategoryEntry(jan1Later, category, amount = -50)

            assertEquals(
                listOf(jan1First.id, jan1Second.id, jan1LaterEntry.id, marchEntry.id),
                fixture.register(category).map { it.categoryEntryId },
            )
        }

    @Test
    fun `category register ends a parent cycle instead of repeating it`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val a = fixture.createCategory("A")
        val b = fixture.createCategory("B", parent = a)
        val c = fixture.createCategory("C", parent = b)
        fixture.categories.update(a.copy(parentId = c.id))
        val transaction = fixture.createTransaction(account)
        val aEntry = fixture.addCategoryEntry(transaction, a, amount = -100, orderInTransaction = 0)
        val bEntry = fixture.addCategoryEntry(transaction, b, amount = -200, orderInTransaction = 1)
        val cEntry = fixture.addCategoryEntry(transaction, c, amount = -300, orderInTransaction = 2)

        assertEquals(listOf(aEntry.id, bEntry.id, cEntry.id), fixture.register(a).map { it.categoryEntryId })
    }

    @Test
    fun `category register reflects later entries and renamed accounts, payees and ancestor categories`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(name = "Checking")
        val payee = Payee(name = "Grocer").also { fixture.payees.add(it) }
        val food = fixture.createCategory("Food")
        val groceries = fixture.createCategory("Groceries", parent = food)
        val transaction = fixture.createTransaction(account, payee = payee)
        val flow = fixture.repository.registerEntriesForCategory(groceries.id)
        assertTrue(flow.first().isEmpty())

        fixture.addCategoryEntry(transaction, groceries, amount = -100)
        assertEquals(Money(-100), flow.first().single().amount)

        fixture.accounts.update(account.copy(name = "Main"))
        fixture.payees.update(payee.copy(name = "Market"))
        fixture.categories.update(food.copy(name = "Household"))
        val entry = flow.first().single()
        assertEquals("Main", entry.accountName)
        assertEquals("Market", entry.payeeName)
        assertEquals(listOf("Household"), entry.ancestorCategoryNames)
    }

    @Test
    fun `registerEntriesForPayee emits empty list for an unknown payee`() = runTest {
        val fixture = createFixture()
        assertTrue(fixture.repository.registerEntriesForPayee(PayeeId()).first().isEmpty())
    }

    @Test
    fun `payee register entry is mapped with its transaction's account, date and entries, and their sum`() =
        runTest {
            val fixture = createFixture()
            val account = fixture.createAccount(name = "Checking")
            val savings = fixture.createAccount(name = "Savings")
            val payee = fixture.createPayee("Grocer")
            val food = fixture.createCategory("Food")
            val groceries = fixture.createCategory("Groceries", parent = food)
            val household = fixture.createCategory("Household")
            val transaction = fixture.createTransaction(account, date = LocalDate(2024, 2, 3), payee = payee)
            // Added out of order, so the entries are ordered by their order in the transaction.
            val transfer = fixture.addTransferEntry(transaction, savings, amount = 1000, orderInTransaction = 2)
            val householdEntry = fixture.addCategoryEntry(transaction, household, amount = -700, orderInTransaction = 1)
            val groceriesEntry =
                fixture.addCategoryEntry(transaction, groceries, amount = -2500, orderInTransaction = 0)

            val expected = PayeeRegisterEntry(
                transactionId = transaction.id,
                accountId = account.id,
                accountName = "Checking",
                date = LocalDate(2024, 2, 3),
                payeeId = payee.id,
                payeeName = "Grocer",
                amount = Money(-2200),
                entries = listOf(
                    RegisterTransactionEntry.Category(
                        categoryEntryId = groceriesEntry.id,
                        categoryId = groceries.id,
                        categoryName = "Groceries",
                        ancestorCategoryNames = listOf("Food"),
                        amount = Money(-2500),
                    ),
                    RegisterTransactionEntry.Category(
                        categoryEntryId = householdEntry.id,
                        categoryId = household.id,
                        categoryName = "Household",
                        ancestorCategoryNames = emptyList(),
                        amount = Money(-700),
                    ),
                    RegisterTransactionEntry.Transfer(
                        transferEntryId = transfer.id,
                        accountId = savings.id,
                        accountName = "Savings",
                        amount = Money(1000),
                    ),
                ),
            )
            assertEquals(listOf(expected), fixture.register(payee))
        }

    @Test
    fun `payee register entries have only their own transaction's entries`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val payee = fixture.createPayee("Grocer")
        val groceries = fixture.createCategory("Groceries")
        val dining = fixture.createCategory("Dining")
        val first = fixture.createTransaction(account, date = LocalDate(2024, 1, 1), payee = payee)
        val second = fixture.createTransaction(account, date = LocalDate(2024, 1, 2), payee = payee)
        val other = fixture.createTransaction(account, date = LocalDate(2024, 1, 3))
        fixture.addCategoryEntry(first, groceries, amount = -100)
        fixture.addCategoryEntry(second, dining, amount = -200)
        fixture.addCategoryEntry(other, groceries, amount = -300)

        assertEquals(
            listOf(listOf("Groceries"), listOf("Dining")),
            fixture.register(payee).map { entry ->
                entry.entries.map { (it as RegisterTransactionEntry.Category).categoryName }
            },
        )
    }

    @Test
    fun `payee register entry for a transaction without entries has zero amount`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val payee = fixture.createPayee("Grocer")
        fixture.createTransaction(account, payee = payee)

        assertEquals(listOf(Money(0)), fixture.register(payee).map { it.amount })
    }

    @Test
    fun `payee register includes only the payee's transactions, from every account, ordered by date then creation`() =
        runTest {
            val fixture = createFixture()
            val checkingAccount = fixture.createAccount(name = "Checking")
            val savings = fixture.createAccount(name = "Savings")
            val payee = fixture.createPayee("Grocer")
            val other = fixture.createPayee("Utility")

            val march = fixture.createTransaction(checkingAccount, date = LocalDate(2024, 3, 1), payee = payee)
            val jan1 = fixture.createTransaction(savings, date = LocalDate(2024, 1, 1), payee = payee)
            fixture.createTransaction(checkingAccount, date = LocalDate(2024, 1, 1), payee = other)
            fixture.createTransaction(checkingAccount, date = LocalDate(2024, 1, 1))
            val jan1Later = fixture.createTransaction(checkingAccount, date = LocalDate(2024, 1, 1), payee = payee)

            assertEquals(
                listOf(jan1.id, jan1Later.id, march.id),
                fixture.register(payee).map { it.transactionId },
            )
        }

    @Test
    fun `payee register reflects later entries and renamed accounts, payees and categories`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(name = "Checking")
        val savings = fixture.createAccount(name = "Savings")
        val payee = fixture.createPayee("Grocer")
        val food = fixture.createCategory("Food")
        val groceries = fixture.createCategory("Groceries", parent = food)
        val transaction = fixture.createTransaction(account, payee = payee)
        val flow = fixture.repository.registerEntriesForPayee(payee.id)
        assertEquals(Money(0), flow.first().single().amount)

        fixture.addCategoryEntry(transaction, groceries, amount = -100, orderInTransaction = 0)
        assertEquals(Money(-100), flow.first().single().amount)

        fixture.addTransferEntry(transaction, savings, amount = -50, orderInTransaction = 1)
        assertEquals(Money(-150), flow.first().single().amount)

        fixture.accounts.update(account.copy(name = "Main"))
        fixture.accounts.update(savings.copy(name = "Reserve"))
        fixture.payees.update(payee.copy(name = "Market"))
        fixture.categories.update(food.copy(name = "Household"))
        fixture.categories.update(groceries.copy(name = "Supplies"))
        val entry = flow.first().single()
        assertEquals("Main", entry.accountName)
        assertEquals("Market", entry.payeeName)
        val (categoryEntry, transferEntry) = entry.entries
        assertEquals("Supplies", (categoryEntry as RegisterTransactionEntry.Category).categoryName)
        assertEquals(listOf("Household"), categoryEntry.ancestorCategoryNames)
        assertEquals("Reserve", (transferEntry as RegisterTransactionEntry.Transfer).accountName)

        fixture.transactions.update(transaction.copy(payeeId = null))
        assertTrue(flow.first().isEmpty())
    }
}
