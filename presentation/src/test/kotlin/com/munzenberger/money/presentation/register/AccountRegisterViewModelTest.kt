package com.munzenberger.money.presentation.register

import app.cash.turbine.test
import com.munzenberger.money.core.register.AccountRegister
import com.munzenberger.money.core.register.GetAccountRegisterUseCase
import com.munzenberger.money.core.register.RegisterDateFilter
import com.munzenberger.money.core.register.RegisterStatusFilter
import com.munzenberger.money.core.transaction.DeleteTransactionUseCase
import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.account.AccountClass
import com.munzenberger.money.data.api.account.AccountClassConstant
import com.munzenberger.money.data.api.account.AccountClassId
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.account.AccountType
import com.munzenberger.money.data.api.account.AccountTypeConstant
import com.munzenberger.money.data.api.account.AccountTypeId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.register.AccountRegisterEntry
import com.munzenberger.money.data.api.register.RegisterTransactionEntry
import com.munzenberger.money.data.api.transaction.CategoryEntryId
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransactionStatusId
import com.munzenberger.money.data.api.transaction.TransferEntryId
import com.munzenberger.money.presentation.MoneyRepositoryControllerFixture
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.preferences.InMemoryPreferences
import com.munzenberger.money.presentation.preferences.UserPreferences
import com.munzenberger.money.presentation.preferences.forAccount
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.map
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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
@Suppress("LargeClass")
class AccountRegisterViewModelTest {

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

    // Emits no entries unless a test stubs them, so the entries stay loading.
    private val getAccountRegister = mockk<GetAccountRegisterUseCase> {
        every { this@mockk(any(), any(), any(), any()) } returns emptyFlow()
    }
    private val deleteTransaction = mockk<DeleteTransactionUseCase> {
        coEvery { this@mockk(any(), any()) } returns Result.success(Unit)
    }
    private val navigator = Navigator()
    private val preferencesNode = InMemoryPreferences()
    private val preferences = UserPreferences(preferencesNode)

    private val account = Account(
        name = "Checking",
        accountType = AccountType(
            id = AccountTypeId(2),
            accountClass = AccountClass(id = AccountClassId(1), value = AccountClassConstant.Asset),
            value = AccountTypeConstant.Checking,
        ),
    )

    private val creditCard = Account(
        name = "Credit Card",
        accountType = AccountType(
            id = AccountTypeId(5),
            accountClass = AccountClass(id = AccountClassId(2), value = AccountClassConstant.Liability),
            value = AccountTypeConstant.Credit,
        ),
    )

    private val entry = AccountRegisterEntry.Transaction(
        transactionId = TransactionId(),
        payeeId = null,
        payeeName = "Grocer",
        date = LocalDate(2026, 1, 15),
        amount = Money(-2500),
        balance = Money(7500),
        number = null,
        memo = null,
        status = TransactionStatus(TransactionStatusId(1), TransactionStatusConstant.Unreconciled),
        entries = emptyList(),
    )

    // A register of this account's entries, with no filtered-out entries after them.
    private fun register(entries: List<AccountRegisterEntry>, account: Account = this.account) =
        AccountRegister(account, entries, entries.lastOrNull()?.balance ?: account.initialBalance)

    private suspend fun viewModel(connect: Boolean = true): AccountRegisterViewModel {
        if (connect) fixture.connect(repository)
        return AccountRegisterViewModel(
            Route.AccountRegister(account.id),
            fixture.controller,
            getAccountRegister,
            deleteTransaction,
            navigator,
            preferences,
        )
    }

    @Test
    fun `state stays loading while no repository is open`() = runTest {
        viewModel(connect = false).state.test {
            assertEquals(AccountRegisterUiState(), awaitItem())
            runCurrent()
            expectNoEvents()
        }

        verify(exactly = 0) { getAccountRegister(any(), any(), any(), any()) }
    }

