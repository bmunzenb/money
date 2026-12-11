package com.munzenberger.money.core.payee

import com.munzenberger.money.core.asResult
import com.munzenberger.money.core.requireFound
import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeId
import kotlinx.coroutines.flow.Flow

/**
 * Returns a flow of the repository's payee with [PayeeId], wrapped in a [Result] (see [asResult]). It emits again
 * whenever the payee changes.
 *
 * If there's no such payee, such as after it's removed, it emits a failure with an [EntityNotFoundException] (see
 * [requireFound]).
 */
class GetPayeeUseCase {
    operator fun invoke(repository: MoneyRepository, payeeId: PayeeId): Flow<Result<Payee>> =
        repository.payeeById(payeeId)
            .asResult()
            .requireFound { "No payee with id ${payeeId.value}" }
}
