package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.account.AccountId

/** The values entered for a transfer entry, as typed into the transfer details form. */
data class TransferInput(
    /** The account the transfer is to or from, or null if none is chosen. */
    val accountId: AccountId?,
    /**
     * Whether the transfer raises or lowers the balance of [accountId]'s account. That's the opposite of the type from
     * the transaction's account, which the saved entry's amount is from.
     */
    val type: TransactionType,
    val number: String,
    /** The amount, as a positive amount; [type] gives the sign. */
    val amount: String,
    val memo: String,
    /**
     * Whether the transfer has cleared the bank. A reconciled transfer stays reconciled while it's in the same account,
     * whatever this is, since only reconciling it against a statement changes that.
     */
    val isCleared: Boolean,
)
