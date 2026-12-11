package com.munzenberger.money.presentation.payees

import com.munzenberger.money.data.api.payee.PayeeWithLastTransactionDate
import com.munzenberger.money.presentation.state.LoadState

data class PayeeListUiState(
    val payees: LoadState<List<PayeeWithLastTransactionDate>> = LoadState.Loading,
)
