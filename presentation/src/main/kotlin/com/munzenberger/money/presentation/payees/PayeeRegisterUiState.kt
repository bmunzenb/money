package com.munzenberger.money.presentation.payees

import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.presentation.state.LoadState

/**
 * The state of a payee's details. [payee] is the route's payee, or an error if it can't be read or there's no payee
 * with the route's id, such as after it's removed.
 */
data class PayeeRegisterUiState(
    val payee: LoadState<Payee> = LoadState.Loading,
) {
    /** Whether the payee's settings can be opened: once the payee is loaded, so there's a payee to edit. */
    val canOpenPayeeSettings: Boolean
        get() = payee is LoadState.Loaded
}