    @Test
    fun `state loads the route's account from the register`() = runTest {
        every { getAccountRegister(any(), any(), any(), any()) } returns flowOf(Result.success(register(listOf(entry))))

        viewModel().state.test {
            assertEquals(AccountRegisterUiState(), awaitItem())
            assertEquals(AccountRegisterUiState(register = LoadState.Loaded(register(listOf(entry)))), awaitItem())
        }
    }

    @Test
    fun `state follows changes to the account`() = runTest {
        val results = MutableStateFlow(Result.success(register(listOf(entry))))
        every { getAccountRegister(any(), any(), any(), any()) } returns results

        viewModel().state.test {
            runCurrent()
            expectMostRecentItem()

            val renamed = account.copy(name = "Everyday")
            results.value = Result.success(register(listOf(entry), renamed))

            assertEquals(LoadState.Loaded(renamed), awaitItem().register.map { it.account })
        }
    }

    @Test
    fun `state is an error when there's no such account`() = runTest {
        every { getAccountRegister(any(), any(), any(), any()) } returns
            flowOf(Result.failure(EntityNotFoundException("No account")))

        viewModel().state.test {
            skipItems(1)
            assertEquals(AccountRegisterUiState(register = LoadState.Error), awaitItem())
        }
    }

    @Test
    fun `state is an error when the account is removed`() = runTest {
        val results = MutableStateFlow(Result.success(register(listOf(entry))))
        every { getAccountRegister(any(), any(), any(), any()) } returns results

        viewModel().state.test {
            runCurrent()
            expectMostRecentItem()

            results.value = Result.failure(EntityNotFoundException("No account"))

            assertEquals(AccountRegisterUiState(register = LoadState.Error), awaitItem())
        }
    }

    @Test
    fun `state is an error when the register can't be loaded`() = runTest {
        every { getAccountRegister(any(), any(), any(), any()) } returns
            flowOf(Result.failure(IllegalStateException("query failed")))

        viewModel().state.test {
            skipItems(1)
            assertEquals(AccountRegisterUiState(register = LoadState.Error), awaitItem())
        }
    }

    @Test
    fun `state's balance is the last register entry's balance`() = runTest {
        val added = entry.copy(transactionId = TransactionId(), amount = Money(1000), balance = Money(8500))
        every { getAccountRegister(any(), any(), any(), any()) } returns
            flowOf(Result.success(register(listOf(entry, added))))

        viewModel().state.test {
            runCurrent()
            assertEquals(LoadState.Loaded(Money(8500)), expectMostRecentItem().balance)
        }
    }

    @Test
    fun `state keeps a liability account's balance and entries' signs`() = runTest {
        val categoryEntry = RegisterTransactionEntry.Category(
            categoryEntryId = CategoryEntryId(),
            categoryId = CategoryId(),
            categoryName = "Dining",
            ancestorCategoryNames = emptyList(),
            amount = Money(-2500),
        )
        val purchase = entry.copy(entries = listOf(categoryEntry))
        val transfer = AccountRegisterEntry.Transfer(
            transferEntryId = TransferEntryId(),
            transactionId = TransactionId(),
            payeeId = null,
            payeeName = null,
            date = LocalDate(2026, 1, 20),
            amount = Money(5000),
            balance = Money(2500),
            number = null,
            memo = null,
            status = entry.status,
            accountId = AccountId(),
            accountName = "Checking",
        )
        every { getAccountRegister(any(), any(), any(), any()) } returns
            flowOf(Result.success(register(listOf(purchase, transfer), creditCard)))

        viewModel().state.test {
            runCurrent()
            val state = expectMostRecentItem()
            assertEquals(LoadState.Loaded(Money(2500)), state.register.map { it.endingBalance })
            assertEquals(LoadState.Loaded(listOf(purchase, transfer)), state.register.map { it.entries })
        }
    }

