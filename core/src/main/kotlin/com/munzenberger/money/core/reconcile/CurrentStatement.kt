package com.munzenberger.money.core.reconcile

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.account.Statement
import com.munzenberger.money.data.api.account.StatementId
import kotlinx.datetime.LocalDate

/**
 * The statement to reconcile next, from [GetCurrentStatementUseCase]: a projection of an unreconciled [Statement]
 * that may not be in the repository yet.
 *
 * [id] is the saved statement's, or null for a new statement that isn't in the repository yet, so
 * [StartReconciliationUseCase] adds a statement when it's null and updates the saved one otherwise. A new statement
 * also has no [endingBalance] until the user enters one.
 */
data class CurrentStatement(
    val id: StatementId?,
    val accountId: AccountId,
    val closingDate: LocalDate,
    val startingBalance: Money,
    val endingBalance: Money?,
)
