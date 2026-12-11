package com.munzenberger.money.presentation.payees

import com.munzenberger.money.core.payee.GetPayeeUseCase
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.presentation.MoneyRepositoryControllerFixture
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PayeeSettingsViewModelTest {

    private val navigator = Navigator()
    private val fixture = MoneyRepositoryControllerFixture()

    // The real use case, a thin read over the repository mock's payeeById, so these tests cover how the form treats
    // a missing or unreadable payee without restating the use case's mapping in a mock.
    private val getPayee = GetPayeeUseCase()

    private fun viewModel(route: Route.PayeeFormRoute = Route.NewPayee) =
        PayeeSettingsViewModel(route, fixture.controller, navigator, getPayee)

    private val existingPayee = Payee(name = "Grocery Store", memo = "Weekly shopping.")

    private fun repository(payees: Flow<List<Payee>> = flowOf(emptyList())) = mockk<MoneyRepository> {
        val payeeId = slot<PayeeId>()
        every { payeeById(capture(payeeId)) } answers {
            val id = payeeId.captured
            payees.map { list -> list.firstOrNull { it.id == id } }
        }
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a new payee isn't editing an existing one`() {
        val viewModel = viewModel(Route.NewPayee)

        assertNull(viewModel.state.value.existingPayee)
        assertFalse(viewModel.state.value.isEditing)
        assertTrue(viewModel.state.value.isFormReady)
    }

    @Test
    fun `an existing payee is loading until a repository is connected`() {
        val viewModel = viewModel(Route.PayeeSettings(existingPayee.id))

        assertEquals(LoadState.Loading, viewModel.state.value.existingPayee)
        assertTrue(viewModel.state.value.isEditing)
        assertFalse(viewModel.state.value.isFormReady)
    }

    @Test
    fun `an existing payee fills in the form`() = runTest {
        val viewModel = viewModel(Route.PayeeSettings(existingPayee.id))

        fixture.connect(repository(payees = flowOf(listOf(existingPayee))))

        val state = viewModel.state.value
        assertEquals(LoadState.Loaded(existingPayee), state.existingPayee)
        assertTrue(state.isFormReady)
        assertEquals("Grocery Store", state.name)
        assertEquals("Weekly shopping.", state.memo)
    }

    @Test
    fun `an existing payee without a memo fills in blank comments`() = runTest {
        val payee = Payee(name = "Utility")
        val viewModel = viewModel(Route.PayeeSettings(payee.id))

        fixture.connect(repository(payees = flowOf(listOf(payee))))

        assertEquals("", viewModel.state.value.memo)
    }

    @Test
    fun `an existing payee is an error when it isn't found`() = runTest {
        val viewModel = viewModel(Route.PayeeSettings(PayeeId()))

        fixture.connect(repository(payees = flowOf(listOf(existingPayee))))

        assertEquals(LoadState.Error, viewModel.state.value.existingPayee)
        assertFalse(viewModel.state.value.isFormReady)
    }

    @Test
    fun `an existing payee is an error when it can't be loaded`() = runTest {
        val viewModel = viewModel(Route.PayeeSettings(existingPayee.id))

        fixture.connect(repository(payees = flow { error("query failed") }))

        assertEquals(LoadState.Error, viewModel.state.value.existingPayee)
    }

    @Test
    fun `later changes to an existing payee don't overwrite the form`() = runTest {
        val payees = MutableStateFlow(listOf(existingPayee))
        val viewModel = viewModel(Route.PayeeSettings(existingPayee.id))
        fixture.connect(repository(payees = payees))
        viewModel.onNameChange("Supermarket")

        payees.value = listOf(existingPayee.copy(name = "Renamed elsewhere"))

        assertEquals("Supermarket", viewModel.state.value.name)
    }

    @Test
    fun `the name starts blank`() {
        assertEquals("", viewModel().state.value.name)
    }

    @Test
    fun `onNameChange updates the name`() {
        val viewModel = viewModel()

        viewModel.onNameChange("Grocery Store")

        assertEquals("Grocery Store", viewModel.state.value.name)
    }

    @Test
    fun `the memo starts blank`() {
        assertEquals("", viewModel().state.value.memo)
    }

    @Test
    fun `onMemoChange updates the memo`() {
        val viewModel = viewModel()

        viewModel.onMemoChange("Weekly groceries")

        assertEquals("Weekly groceries", viewModel.state.value.memo)
    }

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
