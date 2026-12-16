package com.munzenberger.money.core.reconcile

import com.munzenberger.money.core.asResult
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.reconcile.ReconciliationEntry
import com.munzenberger.money.data.api.reconcile.ReconciliationRepository
import kotlinx.coroutines.flow.Flow

/**
 * Returns a flow of the entries of the account with [AccountId] that aren't reconciled yet, for marking them cleared
 * against a statement, wrapped in a [Result] (see [asResult]). It emits again whenever the entries change.
 *
 * The entries are those of [ReconciliationRepository.reconciliationEntriesForAccount], in its order: the account's
 * own transactions and the transfers into or out of it, ordered like the account's register. An unknown account has
 * no entries.
 */
class GetReconciliationEntriesUseCase {
    operator fun invoke(repository: MoneyRepository, accountId: AccountId): Flow<Result<List<ReconciliationEntry>>> =
        repository.reconciliationEntriesForAccount(accountId)
            .asResult()
}
