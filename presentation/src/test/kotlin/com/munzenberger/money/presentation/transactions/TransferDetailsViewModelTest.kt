package com.munzenberger.money.presentation.transactions

import com.munzenberger.money.data.api.transaction.TransferEntryId
import com.munzenberger.money.presentation.navigation.Route
import kotlin.test.Test
import kotlin.test.assertEquals

class TransferDetailsViewModelTest {

    private fun viewModel() = TransferDetailsViewModel(Route.TransferDetails(TransferEntryId()))

    @Test
    fun `the number starts empty`() {
        assertEquals("", viewModel().state.value.number)
    }

    @Test
    fun `onNumberChange sets the number`() {
        val viewModel = viewModel()

        viewModel.onNumberChange("1043")

        assertEquals("1043", viewModel.state.value.number)
    }
}
