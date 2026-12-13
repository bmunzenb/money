package com.munzenberger.money.data.sqlite.register

import app.cash.sqldelight.Query
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.register.CategoryRegisterEntry
import com.munzenberger.money.data.api.register.PayeeRegisterEntry
import com.munzenberger.money.data.api.register.AccountRegisterEntry
import com.munzenberger.money.data.api.register.RegisterTransactionEntry
import com.munzenberger.money.data.api.register.RegisterRepository
import com.munzenberger.money.data.api.transaction.CategoryEntryId
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransferEntryId
import com.munzenberger.money.data.sqlite.MoneyDatabase
import com.munzenberger.money.data.sqlite.transaction.transactionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlin.uuid.Uuid

/**
 * Builds an account's register from its own transactions and from the transfer entries of other
 * transactions that move money into or out of it.
 *
 * Entries are ordered by date, then by when their transaction was created (a transfer uses its
 * parent transaction's date and created time). Each entry's balance is the account's initial balance
 * plus the amounts of every entry up to and including it.
 *
 * Also builds a category's register from the category entries in it and in its descendant categories, and a payee's
 * register from the transactions with it, each with its category and transfer entries.
 */
internal class SqliteRegisterRepository(
    private val database: MoneyDatabase,
    private val context: CoroutineContext = Dispatchers.IO,
) : RegisterRepository {

    // Each query rereads on its own when a commit changes it, and the register is rebuilt from their latest
    // results. A commit that changes several queries can emit in-between registers as each one rereads, such as
    // a new transaction before its entries, but the register settles once they've all reread.
    override fun registerEntriesForAccount(accountId: AccountId): Flow<List<AccountRegisterEntry>> {
        val id = accountId.value
        return combine(
            database.registerQueries.selectInitialBalance(id).asFlow().mapToOneOrNull(context),
            transactionRows(id).asFlow().mapToList(context),
            categoryEntries(database.registerQueries.selectCategoryEntries(id, ::categoryEntryRow)),
            database.registerQueries.selectTransferEntries(id, ::transferEntryRow).asFlow().mapToList(context),
            transferRows(id).asFlow().mapToList(context)
        ) { initialBalance, transactionRows, categoryEntries, transferEntryRows, transferRows ->
            if (initialBalance == null) {
                emptyList()
            } else {
                buildRegister(
                    initialBalance = Money(initialBalance),
                    transactions = transactionRows,
                    entries = categoryEntries + transferEntryRows,
                    transfers = transferRows
                )
            }
        }
    }

    override fun registerEntriesForCategory(categoryId: CategoryId): Flow<List<CategoryRegisterEntry>> =
        combine(
            categoryRegisterRows(categoryId.value).asFlow().mapToList(context),
            categoryParentRows().asFlow().mapToList(context),
        ) { entryRows, categoryRows ->
            val categoriesById = categoryRows.associateBy { it.id }
            entryRows.map { it.toEntry(ancestorCategoryNames(it.categoryId.value, categoriesById)) }
        }

    // Like the account register, the entries are read separately from their transactions and attached to them, so a
    // commit that changes both can emit in-between registers until they've all reread.
    override fun registerEntriesForPayee(payeeId: PayeeId): Flow<List<PayeeRegisterEntry>> {
        val id = payeeId.value
        return combine(
            payeeRegisterRows(id).asFlow().mapToList(context),
            categoryEntries(database.registerQueries.selectPayeeCategoryEntries(id, ::categoryEntryRow)),
            database.registerQueries.selectPayeeTransferEntries(id, ::transferEntryRow).asFlow().mapToList(context),
        ) { payeeRows, categoryEntries, transferEntryRows ->
            val entriesByTransactionId = entriesByTransactionId(categoryEntries + transferEntryRows)
            payeeRows.map { it.toEntry(entriesByTransactionId[it.transactionId.value].orEmpty()) }
        }
    }

    /** The payee register's rows, already in register order, before their entries are known. */
    private fun payeeRegisterRows(payeeId: Uuid): Query<PayeeRegisterRow> =
        database.registerQueries
            .selectPayeeRegisterEntries(payeeId) {
                transactionId,
                accountId,
                accountName,
                date,
                entryPayeeId,
                payeeName,
                ->
                PayeeRegisterRow(
                    transactionId = TransactionId(transactionId),
                    accountId = AccountId(accountId),
                    accountName = accountName,
                    date = LocalDate.fromEpochDays(date),
                    payeeId = PayeeId(entryPayeeId),
                    payeeName = payeeName,
                )
            }

    /** The category register's rows, already in register order, before their categories' ancestors are known. */
    private fun categoryRegisterRows(categoryId: Uuid): Query<CategoryRegisterRow> =
        database.registerQueries
            .selectCategoryRegisterEntries(categoryId) {
                categoryEntryId,
                transactionId,
                accountId,
                accountName,
                date,
                payeeId,
                payeeName,
                entryCategoryId,
                categoryName,
                amount,
                ->
                CategoryRegisterRow(
                    categoryEntryId = CategoryEntryId(categoryEntryId),
                    transactionId = TransactionId(transactionId),
                    accountId = AccountId(accountId),
                    accountName = accountName,
                    date = LocalDate.fromEpochDays(date),
                    payeeId = payeeId?.let { PayeeId(it) },
                    payeeName = payeeName,
                    categoryId = CategoryId(entryCategoryId),
                    categoryName = categoryName,
                    amount = Money(amount),
                )
            }

    private fun transactionRows(accountId: Uuid): Query<TransactionRow> =
        database.registerQueries
            .selectTransactions(accountId) {
                transactionId,
                payeeId,
                payeeName,
                date,
                created,
                number,
                memo,
                statusId,
                statusValue,
                ->
                TransactionRow(
                    transactionId = transactionId,
                    payeeId = payeeId?.let { PayeeId(it) },
                    payeeName = payeeName,
                    date = LocalDate.fromEpochDays(date),
                    created = created,
                    number = number,
                    memo = memo,
                    status = transactionStatus(statusId, statusValue),
                )
            }

    /**
     * The category entries [categoryEntryRows] reads, each with its category's ancestors, from the latest entries and
     * categories.
     */
    private fun categoryEntries(categoryEntryRows: Query<CategoryEntryRow>): Flow<List<EntryRow>> =
        combine(
            categoryEntryRows.asFlow().mapToList(context),
            categoryParentRows().asFlow().mapToList(context),
        ) { entryRows, categoryRows ->
            val categoriesById = categoryRows.associateBy { it.id }
            entryRows.map { it.toEntryRow(ancestorCategoryNames(it.categoryId, categoriesById)) }
        }

    private fun categoryParentRows(): Query<CategoryParentRow> =
        database.registerQueries.selectCategoryParents { id, name, parentId -> CategoryParentRow(id, name, parentId) }

    private fun transferRows(accountId: Uuid): Query<TransferRow> =
        database.registerQueries
            .selectTransfers(accountId) {
                transferEntryId,
                transactionId,
                payeeId,
                payeeName,
                date,
                created,
                amount,
                number,
                memo,
                statusId,
                statusValue,
                accountIdValue,
                accountName,
                ->
                TransferRow(
                    transferEntryId = TransferEntryId(transferEntryId),
                    transactionId = TransactionId(transactionId),
                    payeeId = payeeId?.let { PayeeId(it) },
                    payeeName = payeeName,
                    date = LocalDate.fromEpochDays(date),
                    created = created,
                    // The transfer entry's amount is from its parent transaction's account's view.
                    amount = -Money(amount),
                    number = number,
                    memo = memo,
                    status = transactionStatus(statusId, statusValue),
                    accountId = AccountId(accountIdValue),
                    accountName = accountName,
                )
            }

    private fun buildRegister(
        initialBalance: Money,
        transactions: List<TransactionRow>,
        entries: List<EntryRow>,
        transfers: List<TransferRow>,
    ): List<AccountRegisterEntry> {
        val entriesByTransactionId = entriesByTransactionId(entries)

        val rows = transactions.map { transaction ->
            transaction.toRegisterRow(entriesByTransactionId[transaction.transactionId].orEmpty())
        } + transfers.map { it.toRegisterRow() }

        var balance = initialBalance
        // Rows written in the same millisecond tie on created, so the id breaks the tie and keeps the order, and
        // the running balance, the same every time.
        return rows
            .sortedWith(compareBy({ it.date }, { it.created }, { it.id }))
            .map { row ->
                balance += row.amount
                row.toEntry(balance)
            }
    }

    /** A payee register entry before its entries are known. */
    private data class PayeeRegisterRow(
        val transactionId: TransactionId,
        val accountId: AccountId,
        val accountName: String,
        val date: LocalDate,
        val payeeId: PayeeId,
        val payeeName: String,
    ) {
        // The amount is summed from the same entries the register entry shows, so the two always agree, even in a
        // register emitted before all of its queries have reread.
        fun toEntry(entries: List<RegisterTransactionEntry>) = PayeeRegisterEntry(
            transactionId = transactionId,
            accountId = accountId,
            accountName = accountName,
            date = date,
            payeeId = payeeId,
            payeeName = payeeName,
            amount = entries.total(),
            entries = entries,
        )
    }

    /** A register entry before its balance is known. */
    private class RegisterRow(
        val id: Uuid,
        val date: LocalDate,
        val created: Long,
        val amount: Money,
        val toEntry: (balance: Money) -> AccountRegisterEntry,
    )

    private data class TransactionRow(
        val transactionId: Uuid,
        val payeeId: PayeeId?,
        val payeeName: String?,
        val date: LocalDate,
        val created: Long,
        val number: String?,
        val memo: String?,
        val status: TransactionStatus,
    ) {
        fun toRegisterRow(entries: List<RegisterTransactionEntry>): RegisterRow {
            val amount = entries.total()
            return RegisterRow(
                id = transactionId,
                date = date,
                created = created,
                amount = amount,
                toEntry = { balance ->
                    AccountRegisterEntry.Transaction(
                        transactionId = TransactionId(transactionId),
                        payeeId = payeeId,
                        payeeName = payeeName,
                        date = date,
                        amount = amount,
                        balance = balance,
                        number = number,
                        memo = memo,
                        status = status,
                        entries = entries,
                    )
                },
            )
        }
    }

    private data class CategoryRegisterRow(
        val categoryEntryId: CategoryEntryId,
        val transactionId: TransactionId,
        val accountId: AccountId,
        val accountName: String,
        val date: LocalDate,
        val payeeId: PayeeId?,
        val payeeName: String?,
        val categoryId: CategoryId,
        val categoryName: String,
        val amount: Money,
    ) {
        fun toEntry(ancestorCategoryNames: List<String>) = CategoryRegisterEntry(
            transactionId = transactionId,
            accountId = accountId,
            accountName = accountName,
            date = date,
            payeeId = payeeId,
            payeeName = payeeName,
            categoryEntryId = categoryEntryId,
            categoryId = categoryId,
            categoryName = categoryName,
            ancestorCategoryNames = ancestorCategoryNames,
            amount = amount,
        )
    }

    private data class TransferRow(
        val transferEntryId: TransferEntryId,
        val transactionId: TransactionId,
        val payeeId: PayeeId?,
        val payeeName: String?,
        val date: LocalDate,
        val created: Long,
        val amount: Money,
        val number: String?,
        val memo: String?,
        val status: TransactionStatus,
        val accountId: AccountId,
        val accountName: String,
    ) {
        fun toRegisterRow() = RegisterRow(
            id = transferEntryId.value,
            date = date,
            created = created,
            amount = amount,
            toEntry = { balance ->
                AccountRegisterEntry.Transfer(
                    transferEntryId = transferEntryId,
                    transactionId = transactionId,
                    payeeId = payeeId,
                    payeeName = payeeName,
                    date = date,
                    amount = amount,
                    balance = balance,
                    number = number,
                    memo = memo,
                    status = status,
                    accountId = accountId,
                    accountName = accountName,
                )
            },
        )
    }
}

