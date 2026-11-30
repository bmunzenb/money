package com.munzenberger.money.presentation.transactions

import com.munzenberger.money.core.transaction.SavedTransfer
import com.munzenberger.money.core.transaction.TransactionType
import com.munzenberger.money.data.api.Money
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** One line of the transaction's split, as the user has entered it. */
data class TransactionEntryInput @OptIn(ExperimentalUuidApi::class) constructor(
    /** Identifies the row in the list, since its entry gets a new id each time the transaction is saved. */
    val key: Uuid = Uuid.generateV7(),
    /**
     * The text in the category field: an existing category's or transfer account's text, or a new category's name
     * typed in. Empty for a new row, or the saved category's text of an entry being edited.
     */
    val categoryText: String = "",
    /** The category or transfer account matching [categoryText], or null if the text is blank or for a new category. */
    val category: TransactionCategory? = null,
    /**
     * Why [category] should be shown as invalid, or null if it shouldn't; only set once the user tries to save, or
     * presses Done in the split dialog.
     */
    val categoryError: EntryCategoryError? = null,
    /** The text in the amount field, as a positive amount; the form's [TransactionType] gives the sign. */
    val amountText: String = "",
    /**
     * Whether [amountText] should be shown as invalid: set once the user leaves the field with text that isn't a valid
     * amount, or tries to save or presses Done in the split dialog without a valid amount.
     */
    val isAmountError: Boolean = false,
    val memo: String = "",
    /**
     * The transfer the row's entry was saved as, or null for a new row or one saved with a category. Its number and
     * status are kept only while [category] is still a transfer to its account.
     */
    val savedTransfer: SavedTransfer? = null,
)

/** Why a row's category can't be saved. */
enum class EntryCategoryError {
    /** The row has no category or transfer account. */
    Missing,

    /** The row transfers to or from the transaction's own account. */
    TransferToOwnAccount,
}

/**
 * The sum of the rows' amounts, as entered, with a blank amount counting as zero. Null if any row's amount isn't a
 * valid amount, or the sum is too large to fit in a [Money], since there's no total to show.
 */
fun List<TransactionEntryInput>.total(): Money? {
    val amounts = map { input -> if (input.amountText.isBlank()) Money(0) else Money.parseOrNull(input.amountText) }
    return try {
        amounts.fold(Money(0)) { total, amount -> total + (amount ?: return null) }
    } catch (_: ArithmeticException) {
        // Too large to fit in a Money.
        null
    }
}
