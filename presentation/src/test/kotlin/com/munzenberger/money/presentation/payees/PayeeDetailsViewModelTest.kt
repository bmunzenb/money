package com.munzenberger.money.presentation.payees

import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.presentation.navigation.Route
import kotlin.test.Test
import kotlin.test.assertEquals

class PayeeDetailsViewModelTest {

    @Test
    fun `state starts blank`() {
        val viewModel = PayeeDetailsViewModel(Route.PayeeDetails(PayeeId()))

        assertEquals(PayeeDetailsUiState, viewModel.state.value)
    }
}