/** A category's name and parent, for looking up a category's ancestors. */
private data class CategoryParentRow(val id: Uuid, val name: String, val parentId: Uuid?)

/**
 * The names of the ancestors of the category with [categoryId], from its top-level category down to its parent. The
 * path stops below a parent that isn't in [categoriesById], or that's already on it, so a parent cycle ends instead of
 * repeating.
 */
private fun ancestorCategoryNames(categoryId: Uuid, categoriesById: Map<Uuid, CategoryParentRow>): List<String> {
    val onPath = mutableSetOf(categoryId)
    val names = ArrayDeque<String>()
    var parent = categoriesById[categoryId]?.parentId?.let(categoriesById::get)
    while (parent != null && onPath.add(parent.id)) {
        names.addFirst(parent.name)
        parent = parent.parentId?.let(categoriesById::get)
    }
    return names
}

/** A transaction's category or transfer entry, with its transaction and its order in it. */
private data class EntryRow(
    val transactionId: Uuid,
    val orderInTransaction: Long,
    val entry: RegisterTransactionEntry,
)

/** A category entry before its category's ancestors are known. */
private data class CategoryEntryRow(
    val categoryEntryId: CategoryEntryId,
    val transactionId: Uuid,
    val categoryId: Uuid,
    val categoryName: String,
    val amount: Money,
    val orderInTransaction: Long,
) {
    fun toEntryRow(ancestorCategoryNames: List<String>) = EntryRow(
        transactionId = transactionId,
        orderInTransaction = orderInTransaction,
        entry = RegisterTransactionEntry.Category(
            categoryEntryId = categoryEntryId,
            categoryId = CategoryId(categoryId),
            categoryName = categoryName,
            ancestorCategoryNames = ancestorCategoryNames,
            amount = amount,
        ),
    )
}

