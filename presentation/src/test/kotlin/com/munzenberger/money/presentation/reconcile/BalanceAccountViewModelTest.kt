package com.munzenberger.money.presentation.reconcile

import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import kotlin.test.Test
import kotlin.test.assertEquals

class BalanceAccountViewModelTest {

    private val navigator = Navigator()
    private val route = Route.BalanceAccount(AccountId())

    @Test
    fun `back pops the dialog's route`() {
        val register = Route.AccountRegister(route.accountId)
        navigator.navigate { add(register); add(route) }

        BalanceAccountViewModel(route, navigator).onBackClick()

        assertEquals(listOf(Route.Welcome, register), navigator.backStack.value)
    }
}
