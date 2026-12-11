package com.munzenberger.money.presentation.payees

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.payee.CreatePayeeUseCase
import com.munzenberger.money.core.payee.GetPayeeUseCase
import com.munzenberger.money.core.payee.PayeeInput
import com.munzenberger.money.core.payee.PayeeInputError
import com.munzenberger.money.core.payee.SavePayeeResult
import com.munzenberger.money.core.payee.UpdatePayeeUseCase
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.database.repository
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.SaveState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The payee form, shown at [route]. For [Route.PayeeSettings], it edits that payee, starting from its saved values;
 * for [Route.NewPayee], it adds a new payee.
 */
class PayeeSettingsViewModel(
    // This screen's route, so going back only pops this screen, even if a save finishes after the user has left it.
    private val route: Route.PayeeFormRoute,
    private val repositoryController: MoneyRepositoryController,
    private val navigator: Navigator,
    private val createPayee: CreatePayeeUseCase,
    private val updatePayee: UpdatePayeeUseCase,
    private val getPayee: GetPayeeUseCase,
) : ViewModel() {

    private val payeeId: PayeeId? = when (route) {
        Route.NewPayee -> null
        is Route.PayeeSettings -> route.payeeId
    }

    private val _state = MutableStateFlow(
        PayeeSettingsUiState(existingPayee = payeeId?.let { LoadState.Loading })
    )
    val state: StateFlow<PayeeSettingsUiState> = _state.asStateFlow()

    init {
        if (payeeId != null) {
            viewModelScope.launch { loadExistingPayee(payeeId) }
        }
    }

    /**
     * Fills in the form from the saved payee. It's read only once, so a later change to the payee doesn't overwrite
     * what the user has typed.
     */
    private suspend fun loadExistingPayee(payeeId: PayeeId) {
        val payee = repositoryController.flow { getPayee(it, payeeId) }.first().getOrNull()

        if (payee == null) {
            _state.update { it.copy(existingPayee = LoadState.Error) }
            return
        }

        _state.update { it.filledInFrom(payee) }
    }

    fun onNameChange(name: String) {
        // Clear the error as soon as the name is filled in.
        _state.update { it.copy(name = name, isNameError = it.isNameError && name.isBlank()) }
    }

    fun onMemoChange(memo: String) {
        _state.update { it.copy(memo = memo) }
    }

    fun onSaveClick() {
        val current = _state.value
        if (!current.canSave) return

        val repository = repositoryController.repository
        if (repository == null) {
            _state.update { it.copy(saveState = SaveState.Failed) }
            return
        }

        _state.update { it.copy(saveState = SaveState.Saving) }

        viewModelScope.launch {
            val input = current.toPayeeInput()
            val result = if (payeeId == null) {
                createPayee(repository, input)
            } else {
                updatePayee(repository, payeeId, input)
            }
            when (result) {
                is SavePayeeResult.Success -> navigator.back(from = route)
                is SavePayeeResult.Invalid -> _state.update {
                    it.copy(
                        isNameError = PayeeInputError.BlankName in result.errors,
                        saveState = SaveState.Idle,
                    )
                }
                is SavePayeeResult.Failure -> _state.update { it.copy(saveState = SaveState.Failed) }
            }
        }
    }

    // Leaving while saving would drop the save's result, so the user stays until it finishes.
    fun onBackClick() {
        if (_state.value.saveState == SaveState.Saving) return
        navigator.back(from = route)
    }
}

private fun PayeeSettingsUiState.filledInFrom(payee: Payee) = copy(
    existingPayee = LoadState.Loaded(payee),
    name = payee.name,
    memo = payee.memo.orEmpty(),
)

private fun PayeeSettingsUiState.toPayeeInput() = PayeeInput(
    name = name,
    memo = memo,
)
