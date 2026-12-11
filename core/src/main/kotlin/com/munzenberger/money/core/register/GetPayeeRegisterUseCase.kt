package com.munzenberger.money.core.register

import com.munzenberger.money.core.asResult
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.register.PayeeRegisterEntry
import kotlinx.coroutines.flow.Flow

/**
 * Returns a flow of the register entries of the repository's payee with [PayeeId]: its transactions, from every
 * account, in the order the repository lists them, wrapped in a [Result] (see [asResult]). It emits again whenever
 * the entries change.
 *
 * An unknown payee, such as one that's been removed, has no entries.
 */
class GetPayeeRegisterUseCase {
    operator fun invoke(repository: MoneyRepository, payeeId: PayeeId): Flow<Result<List<PayeeRegisterEntry>>> =
        repository.registerEntriesForPayee(payeeId).asResult()
}
