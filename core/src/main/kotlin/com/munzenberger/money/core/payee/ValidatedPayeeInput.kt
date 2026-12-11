package com.munzenberger.money.core.payee

import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeId

/** A [PayeeInput] that's been validated: either the payee to write, or why it can't be written. */
internal sealed interface ValidatedPayeeInput {
    data class Valid(val payee: Payee) : ValidatedPayeeInput

    data class Invalid(val errors: Set<PayeeInputError>) : ValidatedPayeeInput
}

/**
 * Validates this input and, if it's valid, turns it into the payee with [payeeId]: values are trimmed, and blank
 * optional values are left out.
 */
internal fun PayeeInput.validate(payeeId: PayeeId): ValidatedPayeeInput {
    val errors = buildSet {
        if (name.isBlank()) add(PayeeInputError.BlankName)
    }
    if (errors.isNotEmpty()) {
        return ValidatedPayeeInput.Invalid(errors)
    }

    val payee = Payee(
        id = payeeId,
        name = name.trim(),
        memo = memo.trim().ifEmpty { null },
    )

    return ValidatedPayeeInput.Valid(payee)
}
