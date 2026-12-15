package com.munzenberger.money.presentation.reconcile

import com.munzenberger.money.core.account.GetAccountUseCase
import com.munzenberger.money.core.reconcile.CurrentStatement
import com.munzenberger.money.core.reconcile.GetCurrentStatementUseCase
import com.munzenberger.money.core.reconcile.StartReconciliationResult
import com.munzenberger.money.core.reconcile.StartReconciliationUseCase
import com.munzenberger.money.core.reconcile.StatementInput
import com.munzenberger.money.core.reconcile.StatementInputError
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.account.AccountClass
import com.munzenberger.money.data.api.account.AccountClassConstant
import com.munzenberger.money.data.api.account.AccountClassId
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.account.AccountType
import com.munzenberger.money.data.api.account.AccountTypeConstant
import com.munzenberger.money.data.api.account.AccountTypeId
import com.munzenberger.money.data.api.account.Statement
import com.munzenberger.money.data.api.account.StatementId
import com.munzenberger.money.presentation.MoneyRepositoryControllerFixture
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.SaveState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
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
    private val account = Account(
        name = "Checking",
        accountType = AccountType(
            id = AccountTypeId(2),
            accountClass = AccountClass(id = AccountClassId(1), value = AccountClassConstant.Asset),
            value = AccountTypeConstant.Checking,
        ),
    )

    private val creditCard = Account(
        id = account.id,
        name = "Credit Card",
        accountType = AccountType(
            id = AccountTypeId(5),
            accountClass = AccountClass(id = AccountClassId(2), value = AccountClassConstant.Liability),
            value = AccountTypeConstant.Credit,
        ),
    )

    private val route = Route.BalanceAccount(account.id)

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

    private val getAccount = mockk<GetAccountUseCase> {
        every { this@mockk(any(), any()) } returns flowOf(Result.success(account))
    }

    private val saved = Statement(
        id = statement.id!!,
        accountId = statement.accountId,
        closingDate = statement.closingDate,
        startingBalance = statement.startingBalance,
        endingBalance = statement.endingBalance!!,
    )

    private val startReconciliation = mockk<StartReconciliationUseCase> {
        coEvery { this@mockk(any(), any()) } returns StartReconciliationResult.Success(saved)
    }

    private val register = Route.AccountRegister(route.accountId)

    private fun viewModel() = BalanceAccountViewModel(
        route,
        fixture.controller,
        getAccount,
        getCurrentStatement,
        startReconciliation,
        navigator,
    )

    @Test
    fun `state has the account's current statement`() = runTest {
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        assertEquals(LoadState.Loaded(statement), viewModel.state.value.currentStatement)
        assertEquals(statement.closingDate, viewModel.state.value.closingDate)
        assertEquals(Money(10000).toString(asCurrency = false), viewModel.state.value.startingBalance)
        assertEquals(Money(12500).toString(asCurrency = false), viewModel.state.value.endingBalance)
        assertFalse(viewModel.state.value.showsBalanceOwed)
        coVerify { getCurrentStatement(repository, route.accountId) }
    }

    @Test
    fun `a liability's balances show as the amount owed`() = runTest {
        every { getAccount(any(), any()) } returns flowOf(Result.success(creditCard))
        val owed = statement.copy(startingBalance = Money(-10000), endingBalance = Money(-12500))
        coEvery { getCurrentStatement(any(), any()) } returns Result.success(owed)
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        val state = viewModel.state.value
        assertEquals(LoadState.Loaded(owed), state.currentStatement)
        assertTrue(state.showsBalanceOwed)
        assertEquals(Money(10000).toString(asCurrency = false), state.startingBalance)
        assertEquals(Money(12500).toString(asCurrency = false), state.endingBalance)
    }

    @Test
    fun `state is an error if the account can't be read`() = runTest {
        every { getAccount(any(), any()) } returns flowOf(Result.failure(EntityNotFoundException("No account")))
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        assertEquals(LoadState.Error, viewModel.state.value.currentStatement)
        assertEquals(null, viewModel.state.value.closingDate)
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

    @Test
    fun `continue passes the statement as entered to the use case`() = runTest {
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()
        viewModel.onClosingDateChange(LocalDate(2026, 12, 1))
        viewModel.onStartingBalanceChange("200")
        viewModel.onEndingBalanceChange("300")

        viewModel.onContinueClick()
        runCurrent()

        coVerify {
            startReconciliation(
                repository,
                StatementInput(
                    id = statement.id,
                    accountId = route.accountId,
                    closingDate = LocalDate(2026, 12, 1),
                    startingBalance = "200",
                    endingBalance = "300",
                    isAmountOwed = false,
                ),
            )
        }
    }

    @Test
    fun `continue enters a liability's balances as the amount owed`() = runTest {
        every { getAccount(any(), any()) } returns flowOf(Result.success(creditCard))
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        viewModel.onContinueClick()
        runCurrent()

        coVerify { startReconciliation(repository, match { it.isAmountOwed }) }
    }

    @Test
    fun `continue starts a new statement without an id`() = runTest {
        coEvery { getCurrentStatement(any(), any()) } returns Result.success(statement.copy(id = null))
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        viewModel.onContinueClick()
        runCurrent()

        coVerify { startReconciliation(repository, match { it.id == null }) }
    }

    @Test
    fun `continuing successfully replaces the dialog with the reconciliation screen`() = runTest {
        navigator.navigate { add(register); add(route) }
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        viewModel.onContinueClick()
        runCurrent()

        assertEquals(
            listOf(Route.Welcome, register, Route.ReconcileAccount(saved.id)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `a save that finishes after leaving the dialog doesn't navigate`() = runTest {
        val result = CompletableDeferred<StartReconciliationResult>()
        coEvery { startReconciliation(any(), any()) } coAnswers { result.await() }
        navigator.navigate { add(register); add(route) }
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        viewModel.onContinueClick()
        runCurrent()
        navigator.navigate { clear(); add(Route.AccountList) }
        result.complete(StartReconciliationResult.Success(saved))
        runCurrent()

        assertEquals(listOf(Route.AccountList), navigator.backStack.value)
    }

    @Test
    fun `continue is ignored until the statement loads`() = runTest {
        val viewModel = viewModel()
        runCurrent()

        assertFalse(viewModel.state.value.canContinue)
        viewModel.onContinueClick()
        runCurrent()

        coVerify(exactly = 0) { startReconciliation(any(), any()) }
    }

    @Test
    fun `the statement is saving until the use case returns`() = runTest {
        val result = CompletableDeferred<StartReconciliationResult>()
        coEvery { startReconciliation(any(), any()) } coAnswers { result.await() }
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        viewModel.onContinueClick()
        runCurrent()
        assertEquals(SaveState.Saving, viewModel.state.value.saveState)
        assertFalse(viewModel.state.value.canContinue)

        result.complete(StartReconciliationResult.Failure(IllegalStateException("write failed")))
        runCurrent()
        assertEquals(SaveState.Failed, viewModel.state.value.saveState)
    }

    @Test
    fun `continue is ignored while already saving`() = runTest {
        coEvery { startReconciliation(any(), any()) } coAnswers {
            CompletableDeferred<StartReconciliationResult>().await()
        }
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        viewModel.onContinueClick()
        viewModel.onContinueClick()
        runCurrent()

        coVerify(exactly = 1) { startReconciliation(any(), any()) }
    }

    @Test
    fun `back is ignored while saving`() = runTest {
        coEvery { startReconciliation(any(), any()) } coAnswers {
            CompletableDeferred<StartReconciliationResult>().await()
        }
        navigator.navigate { add(register); add(route) }
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        viewModel.onContinueClick()
        runCurrent()
        viewModel.onBackClick()

        assertEquals(listOf(Route.Welcome, register, route), navigator.backStack.value)
    }

    @Test
    fun `an invalid balance is shown as that field's error`() = runTest {
        coEvery { startReconciliation(any(), any()) } returns
            StartReconciliationResult.Invalid(setOf(StatementInputError.InvalidEndingBalance))
        navigator.navigate { add(register); add(route) }
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()

        viewModel.onContinueClick()
        runCurrent()

        val state = viewModel.state.value
        assertFalse(state.isStartingBalanceError)
        assertTrue(state.isEndingBalanceError)
        assertEquals(SaveState.Idle, state.saveState)
        assertEquals(listOf(Route.Welcome, register, route), navigator.backStack.value)
    }

    @Test
    fun `a failed save can be retried`() = runTest {
        coEvery { startReconciliation(any(), any()) } returns
            StartReconciliationResult.Failure(IllegalStateException("write failed"))
        fixture.connect(repository)
        val viewModel = viewModel()
        runCurrent()
        viewModel.onContinueClick()
        runCurrent()
        assertEquals(SaveState.Failed, viewModel.state.value.saveState)

        viewModel.onContinueClick()
        runCurrent()

        coVerify(exactly = 2) { startReconciliation(any(), any()) }
    }
}
