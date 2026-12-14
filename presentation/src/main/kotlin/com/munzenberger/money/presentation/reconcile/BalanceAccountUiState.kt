package com.munzenberger.money.presentation.reconcile

import com.munzenberger.money.core.reconcile.CurrentStatement
import com.munzenberger.money.presentation.state.LoadState

/**
 * The balance account dialog, which begins balancing an account against a statement. [statement] is the account's
 * current statement (see [CurrentStatement]), or an error if it couldn't be read.
 */
data class BalanceAccountUiState(
    val statement: LoadState<CurrentStatement> = LoadState.Loading,
)
