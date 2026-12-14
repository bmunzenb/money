package com.munzenberger.money.presentation.reconcile

import com.munzenberger.money.core.reconcile.CurrentStatement
import com.munzenberger.money.presentation.state.LoadState
import kotlinx.datetime.LocalDate

/** The balance account dialog, which begins balancing an account against its current statement. */
data class BalanceAccountUiState(
    /**
     * The account's current statement (see [CurrentStatement]), as it was read with the repository's signs, or an error
     * if it or its account couldn't be. The fields are filled in from it once it loads, and can't be shown until then.
     */
    val currentStatement: LoadState<CurrentStatement> = LoadState.Loading,
    /**
     * Whether the balance fields show the amount owed, negated from [currentStatement]'s, as the register shows a
     * liability's balances. Set once the statement loads.
     */
    val showsBalanceOwed: Boolean = false,
    /** The statement's closing date, or null until the statement loads. */
    val closingDate: LocalDate? = null,
    /** The text in the opening balance field, as the amount owed for a liability (see [showsBalanceOwed]). */
    val startingBalance: String = "",
    /** Whether [startingBalance] should be shown as invalid; only set once the user leaves the field. */
    val isStartingBalanceError: Boolean = false,
    /**
     * The text in the closing balance field, as the amount owed for a liability (see [showsBalanceOwed]). It's blank
     * for a new statement until the user enters one.
     */
    val endingBalance: String = "",
    /** Whether [endingBalance] should be shown as invalid; only set once the user leaves the field. */
    val isEndingBalanceError: Boolean = false,
)
