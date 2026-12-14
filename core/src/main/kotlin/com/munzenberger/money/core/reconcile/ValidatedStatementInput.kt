package com.munzenberger.money.core.reconcile

import com.munzenberger.money.core.transaction.isNegatable
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.Statement
import com.munzenberger.money.data.api.account.StatementId

/** A [StatementInput] that's been validated: either the statement to write, or why it can't be written. */
internal sealed interface ValidatedStatementInput {
    data class Valid(val statement: Statement) : ValidatedStatementInput

    data class Invalid(val errors: Set<StatementInputError>) : ValidatedStatementInput
}

/**
 * Validates this input and, if it's valid, turns it into the unreconciled statement with [statementId]. Its balances
 * are negated to the repository's signs if they're the [StatementInput.isAmountOwed].
 */
internal fun StatementInput.validate(statementId: StatementId): ValidatedStatementInput {
    val startingBalance = balanceOrNull(startingBalance)
    val endingBalance = balanceOrNull(endingBalance)

    val errors = buildSet {
        if (startingBalance == null) add(StatementInputError.InvalidStartingBalance)
        if (endingBalance == null) add(StatementInputError.InvalidEndingBalance)
    }
    if (startingBalance == null || endingBalance == null) {
        return ValidatedStatementInput.Invalid(errors)
    }

    val statement = Statement(
        id = statementId,
        accountId = accountId,
        closingDate = closingDate,
        startingBalance = startingBalance,
        endingBalance = endingBalance,
        isReconciled = false,
    )

    return ValidatedStatementInput.Valid(statement)
}

/**
 * The balance typed as [text], with the repository's sign, or null if it's blank or isn't a valid amount. Amounts that
 * can't be negated are invalid whatever the sign, so a balance is valid for an asset or a liability alike.
 */
private fun StatementInput.balanceOrNull(text: String): Money? {
    val parsed = Money.parseOrNull(text)?.takeIf { it.isNegatable } ?: return null
    return if (isAmountOwed) -parsed else parsed
}
