package com.munzenberger.money.core.reconcile

/** Why a [StatementInput] can't be saved. Each error is for a single field. */
enum class StatementInputError {
    /**
     * The opening balance is blank, isn't a valid amount, or is too large to fit in a
     * [com.munzenberger.money.data.api.Money] once negated.
     */
    InvalidStartingBalance,

    /**
     * The closing balance is blank, isn't a valid amount, or is too large to fit in a
     * [com.munzenberger.money.data.api.Money] once negated.
     */
    InvalidEndingBalance,
}
