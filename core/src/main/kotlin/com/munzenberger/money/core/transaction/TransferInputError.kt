package com.munzenberger.money.core.transaction

/** Why a [TransferInput] can't be saved. Each error is for a single field. */
sealed interface TransferInputError {
    data object MissingAccount : TransferInputError

    /**
     * The amount is blank, isn't a valid amount, or is too large to fit in a [com.munzenberger.money.data.api.Money]
     * once negated.
     */
    data object InvalidAmount : TransferInputError

    /** The transfer is to or from its transaction's own account. */
    data object TransferToOwnAccount : TransferInputError
}
