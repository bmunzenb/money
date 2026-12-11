package com.munzenberger.money.presentation.payees

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.munzenberger.money.core.payee.GetPayeeUseCase
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.flow
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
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
    // This screen's route, so going back only pops this screen, even after the user has left it.
    private val route: Route.PayeeFormRoute,
    private val repositoryController: MoneyRepositoryController,
    private val navigator: Navigator,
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
        _state.update { it.copy(name = name) }
    }

    fun onMemoChange(memo: String) {
        _state.update { it.copy(memo = memo) }
    }

    fun onBackClick() {
        navigator.back(from = route)
    }
}

private fun PayeeSettingsUiState.filledInFrom(payee: Payee) = copy(
    existingPayee = LoadState.Loaded(payee),
    name = payee.name,
    memo = payee.memo.orEmpty(),
)
