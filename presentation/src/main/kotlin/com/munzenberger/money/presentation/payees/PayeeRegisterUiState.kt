package com.munzenberger.money.presentation.payees

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.register.PayeeRegisterEntry
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.toLoadState

/**
 * The state of a payee's details. [payee] is the route's payee, or an error if it can't be read or there's no payee
 * with the route's id, such as after it's removed. [register] is the payee's register entries, or an error if they
 * can't be read.
 */
data class PayeeRegisterUiState(
    val payee: LoadState<Payee> = LoadState.Loading,
    val register: LoadState<List<PayeeRegisterEntry>> = LoadState.Loading,
) {
    /** Whether the payee's settings can be opened: once the payee is loaded, so there's a payee to edit. */
    val canOpenPayeeSettings: Boolean
        get() = payee is LoadState.Loaded

    /**
     * The total of the register's entries' amounts, or zero if it has none, once the register loads. It's an error if
     * the register can't be read, or if the total overflows or mixes currencies.
     */
    val total: LoadState<Money>
        get() = when (val register = register) {
            LoadState.Loading -> LoadState.Loading
            LoadState.Error -> LoadState.Error
            is LoadState.Loaded -> runCatching {
                register.value.map { it.amount }.reduceOrNull(Money::plus) ?: Money(0)
            }.toLoadState()
        }
}
