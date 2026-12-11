package com.munzenberger.money.core.payee

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.payee.PayeeId

/** Validates a [PayeeInput] and, if it's valid, adds it to the repository as a new payee. */
class CreatePayeeUseCase {
    suspend operator fun invoke(repository: MoneyRepository, input: PayeeInput): SavePayeeResult =
        repository.savePayee(input, PayeeId()) { add(it) }
}