    @Test
    fun `state keeps an asset account's balance and entries' signs`() = runTest {
        val overdrawn = entry.copy(balance = Money(-2500))
        every { getAccountRegister(any(), any(), any(), any()) } returns
            flowOf(Result.success(register(listOf(overdrawn))))

        viewModel().state.test {
            runCurrent()
            val state = expectMostRecentItem()
            assertEquals(LoadState.Loaded(Money(-2500)), state.register.map { it.endingBalance })
            assertEquals(LoadState.Loaded(listOf(overdrawn)), state.register.map { it.entries })
        }
    }

    @Test
    fun `state keeps a liability account's initial balance's sign when it has no register entries`() = runTest {
        val creditCard = creditCard.copy(initialBalance = Money(-1000))
        every { getAccountRegister(any(), any(), any(), any()) } returns
            flowOf(Result.success(register(emptyList(), creditCard)))

        viewModel().state.test {
            runCurrent()
            assertEquals(LoadState.Loaded(Money(-1000)), expectMostRecentItem().register.map { it.endingBalance })
        }
    }

    @Test
    fun `state's balance is the register's ending balance when the filters leave out the last entry`() = runTest {
        every { getAccountRegister(any(), any(), any(), any()) } returns
            flowOf(Result.success(AccountRegister(account, listOf(entry), Money(9000))))

        viewModel().state.test {
            runCurrent()
            val state = expectMostRecentItem()
            assertEquals(LoadState.Loaded(listOf(entry)), state.register.map { it.entries })
            assertEquals(LoadState.Loaded(Money(9000)), state.balance)
        }
    }

    @Test
    fun `state's balance is a liability's amount owed when the filters leave out the last entry`() = runTest {
        val charge = entry.copy(balance = Money(-2500))
        every { getAccountRegister(any(), any(), any(), any()) } returns
            flowOf(Result.success(AccountRegister(creditCard, listOf(charge), Money(-9000))))

        viewModel().state.test {
            runCurrent()
            val state = expectMostRecentItem()
            assertEquals(LoadState.Loaded(listOf(charge)), state.register.map { it.entries })
            assertEquals(LoadState.Loaded(true), state.showsBalanceOwed)
            assertEquals(LoadState.Loaded(Money(9000)), state.balance)
        }
    }

    @Test
    fun `state's balance is the register's ending balance when no entries match the filters`() = runTest {
        val account = account.copy(initialBalance = Money(1000))
        every { getAccountRegister(any(), any(), any(), any()) } returns
            flowOf(Result.success(AccountRegister(account, emptyList(), Money(9000))))

        viewModel().state.test {
            runCurrent()
            assertEquals(LoadState.Loaded(Money(9000)), expectMostRecentItem().balance)
        }
    }

    @Test
    fun `state follows changes to the balance`() = runTest {
        val results = MutableStateFlow(Result.success(register(listOf(entry))))
        every { getAccountRegister(any(), any(), any(), any()) } returns results

        viewModel().state.test {
            runCurrent()
            expectMostRecentItem()

            val added = entry.copy(transactionId = TransactionId(), amount = Money(-750), balance = Money(6750))
            results.value = Result.success(register(listOf(entry, added)))

            assertEquals(LoadState.Loaded(Money(6750)), awaitItem().balance)
        }
    }

    @Test
    fun `state loads the route's account's register entries from the open repository`() = runTest {
        every { getAccountRegister(any(), any(), any(), any()) } returns flowOf(Result.success(register(listOf(entry))))

        viewModel().state.test {
            runCurrent()
            assertEquals(LoadState.Loaded(listOf(entry)), expectMostRecentItem().register.map { it.entries })
        }

        verify(exactly = 1) { getAccountRegister(repository, account.id, any(), any()) }
    }

    @Test
    fun `state follows changes to the register entries`() = runTest {
        val results = MutableStateFlow(Result.success(register(listOf(entry))))
        every { getAccountRegister(any(), any(), any(), any()) } returns results

        viewModel().state.test {
            runCurrent()
            expectMostRecentItem()

            val added = entry.copy(transactionId = TransactionId(), amount = Money(1000), balance = Money(8500))
            results.value = Result.success(register(listOf(entry, added)))

            assertEquals(LoadState.Loaded(listOf(entry, added)), awaitItem().register.map { it.entries })
        }
    }

