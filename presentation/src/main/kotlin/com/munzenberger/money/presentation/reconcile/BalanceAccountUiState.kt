package com.munzenberger.money.presentation.reconcile

import com.munzenberger.money.core.reconcile.CurrentStatement
import com.munzenberger.money.presentation.state.LoadState
import kotlinx.datetime.LocalDate

/** The balance account dialog, which begins balancing an account against its current statement. */
data class BalanceAccountUiState(
    /**
     * The account's current statement (see [CurrentStatement]), as it was read, or an error if it couldn't be. The
     * fields are filled in from it once it loads, and can't be shown until then.
     */
    val currentStatement: LoadState<CurrentStatement> = LoadState.Loading,
    /** The statement's closing date, or null until the statement loads. */
    val closingDate: LocalDate? = null,
)
