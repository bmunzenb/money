package com.munzenberger.money.presentation.reconcile

import com.munzenberger.money.core.reconcile.CurrentStatement
import com.munzenberger.money.core.reconcile.GetCurrentStatementUseCase
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.account.StatementId
import com.munzenberger.money.presentation.MoneyRepositoryControllerFixture
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class BalanceAccountViewModelTest {

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val fixture = MoneyRepositoryControllerFixture()
    private val repository = mockk<MoneyRepository>(relaxUnitFun = true)
    private val navigator = Navigator()
    private val route = Route.BalanceAccount(AccountId())

    private val statement = CurrentStatement(
        id = StatementId(),
        accountId = route.accountId,
        closingDate = LocalDate(2026, 11, 30),
        startingBalance = Money(10000),
        endingBalance = Money(12500),
    )

    private val getCurrentStatement = mockk<GetCurrentStatementUseCase> {
        coEvery { this@mockk(any(), any()) } returns Result.success(statement)
    }

    private fun viewModel() = BalanceAccountViewModel(route, fixture.controller, getCurrentStatement, navigator)

    @Test
    fun `state has the account's current statement`() = runTest {
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        assertEquals(LoadState.Loaded(statement), viewModel.state.value.currentStatement)
        assertEquals(statement.closingDate, viewModel.state.value.closingDate)
        assertEquals(Money(10000).toString(asCurrency = false), viewModel.state.value.startingBalance)
        assertEquals(Money(12500).toString(asCurrency = false), viewModel.state.value.endingBalance)
        coVerify { getCurrentStatement(repository, route.accountId) }
    }

    @Test
    fun `a new statement has no id or ending balance`() = runTest {
        val new = statement.copy(id = null, endingBalance = null)
        coEvery { getCurrentStatement(any(), any()) } returns Result.success(new)
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        assertEquals(LoadState.Loaded(new), viewModel.state.value.currentStatement)
        assertEquals("", viewModel.state.value.endingBalance)
    }

    @Test
    fun `state stays loading until a repository opens`() = runTest {
        val viewModel = viewModel()
        runCurrent()

        assertEquals(LoadState.Loading, viewModel.state.value.currentStatement)
        assertEquals(null, viewModel.state.value.closingDate)

        fixture.connect(repository)
        runCurrent()

        assertEquals(LoadState.Loaded(statement), viewModel.state.value.currentStatement)
    }

    @Test
    fun `state is an error if the statement can't be read`() = runTest {
        coEvery { getCurrentStatement(any(), any()) } returns Result.failure(IOException("Can't read"))
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        assertEquals(LoadState.Error, viewModel.state.value.currentStatement)
        assertEquals(null, viewModel.state.value.closingDate)
    }

    @Test
    fun `changing the closing date leaves the current statement as it was read`() = runTest {
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        viewModel.onClosingDateChange(LocalDate(2026, 12, 15))

        assertEquals(LocalDate(2026, 12, 15), viewModel.state.value.closingDate)
        assertEquals(LoadState.Loaded(statement), viewModel.state.value.currentStatement)
    }

    @Test
    fun `changing a balance leaves the current statement as it was read`() = runTest {
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        viewModel.onStartingBalanceChange("200")
        viewModel.onEndingBalanceChange("300")

        assertEquals("200", viewModel.state.value.startingBalance)
        assertEquals("300", viewModel.state.value.endingBalance)
        assertEquals(LoadState.Loaded(statement), viewModel.state.value.currentStatement)
    }

    @Test
    fun `leaving a balance field reformats a valid amount`() = runTest {
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        viewModel.onStartingBalanceChange("200")
        viewModel.onStartingBalanceFocusLost()
        viewModel.onEndingBalanceChange("300")
        viewModel.onEndingBalanceFocusLost()

        val state = viewModel.state.value
        assertEquals(Money(20000).toString(asCurrency = false), state.startingBalance)
        assertEquals(Money(30000).toString(asCurrency = false), state.endingBalance)
        assertFalse(state.isStartingBalanceError)
        assertFalse(state.isEndingBalanceError)
    }

    @Test
    fun `leaving a balance field shows an invalid amount as an error`() = runTest {
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        viewModel.onStartingBalanceChange("abc")
        viewModel.onEndingBalanceChange("xyz")
        assertFalse(viewModel.state.value.isStartingBalanceError, "no error while typing")
        assertFalse(viewModel.state.value.isEndingBalanceError, "no error while typing")

        viewModel.onStartingBalanceFocusLost()
        viewModel.onEndingBalanceFocusLost()

        assertEquals("abc", viewModel.state.value.startingBalance)
        assertEquals("xyz", viewModel.state.value.endingBalance)
        assertTrue(viewModel.state.value.isStartingBalanceError)
        assertTrue(viewModel.state.value.isEndingBalanceError)
    }

    @Test
    fun `a balance's error clears once its amount is valid`() = runTest {
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()
        viewModel.onStartingBalanceChange("abc")
        viewModel.onStartingBalanceFocusLost()
        viewModel.onEndingBalanceChange("xyz")
        viewModel.onEndingBalanceFocusLost()

        viewModel.onStartingBalanceChange("200")
        viewModel.onEndingBalanceChange("")

        assertFalse(viewModel.state.value.isStartingBalanceError)
        assertFalse(viewModel.state.value.isEndingBalanceError)
    }

    @Test
    fun `leaving a blank balance field isn't an error`() = runTest {
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        viewModel.onEndingBalanceChange("  ")
        viewModel.onEndingBalanceFocusLost()

        assertEquals("", viewModel.state.value.endingBalance)
        assertFalse(viewModel.state.value.isEndingBalanceError)
    }

    @Test
    fun `back pops the dialog's route`() {
        val register = Route.AccountRegister(route.accountId)
        navigator.navigate { add(register); add(route) }

        viewModel().onBackClick()

        assertEquals(listOf(Route.Welcome, register), navigator.backStack.value)
    }
}
