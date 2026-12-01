package com.munzenberger.money.presentation.transactions

import com.munzenberger.money.core.transaction.GetTransferEntryUseCase
import com.munzenberger.money.core.transaction.TransactionType
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.account.AccountClass
import com.munzenberger.money.data.api.account.AccountClassConstant
import com.munzenberger.money.data.api.account.AccountClassId
import com.munzenberger.money.data.api.account.AccountType
import com.munzenberger.money.data.api.account.AccountTypeConstant
import com.munzenberger.money.data.api.account.AccountTypeId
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
import kotlinx.coroutines.flow.MutableSharedFlow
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
import kotlin.test.assertNull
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

    private val checking = AccountType(
        id = AccountTypeId(2),
        accountClass = AccountClass(id = AccountClassId(1), value = AccountClassConstant.Asset),
        value = AccountTypeConstant.Checking,
    )

    private val everyday = Account(name = "everyday", accountType = checking)
    private val savings = Account(name = "Savings", accountType = checking)

    private val existingTransfer = TransferEntry(
        transactionId = TransactionId(),
        accountId = savings.id,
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

    private fun repository(
        transfer: Flow<TransferEntry?> = flowOf(existingTransfer),
        accounts: Flow<List<Account>> = flowOf(listOf(everyday, savings)),
    ) = mockk<MoneyRepository>(relaxUnitFun = true) {
        every { transferEntryById(existingTransfer.id) } returns transfer
        every { this@mockk.accounts } returns accounts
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
    fun `a transfer is a decrease while it's loading`() {
        assertEquals(TransactionType.Decrease, viewModel().state.value.type)
    }

    @Test
    fun `a transfer into the transfer's account is an increase by its amount`() = runTest {
        val viewModel = viewModel()

        // The transaction's account goes down by 1.00, so the transfer's account goes up by it.
        fixture.connect(repository(transfer = flowOf(existingTransfer.copy(amount = Money(-100)))))

        assertEquals(TransactionType.Increase, viewModel.state.value.type)
        assertEquals(Money(100).toString(asCurrency = false), viewModel.state.value.amountText)
    }

    @Test
    fun `a transfer out of the transfer's account is a decrease by its amount, without an error`() = runTest {
        val viewModel = viewModel()
        viewModel.onAmountChange("lots")
        viewModel.onAmountFocusLost()

        // The transaction's account goes up by 1,234.50, so the transfer's account goes down by it.
        fixture.connect(repository(transfer = flowOf(existingTransfer.copy(amount = Money(123450)))))

        assertEquals(TransactionType.Decrease, viewModel.state.value.type)
        assertEquals(Money(123450).toString(asCurrency = false), viewModel.state.value.amountText)
        assertFalse(viewModel.state.value.isAmountError)
    }

    @Test
    fun `a zero transfer is an increase`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(transfer = flowOf(existingTransfer.copy(amount = Money(0)))))

        assertEquals(TransactionType.Increase, viewModel.state.value.type)
        assertEquals(Money(0).toString(asCurrency = false), viewModel.state.value.amountText)
    }

    @Test
    fun `onTypeChange sets the type and keeps the amount`() {
        val viewModel = viewModel()
        viewModel.onAmountChange("12.50")

        viewModel.onTypeChange(TransactionType.Increase)

        assertEquals(TransactionType.Increase, viewModel.state.value.type)
        assertEquals("12.50", viewModel.state.value.amountText)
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

    @Test
    fun `accounts are loading until a repository is connected`() {
        val viewModel = viewModel()

        assertEquals(LoadState.Loading, viewModel.state.value.accounts)
        assertNull(viewModel.state.value.account)
    }

    @Test
    fun `accounts are loaded sorted by name`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository())

        assertEquals(LoadState.Loaded(listOf(everyday, savings)), viewModel.state.value.accounts)
    }

    @Test
    fun `accounts are reloaded when they change`() = runTest {
        val accounts = MutableStateFlow(listOf(savings))
        val viewModel = viewModel()
        fixture.connect(repository(accounts = accounts))

        accounts.value = listOf(savings, everyday)

        assertEquals(LoadState.Loaded(listOf(everyday, savings)), viewModel.state.value.accounts)
    }

    @Test
    fun `accounts are an error when they can't be loaded`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(accounts = flow { error("query failed") }))

        assertEquals(LoadState.Error, viewModel.state.value.accounts)
        assertNull(viewModel.state.value.account)
    }

    @Test
    fun `the transfer selects its account once it and the accounts are loaded`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository())

        assertEquals(savings, viewModel.state.value.account)
    }

    @Test
    fun `the transfer selects its account when the accounts load after it`() = runTest {
        val accounts = MutableSharedFlow<List<Account>>()
        val viewModel = viewModel()
        fixture.connect(repository(accounts = accounts))

        assertNull(viewModel.state.value.account)

        accounts.emit(listOf(everyday, savings))

        assertEquals(savings, viewModel.state.value.account)
    }

    @Test
    fun `a transfer that can't be loaded selects no account`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(transfer = flowOf(null)))

        assertNull(viewModel.state.value.account)
    }

    @Test
    fun `reloading the accounts keeps the selected account`() = runTest {
        val accounts = MutableStateFlow(listOf(everyday, savings))
        val viewModel = viewModel()
        fixture.connect(repository(accounts = accounts))

        viewModel.onAccountChange(everyday)
        accounts.value = listOf(savings, everyday)

        assertEquals(everyday, viewModel.state.value.account)
    }

    @Test
    fun `onAccountChange selects the account`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository())

        viewModel.onAccountChange(everyday)

        assertEquals(everyday, viewModel.state.value.account)
    }

    @Test
    fun `onAccountChange to another account unchecks cleared`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(transfer = flowOf(existingTransfer.copy(status = cleared))))

        viewModel.onAccountChange(everyday)

        assertFalse(viewModel.state.value.isCleared)
    }

    @Test
    fun `onAccountChange back to the saved account puts back whether it was cleared`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(transfer = flowOf(existingTransfer.copy(status = cleared))))
        viewModel.onAccountChange(everyday)

        viewModel.onAccountChange(savings)

        assertTrue(viewModel.state.value.isCleared)
    }

    @Test
    fun `onAccountChange to the selected account keeps cleared as the user set it`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository())
        viewModel.onClearedChange(true)

        viewModel.onAccountChange(savings)

        assertTrue(viewModel.state.value.isCleared)
    }

    @Test
    fun `a reconciled transfer moved to another account isn't reconciled`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(transfer = flowOf(existingTransfer.copy(status = reconciled))))

        viewModel.onAccountChange(everyday)

        assertFalse(viewModel.state.value.isReconciled)
    }

    @Test
    fun `a reconciled transfer moved back to its account is reconciled`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(transfer = flowOf(existingTransfer.copy(status = reconciled))))
        viewModel.onAccountChange(everyday)

        viewModel.onAccountChange(savings)

        assertTrue(viewModel.state.value.isReconciled)
    }
}
