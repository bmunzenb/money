package com.munzenberger.money.presentation.payees

import app.cash.turbine.test
import com.munzenberger.money.core.payee.GetPayeesUseCase
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeWithLastTransactionDate
import com.munzenberger.money.presentation.MoneyRepositoryControllerFixture
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class PayeeListViewModelTest {

    private val fixture = MoneyRepositoryControllerFixture()
    private val getPayees = mockk<GetPayeesUseCase>()
    private val navigator = Navigator()

    private fun payee(name: String, lastTransactionDate: LocalDate? = null) =
        PayeeWithLastTransactionDate(Payee(name = name), lastTransactionDate)

    private fun loaded(payees: List<PayeeWithLastTransactionDate>) = PayeeListUiState(payees = LoadState.Loaded(payees))

    private fun repositoryWithPayees(vararg payees: PayeeWithLastTransactionDate): MoneyRepository =
        mockk<MoneyRepository>().also { repository ->
            every { getPayees(repository) } returns flowOf(Result.success(payees.toList()))
        }

    private fun viewModel() = PayeeListViewModel(fixture.controller, getPayees, navigator)

    @Test
    fun `state emits nothing when there is no repository`() = runTest {
        viewModel().state.test {
            expectNoEvents()
        }

        verify(exactly = 0) { getPayees(any()) }
    }

    @Test
    fun `state emits the use case's payees for the connected repository`() = runTest {
        val payees = arrayOf(payee("Electric Company", LocalDate(2026, 3, 1)), payee("Grocery Store"))
        val viewModel = viewModel()

        viewModel.state.test {
            fixture.connect(repositoryWithPayees(*payees))

            assertEquals(loaded(payees.toList()), awaitItem())
        }
    }

    @Test
    fun `state reflects subsequent emissions from the use case`() = runTest {
        val groceryStore = payee("Grocery Store")
        val electricCompany = payee("Electric Company", LocalDate(2026, 3, 1))
        val payeesFlow = MutableStateFlow(listOf(groceryStore))
        val repository = mockk<MoneyRepository>()
        every { getPayees(repository) } returns payeesFlow.map { Result.success(it) }
        val viewModel = viewModel()

        viewModel.state.test {
            fixture.connect(repository)
            assertEquals(loaded(listOf(groceryStore)), awaitItem())

            payeesFlow.value = listOf(electricCompany, groceryStore)
            assertEquals(loaded(listOf(electricCompany, groceryStore)), awaitItem())
        }
    }

    @Test
    fun `state switches to the newly connected repository`() = runTest {
        val firstPayees = arrayOf(payee("Grocery Store"))
        val secondPayees = arrayOf(payee("Electric Company"))
        val viewModel = viewModel()

        viewModel.state.test {
            fixture.connect(repositoryWithPayees(*firstPayees))
            assertEquals(loaded(firstPayees.toList()), awaitItem())

            fixture.connect(repositoryWithPayees(*secondPayees))
            assertEquals(loaded(secondPayees.toList()), awaitItem())
        }
    }

    @Test
    fun `state emits error when the use case fails`() = runTest {
        val repository = mockk<MoneyRepository>()
        every { getPayees(repository) } returns flowOf(Result.failure(IllegalStateException("query failed")))
        val viewModel = viewModel()

        viewModel.state.test {
            fixture.connect(repository)

            assertEquals(PayeeListUiState(payees = LoadState.Error), awaitItem())
        }
    }

    @Test
    fun `state recovers from an error when a new repository is connected`() = runTest {
        val failingRepository = mockk<MoneyRepository>()
        every { getPayees(failingRepository) } returns flowOf(Result.failure(IllegalStateException("query failed")))
        val payees = arrayOf(payee("Grocery Store"))
        val viewModel = viewModel()

        viewModel.state.test {
            fixture.connect(failingRepository)
            assertEquals(PayeeListUiState(payees = LoadState.Error), awaitItem())

            fixture.connect(repositoryWithPayees(*payees))
            assertEquals(loaded(payees.toList()), awaitItem())
        }
    }

    @Test
    fun `onAddPayeeClick pushes the new payee route`() {
        navigator.navigate { clear(); add(Route.PayeeList) }

        viewModel().onAddPayeeClick()

        assertEquals(listOf(Route.PayeeList, Route.NewPayee), navigator.backStack.value)
    }

    @Test
    fun `onPayeeClick pushes the payee register route for the payee`() {
        navigator.navigate { clear(); add(Route.PayeeList) }
        val payee = Payee(name = "Grocery Store")

        viewModel().onPayeeClick(payee)

        assertEquals(listOf(Route.PayeeList, Route.PayeeRegister(payee.id)), navigator.backStack.value)
    }

    @Test
    fun `onPayeeSettingsClick pushes the payee settings route for the payee`() {
        navigator.navigate { clear(); add(Route.PayeeList) }
        val payee = Payee(name = "Grocery Store")

        viewModel().onPayeeSettingsClick(payee)

        assertEquals(listOf(Route.PayeeList, Route.PayeeSettings(payee.id)), navigator.backStack.value)
    }
}
