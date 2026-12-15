package com.munzenberger.money.core.reconcile

import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.account.StatementId
import kotlinx.datetime.LocalDate

/** The values entered for the statement to start reconciling with [StartReconciliationUseCase], as typed. */
data class StatementInput(
    /** The saved statement's id, as [CurrentStatement.id] gives it, or null to add a new statement. */
    val id: StatementId?,
    val accountId: AccountId,
    val closingDate: LocalDate,
    /** The opening balance, as typed. */
    val startingBalance: String,
    /** The closing balance, as typed. */
    val endingBalance: String,
    /**
     * Whether the balances are entered as the amount owed, as a liability's are, and so negated from the repository's
     * signs.
     */
    val isAmountOwed: Boolean,
)
