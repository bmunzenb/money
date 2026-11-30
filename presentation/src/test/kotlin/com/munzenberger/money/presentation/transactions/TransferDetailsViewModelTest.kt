package com.munzenberger.money.presentation.transactions

import com.munzenberger.money.core.transaction.GetTransferEntryUseCase
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransactionStatusId
import com.munzenberger.money.data.api.transaction.TransferEntry
import com.munzenberger.money.presentation.MoneyRepositoryControllerFixture
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TransferDetailsViewModelTest {

    private val fixture = MoneyRepositoryControllerFixture()

    // The real use case, a thin read over the repository mock, so these tests cover how the form treats a missing or
    // unreadable transfer without restating the use case's mapping in a mock.
    private val getTransferEntry = GetTransferEntryUseCase()

    private val unreconciled = TransactionStatus(TransactionStatusId(1), TransactionStatusConstant.Unreconciled)
    private val cleared = TransactionStatus(TransactionStatusId(2), TransactionStatusConstant.Cleared)
    private val reconciled = TransactionStatus(TransactionStatusId(3), TransactionStatusConstant.Reconciled)

    private val existingTransfer = TransferEntry(
        transactionId = TransactionId(),
        accountId = AccountId(),
        amount = Money(-100),
        number = "1042",
        memo = "To savings",
        status = unreconciled,
        orderInTransaction = 0,
    )

    private fun viewModel() = TransferDetailsViewModel(
        Route.TransferDetails(existingTransfer.id),
        fixture.controller,
        getTransferEntry,
    )

    private fun repository(transfer: Flow<TransferEntry?> = flowOf(existingTransfer)) =
        mockk<MoneyRepository>(relaxUnitFun = true) {
            every { transferEntryById(existingTransfer.id) } returns transfer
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
    fun `the transfer is loading until a repository is connected`() {
        val viewModel = viewModel()

        assertEquals(LoadState.Loading, viewModel.state.value.existingTransfer)
        assertEquals("", viewModel.state.value.number)
    }

    @Test
    fun `the transfer is loaded with its number`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository())

        assertEquals(LoadState.Loaded(existingTransfer), viewModel.state.value.existingTransfer)
        assertEquals("1042", viewModel.state.value.number)
        assertEquals(Money(100).toString(asCurrency = false), viewModel.state.value.amountText)
        assertEquals("To savings", viewModel.state.value.memo)
    }

    @Test
    fun `a transfer without a memo has an empty memo once it's loaded`() = runTest {
        val viewModel = viewModel()
        viewModel.onMemoChange("Typed")

        fixture.connect(repository(transfer = flowOf(existingTransfer.copy(memo = null))))

        assertEquals("", viewModel.state.value.memo)
    }

    @Test
    fun `a transfer's amount is shown from the transfer's account, without an error`() = runTest {
        val viewModel = viewModel()
        viewModel.onAmountChange("lots")
        viewModel.onAmountFocusLost()

        fixture.connect(repository(transfer = flowOf(existingTransfer.copy(amount = Money(123450)))))

        assertEquals(Money(-123450).toString(asCurrency = false), viewModel.state.value.amountText)
        assertFalse(viewModel.state.value.isAmountError)
    }

    @Test
    fun `a transfer without a number has an empty number once it's loaded`() = runTest {
        val viewModel = viewModel()
        viewModel.onNumberChange("7")

        fixture.connect(repository(transfer = flowOf(existingTransfer.copy(number = null))))

        assertEquals("", viewModel.state.value.number)
    }

    @Test
    fun `the transfer is read only once`() = runTest {
        val transfer = MutableStateFlow<TransferEntry?>(existingTransfer)
        val viewModel = viewModel()
        fixture.connect(repository(transfer = transfer))

        transfer.value = existingTransfer.copy(number = "9999")

        assertEquals(LoadState.Loaded(existingTransfer), viewModel.state.value.existingTransfer)
        assertEquals("1042", viewModel.state.value.number)
    }

    @Test
    fun `the transfer is an error when it isn't found`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(transfer = flowOf(null)))

        assertEquals(LoadState.Error, viewModel.state.value.existingTransfer)
    }

    @Test
    fun `the transfer is an error when it can't be loaded`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(transfer = flow { error("query failed") }))

        assertEquals(LoadState.Error, viewModel.state.value.existingTransfer)
    }

    @Test
    fun `a transfer that can't be loaded keeps the number`() = runTest {
        val viewModel = viewModel()
        viewModel.onNumberChange("7")

        fixture.connect(repository(transfer = flowOf(null)))

        assertEquals("7", viewModel.state.value.number)
    }

    @Test
    fun `onNumberChange sets the number`() {
        val viewModel = viewModel()

        viewModel.onNumberChange("1043")

        assertEquals("1043", viewModel.state.value.number)
    }

    @Test
    fun `an unreconciled transfer isn't cleared or reconciled once it's loaded`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository())

        assertFalse(viewModel.state.value.isCleared)
        assertFalse(viewModel.state.value.isReconciled)
    }

    @Test
    fun `a cleared transfer is cleared once it's loaded`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(transfer = flowOf(existingTransfer.copy(status = cleared))))

        assertTrue(viewModel.state.value.isCleared)
        assertFalse(viewModel.state.value.isReconciled)
    }

    @Test
    fun `a reconciled transfer is reconciled, not cleared, once it's loaded`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(transfer = flowOf(existingTransfer.copy(status = reconciled))))

        assertFalse(viewModel.state.value.isCleared)
        assertTrue(viewModel.state.value.isReconciled)
    }

    @Test
    fun `a transfer isn't reconciled while it's loading`() {
        assertFalse(viewModel().state.value.isReconciled)
    }

    @Test
    fun `onClearedChange sets whether the transfer is cleared`() {
        val viewModel = viewModel()

        viewModel.onClearedChange(true)

        assertTrue(viewModel.state.value.isCleared)
    }

    @Test
    fun `onMemoChange sets the memo`() {
        val viewModel = viewModel()

        viewModel.onMemoChange("Monthly savings")

        assertEquals("Monthly savings", viewModel.state.value.memo)
    }

    @Test
    fun `onAmountChange sets the amount text`() {
        val viewModel = viewModel()

        viewModel.onAmountChange("12.5")

        assertEquals("12.5", viewModel.state.value.amountText)
    }

    @Test
    fun `onAmountChange doesn't show an error while typing`() {
        val viewModel = viewModel()

        viewModel.onAmountChange("lots")

        assertFalse(viewModel.state.value.isAmountError)
    }

    @Test
    fun `onAmountFocusLost reformats a valid amount`() {
        val viewModel = viewModel()
        viewModel.onAmountChange("1234.5")

        viewModel.onAmountFocusLost()

        assertEquals(Money(123450).toString(asCurrency = false), viewModel.state.value.amountText)
        assertFalse(viewModel.state.value.isAmountError)
    }

    @Test
    fun `onAmountFocusLost shows an error for an invalid amount and keeps the text`() {
        val viewModel = viewModel()
        viewModel.onAmountChange("lots")

        viewModel.onAmountFocusLost()

        assertEquals("lots", viewModel.state.value.amountText)
        assertTrue(viewModel.state.value.isAmountError)
    }

    @Test
    fun `onAmountFocusLost clears a blank amount without an error`() {
        val viewModel = viewModel()
        viewModel.onAmountChange("  ")

        viewModel.onAmountFocusLost()

        assertEquals("", viewModel.state.value.amountText)
        assertFalse(viewModel.state.value.isAmountError)
    }

    @Test
    fun `onAmountChange keeps an amount error while the text is still invalid`() {
        val viewModel = viewModel()
        viewModel.onAmountChange("lots")
        viewModel.onAmountFocusLost()

        viewModel.onAmountChange("lots of")

        assertTrue(viewModel.state.value.isAmountError)
    }

    @Test
    fun `onAmountChange clears an amount error once the text is valid`() {
        val viewModel = viewModel()
        viewModel.onAmountChange("lots")
        viewModel.onAmountFocusLost()

        viewModel.onAmountChange("12")

        assertFalse(viewModel.state.value.isAmountError)
    }
}
