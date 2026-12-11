package com.munzenberger.money.presentation.payees

import com.munzenberger.money.core.payee.CreatePayeeUseCase
import com.munzenberger.money.core.payee.GetPayeeUseCase
import com.munzenberger.money.core.payee.PayeeInput
import com.munzenberger.money.core.payee.PayeeInputError
import com.munzenberger.money.core.payee.SavePayeeResult
import com.munzenberger.money.core.payee.UpdatePayeeUseCase
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.presentation.MoneyRepositoryControllerFixture
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.SaveState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CompletableDeferred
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
    private val createPayee = mockk<CreatePayeeUseCase>()
    private val updatePayee = mockk<UpdatePayeeUseCase>()

    // The real use case, a thin read over the repository mock's payeeById, so these tests cover how the form treats
    // a missing or unreadable payee without restating the use case's mapping in a mock.
    private val getPayee = GetPayeeUseCase()

    private fun viewModel(route: Route.PayeeFormRoute = Route.NewPayee) =
        PayeeSettingsViewModel(route, fixture.controller, navigator, createPayee, updatePayee, getPayee)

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

    @Test
    fun `onBackClick is ignored while saving`() = runTest {
        coEvery { createPayee(any(), any()) } coAnswers { CompletableDeferred<SavePayeeResult>().await() }
        fixture.connect(repository())
        navigator.navigate { clear(); add(Route.PayeeList); add(Route.NewPayee) }
        val viewModel = viewModel()
        viewModel.onSaveClick()

        viewModel.onBackClick()

        assertEquals(listOf(Route.PayeeList, Route.NewPayee), navigator.backStack.value)
    }

    @Test
    fun `onSaveClick passes the form's values to the use case`() = runTest {
        coEvery { createPayee(any(), any()) } returns SavePayeeResult.Invalid(emptySet())
        fixture.connect(repository())
        val viewModel = viewModel()
        viewModel.onNameChange("Grocery Store")
        viewModel.onMemoChange("Weekly shopping.")

        viewModel.onSaveClick()

        coVerify { createPayee(any(), PayeeInput(name = "Grocery Store", memo = "Weekly shopping.")) }
    }

    @Test
    fun `onSaveClick saves to the open repository`() = runTest {
        coEvery { createPayee(any(), any()) } returns SavePayeeResult.Invalid(emptySet())
        val repository = repository()
        fixture.connect(repository)
        val viewModel = viewModel()

        viewModel.onSaveClick()

        coVerify { createPayee(repository, any()) }
    }

    @Test
    fun `saving fails without an open repository`() = runTest {
        fixture.connect(repository())
        val viewModel = viewModel()
        fixture.controller.close()

        viewModel.onSaveClick()

        assertEquals(SaveState.Failed, viewModel.state.value.saveState)
        coVerify(exactly = 0) { createPayee(any(), any()) }
    }

    @Test
    fun `a blank name is marked as an error when saving`() = runTest {
        coEvery { createPayee(any(), any()) } returns SavePayeeResult.Invalid(setOf(PayeeInputError.BlankName))
        fixture.connect(repository())
        val viewModel = viewModel()

        viewModel.onSaveClick()

        assertTrue(viewModel.state.value.isNameError)
        assertEquals(SaveState.Idle, viewModel.state.value.saveState)
    }

    @Test
    fun `entering a name clears the name error`() = runTest {
        coEvery { createPayee(any(), any()) } returns SavePayeeResult.Invalid(setOf(PayeeInputError.BlankName))
        fixture.connect(repository())
        val viewModel = viewModel()
        viewModel.onSaveClick()

        viewModel.onNameChange(" ")
        assertTrue(viewModel.state.value.isNameError)

        viewModel.onNameChange("Grocery Store")
        assertFalse(viewModel.state.value.isNameError)
    }

    @Test
    fun `the form is saving until the use case returns`() = runTest {
        val result = CompletableDeferred<SavePayeeResult>()
        coEvery { createPayee(any(), any()) } coAnswers { result.await() }
        fixture.connect(repository())
        val viewModel = viewModel()

        viewModel.onSaveClick()
        assertEquals(SaveState.Saving, viewModel.state.value.saveState)

        result.complete(SavePayeeResult.Failure(IllegalStateException("write failed")))
        assertEquals(SaveState.Failed, viewModel.state.value.saveState)
    }

    @Test
    fun `onSaveClick is ignored while already saving`() = runTest {
        coEvery { createPayee(any(), any()) } coAnswers { CompletableDeferred<SavePayeeResult>().await() }
        fixture.connect(repository())
        val viewModel = viewModel()

        viewModel.onSaveClick()
        viewModel.onSaveClick()

        coVerify(exactly = 1) { createPayee(any(), any()) }
    }

    @Test
    fun `saving successfully pops the new payee route from the back stack`() = runTest {
        coEvery { createPayee(any(), any()) } returns SavePayeeResult.Success(existingPayee)
        navigator.navigate { clear(); add(Route.PayeeList); add(Route.NewPayee) }
        fixture.connect(repository())
        val viewModel = viewModel()

        viewModel.onSaveClick()

        assertEquals(listOf(Route.PayeeList), navigator.backStack.value)
    }

    @Test
    fun `a save that finishes after leaving the screen doesn't pop another screen`() = runTest {
        val result = CompletableDeferred<SavePayeeResult>()
        coEvery { createPayee(any(), any()) } coAnswers { result.await() }
        navigator.navigate { clear(); add(Route.PayeeList); add(Route.NewPayee) }
        fixture.connect(repository())
        val viewModel = viewModel()

        viewModel.onSaveClick()
        navigator.navigate { clear(); add(Route.AccountList) }
        result.complete(SavePayeeResult.Success(existingPayee))

        assertEquals(listOf(Route.AccountList), navigator.backStack.value)
    }

    @Test
    fun `a failed save can be retried`() = runTest {
        coEvery { createPayee(any(), any()) } returns SavePayeeResult.Failure(IllegalStateException("write failed"))
        fixture.connect(repository())
        val viewModel = viewModel()
        viewModel.onSaveClick()
        assertEquals(SaveState.Failed, viewModel.state.value.saveState)

        viewModel.onSaveClick()

        coVerify(exactly = 2) { createPayee(any(), any()) }
    }

    @Test
    fun `onSaveClick is ignored until an existing payee is loaded`() {
        val viewModel = viewModel(Route.PayeeSettings(existingPayee.id))

        viewModel.onSaveClick()

        assertEquals(SaveState.Idle, viewModel.state.value.saveState)
        coVerify(exactly = 0) { updatePayee(any(), any(), any()) }
    }

    @Test
    fun `saving an existing payee updates it with the form's values`() = runTest {
        coEvery { updatePayee(any(), any(), any()) } returns SavePayeeResult.Success(existingPayee)
        navigator.navigate { clear(); add(Route.PayeeList); add(Route.PayeeSettings(existingPayee.id)) }
        val viewModel = viewModel(Route.PayeeSettings(existingPayee.id))
        fixture.connect(repository(payees = flowOf(listOf(existingPayee))))
        viewModel.onNameChange("Supermarket")

        viewModel.onSaveClick()

        coVerify {
            updatePayee(any(), existingPayee.id, PayeeInput(name = "Supermarket", memo = "Weekly shopping."))
        }
        coVerify(exactly = 0) { createPayee(any(), any()) }
        assertEquals(listOf(Route.PayeeList), navigator.backStack.value)
    }
}
