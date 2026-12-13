package com.munzenberger.money.data.sqlite.register

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.account.AccountClass
import com.munzenberger.money.data.api.account.AccountClassConstant
import com.munzenberger.money.data.api.account.AccountClassId
import com.munzenberger.money.data.api.account.AccountType
import com.munzenberger.money.data.api.account.AccountTypeConstant
import com.munzenberger.money.data.api.account.AccountTypeId
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.data.api.category.CategoryTypeId
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.register.CategoryRegisterEntry
import com.munzenberger.money.data.api.register.PayeeRegisterEntry
import com.munzenberger.money.data.api.register.AccountRegisterEntry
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Instant

internal val checking = AccountType(
    id = AccountTypeId(2),
    accountClass = AccountClass(id = AccountClassId(1), value = AccountClassConstant.Asset),
    value = AccountTypeConstant.Checking,
)

internal val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)

internal val unreconciled = TransactionStatus(
    id = TransactionStatusId(1),
    value = TransactionStatusConstant.Unreconciled,
)
internal val cleared = TransactionStatus(id = TransactionStatusId(2), value = TransactionStatusConstant.Cleared)
internal val reconciled = TransactionStatus(
    id = TransactionStatusId(3),
    value = TransactionStatusConstant.Reconciled,
)

/** Advances by one millisecond on every call, so transactions are created in the order they're added. */
internal class SteppingClock : Clock {
    private var millis = 1_700_000_000_000

    override fun now(): Instant = Instant.fromEpochMilliseconds(millis++)
}

/** Always returns the same instant, so every transaction is created in the same millisecond. */
internal object FixedClock : Clock {
    override fun now(): Instant = Instant.fromEpochMilliseconds(1_700_000_000_000)
}

/** The repositories a register test writes through, and the [SqliteRegisterRepository] it reads, on one database. */
internal class RegisterFixture(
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

internal fun TestScope.createFixture(clock: Clock = SteppingClock()): RegisterFixture =
    RegisterFixture(createTestDatabase(), UnconfinedTestDispatcher(testScheduler), clock)

internal fun RegisterFixture.createAccount(name: String = "Checking", initialBalance: Money = Money(0)): Account =
    Account(name = name, accountType = checking, initialBalance = initialBalance).also { accounts.add(it) }

internal fun RegisterFixture.createCategory(name: String, parent: Category? = null): Category =
    Category(name = name, parentId = parent?.id, type = expense).also { categories.add(it) }

internal fun RegisterFixture.createTransaction(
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

internal fun RegisterFixture.addCategoryEntry(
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

internal fun RegisterFixture.addTransferEntry(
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

internal suspend fun RegisterFixture.register(account: Account): List<AccountRegisterEntry> =
    repository.registerEntriesForAccount(account.id).first()

internal suspend fun RegisterFixture.register(category: Category): List<CategoryRegisterEntry> =
    repository.registerEntriesForCategory(category.id).first()

internal suspend fun RegisterFixture.register(payee: Payee): List<PayeeRegisterEntry> =
    repository.registerEntriesForPayee(payee.id).first()

internal fun RegisterFixture.createPayee(name: String): Payee = Payee(name = name).also { payees.add(it) }
