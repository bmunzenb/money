package com.munzenberger.money.data.sqlite.reconcile

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.reconcile.ReconciliationEntry
import com.munzenberger.money.data.api.reconcile.ReconciliationRepository
import com.munzenberger.money.data.api.transaction.TransactionId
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
 * Lists an account's entries that aren't reconciled: its own transactions, and the transfer entries of other
 * transactions that move money into or out of it, ordered like the account's register.
 */
internal class SqliteReconciliationRepository(
    private val database: MoneyDatabase,
    private val context: CoroutineContext = Dispatchers.IO,
) : ReconciliationRepository {

    // Each query rereads on its own when a commit changes it, so a commit that changes both, such as one that clears
    // a transaction and a transfer, can emit a list with only one of them changed before the other rereads.
    override fun reconciliationEntriesForAccount(accountId: AccountId): Flow<List<ReconciliationEntry>> {
        val id = accountId.value
        return combine(
            database.reconciliationQueries.selectUnreconciledTransactions(id, ::transactionRow)
                .asFlow().mapToList(context),
            database.reconciliationQueries.selectUnreconciledTransfers(id, ::transferRow)
                .asFlow().mapToList(context),
        ) { transactions, transfers ->
            // Rows written in the same millisecond tie on created, so the id breaks the tie and keeps the order the
            // same every time, as in the register.
            (transactions + transfers)
                .sortedWith(compareBy({ it.entry.date }, { it.created }, { it.id }))
                .map { it.entry }
        }
    }

    /** An entry with the columns it's ordered by that it doesn't expose. */
    private class Row(val id: Uuid, val created: Long, val entry: ReconciliationEntry)

    private fun transactionRow(
        transactionId: Uuid,
        date: Long,
        created: Long,
        number: String?,
        payeeId: Uuid?,
        payeeName: String?,
        memo: String?,
        amount: Long,
        statusId: Long,
        statusValue: String,
    ) = Row(
        id = transactionId,
        created = created,
        entry = ReconciliationEntry.Transaction(
            transactionId = TransactionId(transactionId),
            date = LocalDate.fromEpochDays(date),
            number = number,
            payeeId = payeeId?.let { PayeeId(it) },
            payeeName = payeeName,
            memo = memo,
            amount = Money(amount),
            status = transactionStatus(statusId, statusValue),
        ),
    )

    private fun transferRow(
        transferEntryId: Uuid,
        transactionId: Uuid,
        date: Long,
        created: Long,
        number: String?,
        payeeId: Uuid?,
        payeeName: String?,
        memo: String?,
        amount: Long,
        statusId: Long,
        statusValue: String,
        transactionAccountId: Uuid,
        accountName: String,
    ) = Row(
        id = transferEntryId,
        created = created,
        entry = ReconciliationEntry.Transfer(
            transferEntryId = TransferEntryId(transferEntryId),
            transactionId = TransactionId(transactionId),
            date = LocalDate.fromEpochDays(date),
            number = number,
            payeeId = payeeId?.let { PayeeId(it) },
            payeeName = payeeName,
            memo = memo,
            // The transfer entry's amount is from its parent transaction's account's view.
            amount = -Money(amount),
            status = transactionStatus(statusId, statusValue),
            accountId = AccountId(transactionAccountId),
            accountName = accountName,
        ),
    )
}
