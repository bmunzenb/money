package com.munzenberger.money.presentation.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.transaction.GetTransferEntryUseCase
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The transfer details form, shown at [route], which edits the existing transfer entry it names. */
class TransferDetailsViewModel(
    private val route: Route.TransferDetails,
    private val repositoryController: MoneyRepositoryController,
    private val getTransferEntry: GetTransferEntryUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(TransferDetailsUiState())
    val state: StateFlow<TransferDetailsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { loadExistingTransfer() }
    }

    /**
     * Fills in the form from the saved transfer entry. It's read only once, so a later change to it doesn't overwrite
     * what the user has typed.
     */
    private suspend fun loadExistingTransfer() {
        val transfer = repositoryController.flow { getTransferEntry(it, route.transferEntryId) }.first().getOrNull()
            ?: return _state.update { it.copy(existingTransfer = LoadState.Error) }

        _state.update { state ->
            state.copy(
                existingTransfer = LoadState.Loaded(transfer),
                number = transfer.number.orEmpty(),
            )
        }
    }

    fun onNumberChange(number: String) {
        _state.update { it.copy(number = number) }
    }
}
