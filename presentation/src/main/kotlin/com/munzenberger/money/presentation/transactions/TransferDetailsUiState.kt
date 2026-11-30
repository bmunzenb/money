package com.munzenberger.money.presentation.transactions

import com.munzenberger.money.data.api.transaction.TransferEntry
import com.munzenberger.money.presentation.state.LoadState

/** The transfer details form, for editing an existing transfer entry. */
data class TransferDetailsUiState(
    /**
     * The transfer entry being edited, as it was when the form was filled in from it. The fields can't be shown until
     * it's loaded.
     */
    val existingTransfer: LoadState<TransferEntry> = LoadState.Loading,
    /** The transfer's number, such as a check number: the saved number once the transfer is loaded. */
    val number: String = "",
)
