package com.munzenberger.money.presentation

import app.cash.turbine.test
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.database.RepositoryConnectionState
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {

    private val navigator = Navigator()
    private val fixture = MoneyRepositoryControllerFixture()
    private val controller = fixture.controller

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun repository(name: String = "Household") = mockk<MoneyRepository>(relaxUnitFun = true) {
        every { this@mockk.name } returns name
    }

    @Test
    fun `navigates to Welcome when there is no repository`() = runTest {
        AppViewModel(navigator, controller)

        assertEquals(listOf(Route.Welcome), navigator.backStack.value)
    }

    @Test
    fun `navigates to AccountList when a repository connects`() = runTest {
        AppViewModel(navigator, controller)

        fixture.connect(repository())

        assertEquals(listOf(Route.AccountList), navigator.backStack.value)
    }

    @Test
    fun `navigates to Welcome when the repository disconnects`() = runTest {
        AppViewModel(navigator, controller)

        fixture.connect(repository())
        controller.close()

        assertEquals(listOf(Route.Welcome), navigator.backStack.value)
    }

    @Test
    fun `navigates to AccountList when another repository replaces the open one`() = runTest {
        // Goes straight from one repository to the other, as a collector that misses Connecting sees it.
        val connectionState = MutableStateFlow<RepositoryConnectionState>(
            RepositoryConnectionState.Connected(repository("First")),
        )
        val controller = mockk<MoneyRepositoryController> {
            every { this@mockk.connectionState } returns connectionState
        }
        AppViewModel(navigator, controller)
        navigator.navigate { add(Route.AccountSettings(AccountId())) }

        connectionState.value = RepositoryConnectionState.Connected(repository("Second"))

        assertEquals(listOf(Route.AccountList), navigator.backStack.value)
    }

    @Test
    fun `state reports no repository connected initially`() = runTest {
        val viewModel = AppViewModel(navigator, controller)

        viewModel.state.test {
            assertEquals(AppUiState(isRepositoryConnected = false, repositoryName = null), awaitItem())
        }
    }

    @Test
    fun `state reports the repository and its name once one connects`() = runTest {
        val viewModel = AppViewModel(navigator, controller)

        viewModel.state.test {
            assertEquals(AppUiState(isRepositoryConnected = false), awaitItem())

            fixture.connect(repository("Household"))

            assertEquals(AppUiState(isRepositoryConnected = true, repositoryName = "Household"), awaitItem())
        }
    }

    @Test
    fun `state reports no repository or name while one is connecting`() = runTest {
        val connectionState = MutableStateFlow<RepositoryConnectionState>(RepositoryConnectionState.Connecting)
        val controller = mockk<MoneyRepositoryController> {
            every { this@mockk.connectionState } returns connectionState
        }
        val viewModel = AppViewModel(navigator, controller)

        viewModel.state.test {
            assertEquals(AppUiState(isRepositoryConnected = false, repositoryName = null), awaitItem())
        }
    }

    @Test
    fun `state reports no repository connected again once it disconnects`() = runTest {
        val viewModel = AppViewModel(navigator, controller)

        viewModel.state.test {
            awaitItem()

            fixture.connect(repository())
            awaitItem()

            controller.close()

            assertEquals(AppUiState(isRepositoryConnected = false, repositoryName = null), awaitItem())
        }
    }

    @Test
    fun `state reports the new name when another repository replaces the open one`() = runTest {
        val connectionState = MutableStateFlow<RepositoryConnectionState>(
            RepositoryConnectionState.Connected(repository("First")),
        )
        val controller = mockk<MoneyRepositoryController> {
            every { this@mockk.connectionState } returns connectionState
        }
        val viewModel = AppViewModel(navigator, controller)

        viewModel.state.test {
            assertEquals(AppUiState(isRepositoryConnected = true, repositoryName = "First"), awaitItem())

            connectionState.value = RepositoryConnectionState.Connected(repository("Second"))

            assertEquals(AppUiState(isRepositoryConnected = true, repositoryName = "Second"), awaitItem())
        }
    }
}
