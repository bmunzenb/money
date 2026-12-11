package com.munzenberger.money.presentation.payees

import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.presentation.state.LoadState

/** The payee form, for adding a new payee or editing an existing one. */
data class PayeeSettingsUiState(
    /**
     * The payee being edited, as it was when the form was filled in from it, or null when adding a new payee. The
     * fields can't be shown until it's loaded.
     */
    val existingPayee: LoadState<Payee>? = null,
    /** The text in the payee's name field. */
    val name: String = "",
    /** The text in the payee's comments field, saved as its memo. It may span several lines. */
    val memo: String = "",
) {
    val isEditing: Boolean
        get() = existingPayee != null

    /** Whether the fields can be shown: always for a new payee, or once the payee being edited is loaded. */
    val isFormReady: Boolean
        get() = existingPayee == null || existingPayee is LoadState.Loaded
}
