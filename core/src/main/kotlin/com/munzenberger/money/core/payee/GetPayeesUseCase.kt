package com.munzenberger.money.core.payee

import com.munzenberger.money.core.asResult
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.payee.PayeeWithLastTransactionDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Returns a flow of the repository's payees, each with the date of its most recent transaction, or null if it has
 * none, wrapped in a [Result] (see [asResult]). The payees are sorted by name.
 */
class GetPayeesUseCase {
    operator fun invoke(repository: MoneyRepository): Flow<Result<List<PayeeWithLastTransactionDate>>> =
        repository.payeesWithLastTransactionDate
            .map { payees -> payees.sortedBy { it.payee.name.lowercase() } }
            .asResult()
}
