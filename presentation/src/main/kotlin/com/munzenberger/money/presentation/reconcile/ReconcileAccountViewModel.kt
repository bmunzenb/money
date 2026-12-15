package com.munzenberger.money.presentation.reconcile

import androidx.lifecycle.ViewModel
import com.munzenberger.money.presentation.navigation.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The reconciliation screen, shown at [route], for the statement with its [Route.ReconcileAccount.statementId]. It has
 * no content yet.
 */
class ReconcileAccountViewModel(
    @Suppress("unused") // Not read until the screen has content.
    private val route: Route.ReconcileAccount,
) : ViewModel() {

    private val _state = MutableStateFlow(ReconcileAccountUiState())
    val state: StateFlow<ReconcileAccountUiState> = _state.asStateFlow()
}
