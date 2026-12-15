package com.munzenberger.money.core.reconcile

import com.munzenberger.money.data.api.account.Statement

sealed interface StartReconciliationResult {
    /** The statement was written; [statement] is as saved, with the id a new statement was given. */
    data class Success(val statement: Statement) : StartReconciliationResult

    /** The input failed validation, so nothing was written. */
    data class Invalid(val errors: Set<StatementInputError>) : StartReconciliationResult

    /** The input was valid, but the statement couldn't be written. */
    data class Failure(val cause: Throwable) : StartReconciliationResult
}
