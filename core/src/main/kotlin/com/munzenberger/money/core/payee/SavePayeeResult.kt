package com.munzenberger.money.core.payee

import com.munzenberger.money.data.api.payee.Payee

sealed interface SavePayeeResult {
    data class Success(val payee: Payee) : SavePayeeResult

    /** The input failed validation, so nothing was written. */
    data class Invalid(val errors: Set<PayeeInputError>) : SavePayeeResult

    /** The input was valid, but the payee couldn't be written. */
    data class Failure(val cause: Throwable) : SavePayeeResult
}
