package com.munzenberger.money.data.api.reconcile

import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import kotlinx.coroutines.flow.Flow

interface ReconciliationRepository {
    /**
     * The transactions of the account with [accountId], and the transfers into or out of it from other accounts'
     * transactions, that aren't reconciled: their status is [TransactionStatusConstant.Unreconciled] or
     * [TransactionStatusConstant.Cleared]. A transfer goes by its transfer entry's own status, not its transaction's.
     *
     * Ordered by date, then by when their transaction was created. Emits an empty list for an unknown account, and
     * again whenever the entries change.
     */
    fun reconciliationEntriesForAccount(accountId: AccountId): Flow<List<ReconciliationEntry>>
}