/** A transaction's amount: the sum of its entries' amounts, or zero if it has none. */
private fun List<RegisterTransactionEntry>.total(): Money = fold(Money(0)) { sum, entry -> sum + entry.amount }

/**
 * The entries' [RegisterTransactionEntry]s, grouped by their transaction's id, each group in its order in the
 * transaction.
 */
private fun entriesByTransactionId(entries: List<EntryRow>): Map<Uuid, List<RegisterTransactionEntry>> =
    entries
        .groupBy { it.transactionId }
        .mapValues { (_, rows) -> rows.sortedBy { it.orderInTransaction }.map { it.entry } }

// Maps a row of selectCategoryEntries or selectPayeeCategoryEntries, which have the same columns.
private fun categoryEntryRow(
    categoryEntryId: Uuid,
    transactionId: Uuid,
    categoryId: Uuid,
    categoryName: String,
    amount: Long,
    orderInTransaction: Long,
) = CategoryEntryRow(
    categoryEntryId = CategoryEntryId(categoryEntryId),
    transactionId = transactionId,
    categoryId = categoryId,
    categoryName = categoryName,
    amount = Money(amount),
    orderInTransaction = orderInTransaction,
)

// Maps a row of selectTransferEntries or selectPayeeTransferEntries, which have the same columns.
private fun transferEntryRow(
    transferEntryId: Uuid,
    transactionId: Uuid,
    transferAccountId: Uuid,
    accountName: String,
    amount: Long,
    orderInTransaction: Long,
) = EntryRow(
    transactionId = transactionId,
    orderInTransaction = orderInTransaction,
    entry = RegisterTransactionEntry.Transfer(
        transferEntryId = TransferEntryId(transferEntryId),
        accountId = AccountId(transferAccountId),
        accountName = accountName,
        amount = Money(amount),
    ),
)
