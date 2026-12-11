package com.munzenberger.money.presentation.payees

import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import kotlin.test.Test
import kotlin.test.assertEquals

class PayeeSettingsViewModelTest {

    private val navigator = Navigator()

    private fun viewModel(route: Route.PayeeFormRoute = Route.NewPayee) = PayeeSettingsViewModel(route, navigator)

    @Test
    fun `onBackClick pops the payee form route from the back stack`() {
        navigator.navigate { clear(); add(Route.PayeeList); add(Route.NewPayee) }

        viewModel().onBackClick()

        assertEquals(listOf(Route.PayeeList), navigator.backStack.value)
    }

    @Test
    fun `onBackClick doesn't pop another screen after the user has left`() {
        navigator.navigate { clear(); add(Route.PayeeList) }

        viewModel().onBackClick()

        assertEquals(listOf(Route.PayeeList), navigator.backStack.value)
    }
}
