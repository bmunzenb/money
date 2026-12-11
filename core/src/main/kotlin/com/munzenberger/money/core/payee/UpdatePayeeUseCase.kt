package com.munzenberger.money.core.payee

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.payee.PayeeId

/**
 * Validates a [PayeeInput] and, if it's valid, replaces the existing payee with [PayeeId] in the repository with it.
 */
class UpdatePayeeUseCase {
    suspend operator fun invoke(
        repository: MoneyRepository,
        payeeId: PayeeId,
        input: PayeeInput,
    ): SavePayeeResult =
        repository.savePayee(input, payeeId) { update(it) }
}