    @Test
    fun `state starts loading again when another repository opens`() = runTest {
        val other = mockk<MoneyRepository>()
        every { getAccountRegister(repository, any(), any(), any()) } returns
            flowOf(Result.success(register(listOf(entry))))
        every { getAccountRegister(other, any(), any(), any()) } returns emptyFlow()

        viewModel().state.test {
            runCurrent()
            expectMostRecentItem()

            fixture.connect(other)

            assertEquals(AccountRegisterUiState(), awaitItem())
        }
    }

    @Test
    fun `state starts with all dates and all transactions`() = runTest {
        every { getAccountRegister(any(), any(), any(), any()) } answers {
            combine(
                thirdArg<Flow<RegisterDateFilter>>(),
                lastArg<Flow<RegisterStatusFilter>>(),
            ) { dateFilter, statusFilter ->
                assertEquals(RegisterDateFilter.AllDates, dateFilter)
                assertEquals(RegisterStatusFilter.AllTransactions, statusFilter)
                Result.success(register(listOf(entry)))
            }
        }

        viewModel().state.test {
            val initial = awaitItem()
            assertEquals(RegisterDateFilter.AllDates, initial.dateFilter)
            assertEquals(RegisterStatusFilter.AllTransactions, initial.statusFilter)
            runCurrent()
            assertEquals(LoadState.Loaded(listOf(entry)), expectMostRecentItem().register.map { it.entries })
        }
    }

    @Test
    fun `onDateFilterChange switches to the entries for the new date filter`() = runTest {
        val thisMonth = entry.copy(transactionId = TransactionId(), balance = Money(5000))
        every { getAccountRegister(any(), any(), any(), any()) } answers {
            thirdArg<Flow<RegisterDateFilter>>().map { dateFilter ->
                Result.success(
                    register(if (dateFilter == RegisterDateFilter.CurrentMonth) listOf(thisMonth) else listOf(entry))
                )
            }
        }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            expectMostRecentItem()

            // The new date filter may show over the old entries until they're filtered.
            viewModel.onDateFilterChange(RegisterDateFilter.CurrentMonth)
            runCurrent()
            val state = expectMostRecentItem()
            assertEquals(RegisterDateFilter.CurrentMonth, state.dateFilter)
            assertEquals(LoadState.Loaded(listOf(thisMonth)), state.register.map { it.entries })
        }

