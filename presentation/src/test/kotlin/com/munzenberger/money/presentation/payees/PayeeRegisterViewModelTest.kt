package com.munzenberger.money.presentation.payees

import app.cash.turbine.test
import com.munzenberger.money.core.payee.GetPayeeUseCase
import com.munzenberger.money.core.register.GetPayeeRegisterUseCase
import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.register.PayeeRegisterEntry
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.presentation.MoneyRepositoryControllerFixture
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PayeeRegisterViewModelTest {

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

    // Emits nothing unless a test stubs it, so the payee stays loading.
    private val getPayee = mockk<GetPayeeUseCase> {
        every { this@mockk(any(), any()) } returns emptyFlow()
    }

    // Emits nothing unless a test stubs it, so the register stays loading.
    private val getPayeeRegister = mockk<GetPayeeRegisterUseCase> {
        every { this@mockk(any(), any()) } returns emptyFlow()
    }
    private val navigator = Navigator()

    private val payee = Payee(name = "Grocery Store")

    private val groceries = registerEntry(Money(-25))
    private val refund = registerEntry(Money(5))

    private suspend fun viewModel(connect: Boolean = true): PayeeRegisterViewModel {
        if (connect) fixture.connect(repository)
        return PayeeRegisterViewModel(
            Route.PayeeRegister(payee.id),
            fixture.controller,
            getPayee,
            getPayeeRegister,
            navigator,
        )
    }

    @Test
    fun `state stays loading while no repository is open`() = runTest {
        viewModel(connect = false).state.test {
            assertEquals(PayeeRegisterUiState(), awaitItem())
            runCurrent()
            expectNoEvents()
        }

        verify(exactly = 0) { getPayee(any(), any()) }
        verify(exactly = 0) { getPayeeRegister(any(), any()) }
    }

    @Test
    fun `state loads the route's payee's register`() = runTest {
        every { getPayeeRegister(repository, payee.id) } returns flowOf(Result.success(listOf(groceries, refund)))

        viewModel().state.test {
            assertEquals(PayeeRegisterUiState(), awaitItem())
            assertEquals(PayeeRegisterUiState(register = LoadState.Loaded(listOf(groceries, refund))), awaitItem())
        }
    }

    @Test
    fun `state follows changes to the payee's register`() = runTest {
        val results = MutableStateFlow(Result.success(listOf(groceries)))
        every { getPayeeRegister(repository, payee.id) } returns results

        viewModel().state.test {
            runCurrent()
            expectMostRecentItem()

            results.value = Result.success(listOf(groceries, refund))

            assertEquals(PayeeRegisterUiState(register = LoadState.Loaded(listOf(groceries, refund))), awaitItem())
        }
    }

    @Test
    fun `state's register is an error when it can't be read`() = runTest {
        every { getPayeeRegister(repository, payee.id) } returns
            flowOf(Result.failure(IllegalStateException("Read failed")))

        viewModel().state.test {
            runCurrent()
            assertEquals(PayeeRegisterUiState(register = LoadState.Error), expectMostRecentItem())
        }
    }

    @Test
    fun `state's total follows changes to the register`() = runTest {
        val results = MutableStateFlow(Result.success(listOf(groceries)))
        every { getPayeeRegister(repository, payee.id) } returns results

        viewModel().state.test {
            runCurrent()
            assertEquals(LoadState.Loaded(Money(-25)), expectMostRecentItem().total)

            results.value = Result.success(listOf(groceries, refund))

            assertEquals(LoadState.Loaded(Money(-20)), awaitItem().total)
        }
    }

    @Test
    fun `state loads both the payee and its register`() = runTest {
        every { getPayee(repository, payee.id) } returns flowOf(Result.success(payee))
        every { getPayeeRegister(repository, payee.id) } returns flowOf(Result.success(listOf(groceries)))

        viewModel().state.test {
            runCurrent()
            assertEquals(
                PayeeRegisterUiState(payee = LoadState.Loaded(payee), register = LoadState.Loaded(listOf(groceries))),
                expectMostRecentItem(),
            )
        }
    }

    @Test
    fun `state loads the route's payee`() = runTest {
        every { getPayee(repository, payee.id) } returns flowOf(Result.success(payee))

        viewModel().state.test {
            assertEquals(PayeeRegisterUiState(), awaitItem())
            assertEquals(PayeeRegisterUiState(payee = LoadState.Loaded(payee)), awaitItem())
        }
    }

    @Test
    fun `state follows changes to the payee`() = runTest {
        val results = MutableStateFlow(Result.success(payee))
        every { getPayee(repository, payee.id) } returns results

        viewModel().state.test {
            runCurrent()
            expectMostRecentItem()

            val renamed = payee.copy(name = "Supermarket")
            results.value = Result.success(renamed)

            assertEquals(PayeeRegisterUiState(payee = LoadState.Loaded(renamed)), awaitItem())
        }
    }

    @Test
    fun `state is an error when there's no such payee`() = runTest {
        every { getPayee(repository, payee.id) } returns flowOf(Result.failure(EntityNotFoundException("No payee")))

        viewModel().state.test {
            runCurrent()
            assertEquals(PayeeRegisterUiState(payee = LoadState.Error), expectMostRecentItem())
        }
    }

    @Test
    fun `state is an error when the payee is removed`() = runTest {
        val results = MutableStateFlow(Result.success(payee))
        every { getPayee(repository, payee.id) } returns results

        viewModel().state.test {
            runCurrent()
            expectMostRecentItem()

            results.value = Result.failure(EntityNotFoundException("No payee"))

            assertEquals(PayeeRegisterUiState(payee = LoadState.Error), awaitItem())
        }
    }

    @Test
    fun `onPayeeSettingsClick pushes the payee settings route for the route's payee`() = runTest {
        every { getPayee(repository, payee.id) } returns flowOf(Result.success(payee))
        navigator.navigate { clear(); add(Route.PayeeRegister(payee.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertTrue(expectMostRecentItem().canOpenPayeeSettings)

            viewModel.onPayeeSettingsClick()
        }

        assertEquals(listOf(Route.PayeeRegister(payee.id), Route.PayeeSettings(payee.id)), navigator.backStack.value)
    }

    @Test
    fun `onPayeeSettingsClick does nothing while the payee loads`() = runTest {
        navigator.navigate { clear(); add(Route.PayeeRegister(payee.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertFalse(expectMostRecentItem().canOpenPayeeSettings)

            viewModel.onPayeeSettingsClick()
        }

        assertEquals(listOf(Route.PayeeRegister(payee.id)), navigator.backStack.value)
    }

    @Test
    fun `onPayeeSettingsClick does nothing when the payee can't be loaded`() = runTest {
        every { getPayee(repository, payee.id) } returns flowOf(Result.failure(EntityNotFoundException("No payee")))
        navigator.navigate { clear(); add(Route.PayeeRegister(payee.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertFalse(expectMostRecentItem().canOpenPayeeSettings)

            viewModel.onPayeeSettingsClick()
        }

        assertEquals(listOf(Route.PayeeRegister(payee.id)), navigator.backStack.value)
    }

    @Test
    fun `onTransactionClick pushes the transaction details route for the transaction`() = runTest {
        navigator.navigate { clear(); add(Route.PayeeRegister(payee.id)) }

        viewModel().onTransactionClick(groceries.transactionId)

        assertEquals(
            listOf(Route.PayeeRegister(payee.id), Route.TransactionDetails(groceries.transactionId)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onAccountClick pushes the account register route for the account`() = runTest {
        navigator.navigate { clear(); add(Route.PayeeRegister(payee.id)) }
        val accountId = AccountId()

        viewModel().onAccountClick(accountId)

        assertEquals(
            listOf(Route.PayeeRegister(payee.id), Route.AccountRegister(accountId)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onCategoryClick pushes the category register route for the category`() = runTest {
        navigator.navigate { clear(); add(Route.PayeeRegister(payee.id)) }
        val categoryId = CategoryId()

        viewModel().onCategoryClick(categoryId)

        assertEquals(
            listOf(Route.PayeeRegister(payee.id), Route.CategoryRegister(categoryId)),
            navigator.backStack.value,
        )
    }

    private fun registerEntry(amount: Money) = PayeeRegisterEntry(
        transactionId = TransactionId(),
        accountId = AccountId(),
        accountName = "Checking",
        date = LocalDate(2026, 5, 1),
        payeeId = payee.id,
        payeeName = payee.name,
        amount = amount,
        entries = emptyList(),
    )
}