        verify(exactly = 1) { getAccountRegister(repository, account.id, any(), any()) }
    }

    @Test
    fun `onStatusFilterChange switches to the entries for the new status filter`() = runTest {
        val unreconciled = entry.copy(transactionId = TransactionId(), balance = Money(5000))
        every { getAccountRegister(any(), any(), any(), any()) } answers {
            lastArg<Flow<RegisterStatusFilter>>().map { statusFilter ->
                Result.success(
                    register(
                        if (statusFilter == RegisterStatusFilter.UnreconciledTransactions) {
                            listOf(unreconciled)
                        } else {
                            listOf(entry)
                        }
                    )
                )
            }
        }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            expectMostRecentItem()

            // The new status filter may show over the old entries until they're filtered.
            viewModel.onStatusFilterChange(RegisterStatusFilter.UnreconciledTransactions)
            runCurrent()
            val state = expectMostRecentItem()
            assertEquals(RegisterStatusFilter.UnreconciledTransactions, state.statusFilter)
            assertEquals(LoadState.Loaded(listOf(unreconciled)), state.register.map { it.entries })
        }

        verify(exactly = 1) { getAccountRegister(repository, account.id, any(), any()) }
    }

    @Test
    fun `filter changes show the selected filters while no repository is open`() = runTest {
        val viewModel = viewModel(connect = false)

        viewModel.state.test {
            assertEquals(AccountRegisterUiState(), awaitItem())

            viewModel.onDateFilterChange(RegisterDateFilter.Last3Months)
            assertEquals(AccountRegisterUiState(dateFilter = RegisterDateFilter.Last3Months), awaitItem())

            viewModel.onStatusFilterChange(RegisterStatusFilter.UnreconciledTransactions)
            assertEquals(
                AccountRegisterUiState(
                    dateFilter = RegisterDateFilter.Last3Months,
                    statusFilter = RegisterStatusFilter.UnreconciledTransactions,
                ),
                awaitItem(),
            )
        }
    }

    @Test
    fun `state starts with the account's saved filters`() = runTest {
        preferences.forAccount(account.id).registerDateFilter = RegisterDateFilter.CurrentYear
        preferences.forAccount(account.id).registerStatusFilter = RegisterStatusFilter.UnreconciledTransactions
        every { getAccountRegister(any(), any(), any(), any()) } answers {
            combine(
                thirdArg<Flow<RegisterDateFilter>>(),
                lastArg<Flow<RegisterStatusFilter>>(),
            ) { dateFilter, statusFilter ->
                assertEquals(RegisterDateFilter.CurrentYear, dateFilter)
                assertEquals(RegisterStatusFilter.UnreconciledTransactions, statusFilter)
                Result.success(register(listOf(entry)))
            }
        }

        viewModel().state.test {
            val initial = awaitItem()
            assertEquals(RegisterDateFilter.CurrentYear, initial.dateFilter)
            assertEquals(RegisterStatusFilter.UnreconciledTransactions, initial.statusFilter)
            runCurrent()
            assertEquals(LoadState.Loaded(listOf(entry)), expectMostRecentItem().register.map { it.entries })
        }
    }

    @Test
    fun `state starts with the saved status filter when the saved date filter can't be read`() = runTest {
        preferencesNode.node(account.id.value.toString()).put("register.date.filter", "\"Removed\"")
        preferences.forAccount(account.id).registerStatusFilter = RegisterStatusFilter.UnreconciledTransactions

        viewModel(connect = false).state.test {
            val initial = awaitItem()
            assertEquals(RegisterDateFilter.AllDates, initial.dateFilter)
            assertEquals(RegisterStatusFilter.UnreconciledTransactions, initial.statusFilter)
        }
    }

    @Test
    fun `state ignores the filters saved for another account`() = runTest {
        preferences.forAccount(creditCard.id).registerDateFilter = RegisterDateFilter.CurrentYear
        preferences.forAccount(creditCard.id).registerStatusFilter = RegisterStatusFilter.UnreconciledTransactions

        viewModel(connect = false).state.test {
            assertEquals(AccountRegisterUiState(), awaitItem())
        }
    }

    @Test
    fun `onDateFilterChange saves the date filter for the route's account`() = runTest {
        preferences.forAccount(account.id).registerStatusFilter = RegisterStatusFilter.UnreconciledTransactions

        viewModel(connect = false).onDateFilterChange(RegisterDateFilter.Last12Months)

        assertEquals(RegisterDateFilter.Last12Months, preferences.forAccount(account.id).registerDateFilter)
        assertEquals(
            RegisterStatusFilter.UnreconciledTransactions,
            preferences.forAccount(account.id).registerStatusFilter,
        )
        assertEquals(RegisterDateFilter.AllDates, preferences.forAccount(creditCard.id).registerDateFilter)
    }

    @Test
    fun `onStatusFilterChange saves the status filter for the route's account`() = runTest {
        preferences.forAccount(account.id).registerDateFilter = RegisterDateFilter.CurrentMonth

        viewModel(connect = false).onStatusFilterChange(RegisterStatusFilter.UnreconciledTransactions)

        assertEquals(
            RegisterStatusFilter.UnreconciledTransactions,
            preferences.forAccount(account.id).registerStatusFilter,
        )
        assertEquals(RegisterDateFilter.CurrentMonth, preferences.forAccount(account.id).registerDateFilter)
        assertEquals(
            RegisterStatusFilter.AllTransactions,
            preferences.forAccount(creditCard.id).registerStatusFilter,
        )
    }

    @Test
    fun `filter changes don't save the filters they already have`() = runTest {
        val viewModel = viewModel(connect = false)

        viewModel.onDateFilterChange(RegisterDateFilter.AllDates)
        viewModel.onStatusFilterChange(RegisterStatusFilter.AllTransactions)

        assertEquals(emptyList(), preferencesNode.node(account.id.value.toString()).keys().toList())
    }

    @Test
    fun `onAccountSettingsClick pushes the account settings route for the route's account`() = runTest {
        every { getAccountRegister(any(), any(), any(), any()) } returns flowOf(Result.success(register(emptyList())))
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertTrue(expectMostRecentItem().canOpenAccountSettings)

            viewModel.onAccountSettingsClick()
        }

        assertEquals(
            listOf(Route.AccountRegister(account.id), Route.AccountSettings(account.id)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onAccountSettingsClick does nothing while the register loads`() = runTest {
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertFalse(expectMostRecentItem().canOpenAccountSettings)

            viewModel.onAccountSettingsClick()
        }

        assertEquals(listOf(Route.AccountRegister(account.id)), navigator.backStack.value)
    }

    @Test
    fun `onAccountSettingsClick does nothing when the register can't be loaded`() = runTest {
        every { getAccountRegister(any(), any(), any(), any()) } returns
            flowOf(Result.failure(EntityNotFoundException("No account")))
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertFalse(expectMostRecentItem().canOpenAccountSettings)

            viewModel.onAccountSettingsClick()
        }

        assertEquals(listOf(Route.AccountRegister(account.id)), navigator.backStack.value)
    }

    @Test
    fun `onNewTransactionClick pushes the new transaction route for the route's account`() = runTest {
        every { getAccountRegister(any(), any(), any(), any()) } returns flowOf(Result.success(register(emptyList())))
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertTrue(expectMostRecentItem().canAddTransaction)

            viewModel.onNewTransactionClick()
        }

        assertEquals(
            listOf(Route.AccountRegister(account.id), Route.NewTransaction(account.id)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onNewTransactionClick does nothing while the register loads`() = runTest {
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertFalse(expectMostRecentItem().canAddTransaction)

            viewModel.onNewTransactionClick()
        }

        assertEquals(listOf(Route.AccountRegister(account.id)), navigator.backStack.value)
    }

    @Test
    fun `onNewTransactionClick does nothing when the register can't be loaded`() = runTest {
        every { getAccountRegister(any(), any(), any(), any()) } returns
            flowOf(Result.failure(EntityNotFoundException("No account")))
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertFalse(expectMostRecentItem().canAddTransaction)

            viewModel.onNewTransactionClick()
        }

        assertEquals(listOf(Route.AccountRegister(account.id)), navigator.backStack.value)
    }

    @Test
    fun `onBalanceAccountClick pushes the balance account route for the route's account`() = runTest {
        every { getAccountRegister(any(), any(), any(), any()) } returns flowOf(Result.success(register(emptyList())))
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertTrue(expectMostRecentItem().canBalanceAccount)

            viewModel.onBalanceAccountClick()
        }

        assertEquals(
            listOf(Route.AccountRegister(account.id), Route.BalanceAccount(account.id)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onBalanceAccountClick does nothing while the register loads`() = runTest {
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertFalse(expectMostRecentItem().canBalanceAccount)

            viewModel.onBalanceAccountClick()
        }

        assertEquals(listOf(Route.AccountRegister(account.id)), navigator.backStack.value)
    }

    @Test
    fun `onBalanceAccountClick does nothing when the register can't be loaded`() = runTest {
        every { getAccountRegister(any(), any(), any(), any()) } returns
            flowOf(Result.failure(EntityNotFoundException("No account")))
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertFalse(expectMostRecentItem().canBalanceAccount)

            viewModel.onBalanceAccountClick()
        }

        assertEquals(listOf(Route.AccountRegister(account.id)), navigator.backStack.value)
    }

    @Test
    fun `onTransactionClick pushes the transaction details route for the transaction`() = runTest {
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val transactionId = TransactionId()

        viewModel().onTransactionClick(transactionId)

        assertEquals(
            listOf(Route.AccountRegister(account.id), Route.TransactionDetails(transactionId)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onTransferClick pushes the transfer details route for the transfer entry`() = runTest {
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val transferEntryId = TransferEntryId()

        viewModel().onTransferClick(transferEntryId)

        assertEquals(
            listOf(Route.AccountRegister(account.id), Route.TransferDetails(transferEntryId)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onPayeeClick pushes the payee register route for the payee`() = runTest {
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val payeeId = PayeeId()

        viewModel().onPayeeClick(payeeId)

        assertEquals(
            listOf(Route.AccountRegister(account.id), Route.PayeeRegister(payeeId)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onAccountClick pushes the account register route for the account`() = runTest {
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val accountId = AccountId()

        viewModel().onAccountClick(accountId)

        assertEquals(
            listOf(Route.AccountRegister(account.id), Route.AccountRegister(accountId)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onCategoryClick pushes the category register route for the category`() = runTest {
        navigator.navigate { clear(); add(Route.AccountRegister(account.id)) }
        val categoryId = CategoryId()

        viewModel().onCategoryClick(categoryId)

        assertEquals(
            listOf(Route.AccountRegister(account.id), Route.CategoryRegister(categoryId)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onDeleteTransactionClick asks to confirm deleting the transaction`() = runTest {
        val transactionId = TransactionId()
        val viewModel = viewModel()

        viewModel.state.test {
            viewModel.onDeleteTransactionClick(transactionId)
            runCurrent()
            assertEquals(transactionId, expectMostRecentItem().pendingDeletion)
        }
        coVerify(exactly = 0) { deleteTransaction(any(), any()) }
    }

    @Test
    fun `onDeleteTransactionConfirm deletes the pending transaction from the open repository`() = runTest {
        val transactionId = TransactionId()
        val viewModel = viewModel()

        viewModel.state.test {
            viewModel.onDeleteTransactionClick(transactionId)
            viewModel.onDeleteTransactionConfirm()
            runCurrent()
            assertEquals(null, expectMostRecentItem().pendingDeletion)
        }
        coVerify(exactly = 1) { deleteTransaction(repository, transactionId) }
    }

    @Test
    fun `onDeleteTransactionConfirm does nothing without a pending deletion`() = runTest {
        viewModel().onDeleteTransactionConfirm()
        runCurrent()

        coVerify(exactly = 0) { deleteTransaction(any(), any()) }
    }

    @Test
    fun `onDeleteTransactionConfirm deletes nothing while no repository is open`() = runTest {
        val viewModel = viewModel(connect = false)

        viewModel.state.test {
            viewModel.onDeleteTransactionClick(TransactionId())
            viewModel.onDeleteTransactionConfirm()
            runCurrent()
            assertEquals(null, expectMostRecentItem().pendingDeletion)
        }
        coVerify(exactly = 0) { deleteTransaction(any(), any()) }
    }

    @Test
    fun `onDeleteTransactionDismiss clears the pending deletion without deleting it`() = runTest {
        val viewModel = viewModel()

        viewModel.state.test {
            viewModel.onDeleteTransactionClick(TransactionId())
            viewModel.onDeleteTransactionDismiss()
            runCurrent()
            assertEquals(null, expectMostRecentItem().pendingDeletion)
        }
        coVerify(exactly = 0) { deleteTransaction(any(), any()) }
    }
}
