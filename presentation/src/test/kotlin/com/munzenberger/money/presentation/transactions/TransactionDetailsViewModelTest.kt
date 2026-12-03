package com.munzenberger.money.presentation.transactions

import com.munzenberger.money.core.category.CategoryPath
import com.munzenberger.money.core.category.GetCategoriesUseCase
import com.munzenberger.money.core.transaction.CreateTransactionUseCase
import com.munzenberger.money.core.transaction.GetTransactionUseCase
import com.munzenberger.money.core.transaction.SaveTransactionResult
import com.munzenberger.money.core.transaction.SavedTransfer
import com.munzenberger.money.core.transaction.TransactionEntryTarget
import com.munzenberger.money.core.transaction.TransactionInput
import com.munzenberger.money.core.transaction.TransactionInputError
import com.munzenberger.money.core.transaction.TransactionType
import com.munzenberger.money.core.transaction.TransactionWithEntries
import com.munzenberger.money.core.transaction.UpdateTransactionUseCase
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.account.AccountClass
import com.munzenberger.money.data.api.account.AccountClassConstant
import com.munzenberger.money.data.api.account.AccountClassId
import com.munzenberger.money.data.api.account.AccountType
import com.munzenberger.money.data.api.account.AccountTypeConstant
import com.munzenberger.money.data.api.account.AccountTypeId
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.data.api.category.CategoryTypeId
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.transaction.CategoryEntry
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransactionStatusId
import com.munzenberger.money.data.api.transaction.TransferEntry
import com.munzenberger.money.presentation.MoneyRepositoryControllerFixture
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.state.LoadState
import com.munzenberger.money.presentation.state.SaveState
import com.munzenberger.money.presentation.state.loadedOrNull
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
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
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

@OptIn(ExperimentalCoroutinesApi::class)
// One test class for the whole form, so its fixtures are shared; it grows with the form's fields.
@Suppress("LargeClass")
class TransactionDetailsViewModelTest {

    private val navigator = Navigator()
    private val fixture = MoneyRepositoryControllerFixture()

    // The real use case, a thin read over the repository mock, so these tests cover how the form treats a missing or
    // unreadable transaction without restating the use case's mapping in a mock.
    private val getTransaction = GetTransactionUseCase()
    private val createTransaction = mockk<CreateTransactionUseCase>()
    private val updateTransaction = mockk<UpdateTransactionUseCase>()
    private val getCategories = GetCategoriesUseCase()

    // Formats a category by the names on its path, separated by " : ", or a transfer by its account's name.
    private val categoryFormatter = TransactionCategoryFormatter { category ->
        when (category) {
            is TransactionCategory.Category ->
                (category.path.ancestors + category.path.category).joinToString(" : ") { it.name }
            is TransactionCategory.Transfer -> category.account.name
        }
    }

    private val today = LocalDate(2026, 5, 15)

    private fun viewModel(route: Route.TransactionFormRoute = Route.NewTransaction()) =
        TransactionDetailsViewModel(
            route,
            fixture.controller,
            navigator,
            createTransaction,
            updateTransaction,
            getTransaction,
            getCategories,
            categoryFormatter,
            today = { today },
        )

    private val unreconciled = TransactionStatus(TransactionStatusId(1), TransactionStatusConstant.Unreconciled)
    private val reconciled = TransactionStatus(TransactionStatusId(3), TransactionStatusConstant.Reconciled)

    private val checking = AccountType(
        id = AccountTypeId(2),
        accountClass = AccountClass(id = AccountClassId(1), value = AccountClassConstant.Asset),
        value = AccountTypeConstant.Checking,
    )

    private val everyday = Account(name = "everyday", accountType = checking)
    private val bills = Account(name = "Bills", accountType = checking)

    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)

    private val utilities = Category(name = "utilities", type = expense)
    private val water = Category(name = "Water", parentId = utilities.id, type = expense)
    private val electric = Category(name = "electric", parentId = utilities.id, type = expense)
    private val meter = Category(name = "Meter", parentId = electric.id, type = expense)
    private val food = Category(name = "Food", type = expense)

    private val grocer = Payee(name = "grocer")
    private val bakery = Payee(name = "Bakery")

    private val existingTransaction =
        Transaction(
            accountId = bills.id,
            payeeId = grocer.id,
            status = unreconciled,
            date = LocalDate(2026, 1, 20),
            number = "1042",
            memo = "Weekly shop",
        )

    private val groceries = CategoryEntry(
        transactionId = existingTransaction.id,
        categoryId = CategoryId(),
        amount = Money(-40),
        orderInTransaction = 0,
    )

    private fun repository(
        transaction: Flow<Transaction?> = flowOf(existingTransaction),
        categoryEntries: Flow<List<CategoryEntry>> = flowOf(listOf(groceries)),
        transferEntries: Flow<List<TransferEntry>> = flowOf(emptyList()),
        accounts: Flow<List<Account>> = flowOf(emptyList()),
        categories: Flow<List<Category>> = flowOf(emptyList()),
        payees: Flow<List<Payee>> = flowOf(emptyList()),
    ) = mockk<MoneyRepository>(relaxUnitFun = true) {
        every { this@mockk.accounts } returns accounts
        every { this@mockk.categories } returns categories
        every { this@mockk.payees } returns payees
        every { transactionById(existingTransaction.id) } returns transaction
        every { categoryEntriesByTransactionId(existingTransaction.id) } returns categoryEntries
        every { transferEntriesByTransactionId(existingTransaction.id) } returns transferEntries
    }

    private fun <T> failingFlow(): Flow<T> = flow { error("query failed") }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a new transaction isn't editing an existing one`() {
        val viewModel = viewModel()

        assertNull(viewModel.state.value.existingTransaction)
        assertFalse(viewModel.state.value.isEditing)
        assertTrue(viewModel.state.value.isFormReady)
    }

    @Test
    fun `an existing transaction is loading until a repository is connected`() {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        assertEquals(LoadState.Loading, viewModel.state.value.existingTransaction)
        assertTrue(viewModel.state.value.isEditing)
        assertFalse(viewModel.state.value.isFormReady)
    }

    @Test
    fun `an existing transaction is loaded with its entries`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository())

        assertEquals(
            LoadState.Loaded(TransactionWithEntries(existingTransaction, listOf(groceries))),
            viewModel.state.value.existingTransaction,
        )
        assertTrue(viewModel.state.value.isFormReady)
    }

    @Test
    fun `an existing transaction is read only once`() = runTest {
        val transaction = MutableStateFlow<Transaction?>(existingTransaction)
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        fixture.connect(repository(transaction = transaction))

        transaction.value = existingTransaction.copy(memo = "Changed elsewhere.")

        assertEquals(
            LoadState.Loaded(TransactionWithEntries(existingTransaction, listOf(groceries))),
            viewModel.state.value.existingTransaction,
        )
    }

    @Test
    fun `an existing transaction is an error when it isn't found`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(transaction = flowOf(null)))

        assertEquals(LoadState.Error, viewModel.state.value.existingTransaction)
    }

    @Test
    fun `an existing transaction is an error when it can't be loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(categoryEntries = failingFlow()))

        assertEquals(LoadState.Error, viewModel.state.value.existingTransaction)
    }

    @Test
    fun `a new transaction starts with one empty entry`() {
        val viewModel = viewModel()

        val entry = viewModel.state.value.entries.loadedOrNull!!.single()
        assertEquals(TransactionEntryInput(key = entry.key), entry)
    }

    @Test
    fun `an existing transaction's entries are loading until a repository is connected`() {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        assertEquals(LoadState.Loading, viewModel.state.value.entries)
    }

    @Test
    fun `an existing transaction's entries are filled in from its saved entries, in order`() = runTest {
        val transfer = TransferEntry(
            transactionId = existingTransaction.id,
            accountId = everyday.id,
            amount = Money(-1000),
            number = "7",
            memo = "Move",
            status = reconciled,
            orderInTransaction = 0,
        )
        val lunch = groceries.copy(categoryId = food.id, memo = "Lunch", orderInTransaction = 1)
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(
            repository(
                categoryEntries = flowOf(listOf(lunch)),
                transferEntries = flowOf(listOf(transfer)),
                accounts = flowOf(listOf(everyday, bills)),
                categories = flowOf(listOf(food)),
            )
        )

        val entries = viewModel.state.value.entries.loadedOrNull!!
        assertEquals(
            listOf(
                TransactionEntryInput(
                    key = entries[0].key,
                    categoryText = everyday.name,
                    category = TransactionCategory.Transfer(everyday),
                    amountText = Money(1000).toString(asCurrency = false),
                    memo = "Move",
                    savedTransfer = SavedTransfer(everyday.id, "7", reconciled),
                ),
                TransactionEntryInput(
                    key = entries[1].key,
                    categoryText = food.name,
                    category = TransactionCategory.Category(CategoryPath(food)),
                    amountText = Money(40).toString(asCurrency = false),
                    memo = "Lunch",
                ),
            ),
            entries,
        )
    }

    @Test
    fun `an existing transaction's entry against its type has a negative amount`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(
            repository(
                categoryEntries = flowOf(
                    listOf(groceries, groceries.copy(amount = Money(10), orderInTransaction = 1)),
                ),
            )
        )

        assertEquals(
            listOf(Money(40), Money(-10)).map { it.toString(asCurrency = false) },
            viewModel.state.value.entries.loadedOrNull!!.map { it.amountText },
        )
    }

    @Test
    fun `an existing transaction's entry in a nested category has its full path as its category text`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(
            repository(
                categoryEntries = flowOf(listOf(groceries.copy(categoryId = meter.id))),
                categories = flowOf(listOf(utilities, electric, meter)),
            )
        )

        val entry = viewModel.state.value.entries.loadedOrNull!!.single()
        assertEquals("utilities : electric : Meter", entry.categoryText)
        assertEquals(TransactionCategory.Category(CategoryPath(meter, listOf(utilities, electric))), entry.category)
    }

    @Test
    fun `an existing transaction's entry without its category has none selected`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(categories = flowOf(emptyList())))

        assertNull(viewModel.state.value.entries.loadedOrNull!!.single().category)
    }

    @Test
    fun `an existing transaction is an error when the categories can't be loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(categories = failingFlow()))

        assertEquals(LoadState.Error, viewModel.state.value.existingTransaction)
        assertEquals(LoadState.Error, viewModel.state.value.entries)
    }

    @Test
    fun `an existing transaction is an error when the accounts can't be loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(accounts = failingFlow()))

        assertEquals(LoadState.Error, viewModel.state.value.existingTransaction)
        assertEquals(LoadState.Error, viewModel.state.value.entries)
    }

    @Test
    fun `accounts are loading until a repository is connected`() {
        val viewModel = viewModel()

        assertEquals(LoadState.Loading, viewModel.state.value.accounts)
    }

    @Test
    fun `accounts are loaded from the connected repository sorted by name`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(accounts = flowOf(listOf(everyday, bills))))

        assertEquals(LoadState.Loaded(listOf(bills, everyday)), viewModel.state.value.accounts)
    }

    @Test
    fun `accounts are reloaded when they change`() = runTest {
        val accounts = MutableStateFlow(listOf(everyday))
        val viewModel = viewModel()
        fixture.connect(repository(accounts = accounts))

        accounts.value = listOf(everyday, bills)

        assertEquals(LoadState.Loaded(listOf(bills, everyday)), viewModel.state.value.accounts)
    }

    @Test
    fun `accounts are an error when they can't be loaded`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(accounts = failingFlow()))

        assertEquals(LoadState.Error, viewModel.state.value.accounts)
    }

    @Test
    fun `categories are loading until a repository is connected`() {
        val viewModel = viewModel()

        assertEquals(LoadState.Loading, viewModel.state.value.categories)
    }

    @Test
    fun `categories are each category after its parent, then each account, sorted by name`() = runTest {
        val viewModel = viewModel()

        fixture.connect(
            repository(
                accounts = flowOf(listOf(everyday, bills)),
                categories = flowOf(listOf(water, meter, utilities, food, electric)),
            )
        )

        val expected = listOf(
            TransactionCategory.Category(CategoryPath(food)),
            TransactionCategory.Category(CategoryPath(utilities)),
            TransactionCategory.Category(CategoryPath(electric, listOf(utilities))),
            TransactionCategory.Category(CategoryPath(meter, listOf(utilities, electric))),
            TransactionCategory.Category(CategoryPath(water, listOf(utilities))),
            TransactionCategory.Transfer(bills),
            TransactionCategory.Transfer(everyday),
        )
        assertEquals(LoadState.Loaded(expected), viewModel.state.value.categories)
    }

    @Test
    fun `categories are reloaded when the accounts change`() = runTest {
        val accounts = MutableStateFlow(listOf(everyday))
        val viewModel = viewModel()
        fixture.connect(repository(accounts = accounts, categories = flowOf(listOf(food))))

        accounts.value = listOf(everyday, bills)

        val expected = listOf(
            TransactionCategory.Category(CategoryPath(food)),
            TransactionCategory.Transfer(bills),
            TransactionCategory.Transfer(everyday),
        )
        assertEquals(LoadState.Loaded(expected), viewModel.state.value.categories)
    }

    @Test
    fun `categories are reloaded when the categories change`() = runTest {
        val categories = MutableStateFlow(listOf(food))
        val viewModel = viewModel()
        fixture.connect(repository(accounts = flowOf(listOf(bills)), categories = categories))

        categories.value = listOf(food, utilities)

        val expected = listOf(
            TransactionCategory.Category(CategoryPath(food)),
            TransactionCategory.Category(CategoryPath(utilities)),
            TransactionCategory.Transfer(bills),
        )
        assertEquals(LoadState.Loaded(expected), viewModel.state.value.categories)
    }

    @Test
    fun `the accounts are read once for both the accounts and the categories`() = runTest {
        val repository = repository(accounts = flowOf(listOf(bills)), categories = flowOf(listOf(food)))
        val viewModel = viewModel()

        fixture.connect(repository)

        assertEquals(LoadState.Loaded(listOf(bills)), viewModel.state.value.accounts)
        assertTrue(viewModel.state.value.categories is LoadState.Loaded)
        verify(exactly = 1) { repository.accounts }
    }

    @Test
    fun `categories are an error when the categories can't be loaded`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(accounts = flowOf(listOf(bills)), categories = failingFlow()))

        assertEquals(LoadState.Error, viewModel.state.value.categories)
    }

    @Test
    fun `categories are an error when the accounts can't be loaded`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(accounts = failingFlow(), categories = flowOf(listOf(food))))

        assertEquals(LoadState.Error, viewModel.state.value.categories)
    }

    @Test
    fun `payees are loading until a repository is connected`() {
        val viewModel = viewModel()

        assertEquals(LoadState.Loading, viewModel.state.value.payees)
    }

    @Test
    fun `payees are loaded from the connected repository sorted by name`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(payees = flowOf(listOf(grocer, bakery))))

        assertEquals(LoadState.Loaded(listOf(bakery, grocer)), viewModel.state.value.payees)
    }

    @Test
    fun `payees are reloaded when they change`() = runTest {
        val payees = MutableStateFlow(listOf(grocer))
        val viewModel = viewModel()
        fixture.connect(repository(payees = payees))

        payees.value = listOf(grocer, bakery)

        assertEquals(LoadState.Loaded(listOf(bakery, grocer)), viewModel.state.value.payees)
    }

    @Test
    fun `payees are an error when they can't be loaded, and a typed name is still remembered`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(payees = failingFlow()))

        viewModel.onPayeeNameChange("New Payee")

        assertEquals(LoadState.Error, viewModel.state.value.payees)
        assertEquals("New Payee", viewModel.state.value.payeeName)
        assertNull(viewModel.state.value.payee)
    }

    @Test
    fun `a new transaction has no payee`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(payees = flowOf(listOf(grocer, bakery))))

        assertEquals("", viewModel.state.value.payeeName)
        assertNull(viewModel.state.value.payee)
    }

    @Test
    fun `an existing transaction's payee is filled in once it's loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(payees = flowOf(listOf(grocer, bakery))))

        assertEquals("grocer", viewModel.state.value.payeeName)
        assertEquals(grocer, viewModel.state.value.payee)
    }

    @Test
    fun `an existing transaction is loading until the payees are loaded`() = runTest {
        val payees = MutableSharedFlow<List<Payee>>()
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        fixture.connect(repository(payees = payees))

        assertEquals(LoadState.Loading, viewModel.state.value.existingTransaction)

        payees.emit(listOf(grocer, bakery))

        assertTrue(viewModel.state.value.isFormReady)
        assertEquals(grocer, viewModel.state.value.payee)
    }

    @Test
    fun `an existing transaction is an error when the payees can't be loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(payees = failingFlow()))

        assertEquals(LoadState.Error, viewModel.state.value.existingTransaction)
    }

    @Test
    fun `an existing transaction without a payee has an empty payee name`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(
            repository(
                transaction = flowOf(existingTransaction.copy(payeeId = null)),
                payees = flowOf(listOf(grocer, bakery)),
            )
        )

        assertEquals("", viewModel.state.value.payeeName)
        assertNull(viewModel.state.value.payee)
    }

    @Test
    fun `an existing transaction that can't be loaded keeps the payee name`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        viewModel.onPayeeNameChange("New Payee")

        fixture.connect(repository(transaction = flowOf(null), payees = flowOf(listOf(grocer, bakery))))

        assertEquals("New Payee", viewModel.state.value.payeeName)
        assertNull(viewModel.state.value.payee)
    }

    @Test
    fun `onPayeeChange selects the existing payee`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(payees = flowOf(listOf(grocer, bakery))))

        viewModel.onPayeeChange(bakery)

        assertEquals("Bakery", viewModel.state.value.payeeName)
        assertEquals(bakery, viewModel.state.value.payee)
    }

    @Test
    fun `onPayeeNameChange with a new name remembers the name without a payee`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(payees = flowOf(listOf(grocer))))

        viewModel.onPayeeNameChange("New Payee")

        assertEquals("New Payee", viewModel.state.value.payeeName)
        assertNull(viewModel.state.value.payee)
    }

    @Test
    fun `onPayeeNameChange with an existing payee's name selects that payee`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(payees = flowOf(listOf(grocer))))

        viewModel.onPayeeNameChange(" Grocer ")

        assertEquals(" Grocer ", viewModel.state.value.payeeName)
        assertEquals(grocer, viewModel.state.value.payee)
    }

    @Test
    fun `editing a selected payee's name clears the selection`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(payees = flowOf(listOf(grocer))))
        viewModel.onPayeeChange(grocer)

        viewModel.onPayeeNameChange("grocer outlet")

        assertNull(viewModel.state.value.payee)
    }

    @Test
    fun `a typed payee name selects its payee once the payees load`() = runTest {
        val payees = MutableSharedFlow<List<Payee>>()
        val viewModel = viewModel()
        fixture.connect(repository(payees = payees))
        viewModel.onPayeeNameChange("bakery")

        payees.emit(listOf(grocer, bakery))

        assertEquals(bakery, viewModel.state.value.payee)
    }

    @Test
    fun `clearing the payee name keeps it cleared when the payees reload`() = runTest {
        val payees = MutableStateFlow(listOf(grocer, bakery))
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        fixture.connect(repository(payees = payees))

        viewModel.onPayeeNameChange("")
        payees.value = listOf(bakery, grocer)

        assertEquals("", viewModel.state.value.payeeName)
        assertNull(viewModel.state.value.payee)
    }

    @Test
    fun `account is initially empty`() {
        val viewModel = viewModel()

        assertNull(viewModel.state.value.account)
    }

    @Test
    fun `onAccountChange selects the account`() {
        val viewModel = viewModel()

        viewModel.onAccountChange(bills)

        assertEquals(bills, viewModel.state.value.account)
    }

    @Test
    fun `a new transaction in an account selects that account once the accounts are loaded`() = runTest {
        val viewModel = viewModel(Route.NewTransaction(bills.id))

        assertNull(viewModel.state.value.account)

        fixture.connect(repository(accounts = flowOf(listOf(everyday, bills))))

        assertEquals(bills, viewModel.state.value.account)
    }

    @Test
    fun `a new transaction without an account selects none`() = runTest {
        val viewModel = viewModel(Route.NewTransaction())

        fixture.connect(repository(accounts = flowOf(listOf(everyday, bills))))

        assertNull(viewModel.state.value.account)
    }

    @Test
    fun `reloading the accounts keeps the selected account`() = runTest {
        val accounts = MutableStateFlow(listOf(everyday, bills))
        val viewModel = viewModel(Route.NewTransaction(bills.id))
        fixture.connect(repository(accounts = accounts))

        viewModel.onAccountChange(everyday)
        accounts.value = listOf(bills, everyday)

        assertEquals(everyday, viewModel.state.value.account)
    }

    @Test
    fun `an existing transaction selects its account once it and the accounts are loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(accounts = flowOf(listOf(everyday, bills))))

        assertEquals(bills, viewModel.state.value.account)
    }

    @Test
    fun `an existing transaction selects its account when the accounts load after it`() = runTest {
        val accounts = MutableSharedFlow<List<Account>>()
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        fixture.connect(repository(accounts = accounts))

        assertNull(viewModel.state.value.account)

        accounts.emit(listOf(everyday, bills))

        assertEquals(bills, viewModel.state.value.account)
    }

    @Test
    fun `an existing transaction that can't be loaded selects no account`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(transaction = flowOf(null), accounts = flowOf(listOf(everyday, bills))))

        assertNull(viewModel.state.value.account)
    }

    @Test
    fun `a new transaction's date is today`() {
        val viewModel = viewModel()

        assertEquals(today, viewModel.state.value.date)
    }

    @Test
    fun `an existing transaction's date is its saved date once it's loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository())

        assertEquals(existingTransaction.date, viewModel.state.value.date)
    }

    @Test
    fun `an existing transaction that can't be loaded keeps today's date`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(transaction = flowOf(null)))

        assertEquals(today, viewModel.state.value.date)
    }

    @Test
    fun `onDateChange sets the date`() {
        val viewModel = viewModel()

        viewModel.onDateChange(LocalDate(2026, 3, 1))

        assertEquals(LocalDate(2026, 3, 1), viewModel.state.value.date)
    }

    @Test
    fun `a new transaction is a decrease`() {
        val viewModel = viewModel()

        assertEquals(TransactionType.Decrease, viewModel.state.value.type)
    }

    @Test
    fun `an existing transaction that lowers the balance is a decrease once it's loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        viewModel.onTypeChange(TransactionType.Increase)

        fixture.connect(repository())

        assertEquals(TransactionType.Decrease, viewModel.state.value.type)
    }

    @Test
    fun `an existing transaction that raises the balance is an increase once it's loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(categoryEntries = flowOf(listOf(groceries, groceries.copy(amount = Money(100))))))

        assertEquals(TransactionType.Increase, viewModel.state.value.type)
    }

    @Test
    fun `an existing transaction of zero is an increase once it's loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(categoryEntries = flowOf(listOf(groceries.copy(amount = Money(0))))))

        assertEquals(TransactionType.Increase, viewModel.state.value.type)
    }

    @Test
    fun `an existing transaction that can't be loaded keeps the type`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(transaction = flowOf(null)))

        assertEquals(TransactionType.Decrease, viewModel.state.value.type)
    }

    @Test
    fun `onTypeChange sets the type`() {
        val viewModel = viewModel()

        viewModel.onTypeChange(TransactionType.Increase)

        assertEquals(TransactionType.Increase, viewModel.state.value.type)
    }

    @Test
    fun `a new transaction's number is empty`() {
        val viewModel = viewModel()

        assertEquals("", viewModel.state.value.number)
    }

    @Test
    fun `an existing transaction's number is its saved number once it's loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository())

        assertEquals("1042", viewModel.state.value.number)
    }

    @Test
    fun `an existing transaction without a number has an empty number once it's loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        viewModel.onNumberChange("7")

        fixture.connect(repository(transaction = flowOf(existingTransaction.copy(number = null))))

        assertEquals("", viewModel.state.value.number)
    }

    @Test
    fun `an existing transaction that can't be loaded keeps the number`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        viewModel.onNumberChange("7")

        fixture.connect(repository(transaction = flowOf(null)))

        assertEquals("7", viewModel.state.value.number)
    }

    @Test
    fun `onNumberChange sets the number`() {
        val viewModel = viewModel()

        viewModel.onNumberChange("1043")

        assertEquals("1043", viewModel.state.value.number)
    }

    @Test
    fun `a new transaction's memo is empty`() {
        val viewModel = viewModel()

        assertEquals("", viewModel.state.value.memo)
    }

    @Test
    fun `an existing transaction's memo is its saved memo once it's loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository())

        assertEquals("Weekly shop", viewModel.state.value.memo)
    }

    @Test
    fun `an existing transaction without a memo has an empty memo once it's loaded`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        viewModel.onMemoChange("Groceries")

        fixture.connect(repository(transaction = flowOf(existingTransaction.copy(memo = null))))

        assertEquals("", viewModel.state.value.memo)
    }

    @Test
    fun `an existing transaction that can't be loaded keeps the memo`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        viewModel.onMemoChange("Groceries")

        fixture.connect(repository(transaction = flowOf(null)))

        assertEquals("Groceries", viewModel.state.value.memo)
    }

    @Test
    fun `onMemoChange sets the memo`() {
        val viewModel = viewModel()

        viewModel.onMemoChange("Groceries")

        assertEquals("Groceries", viewModel.state.value.memo)
    }

    @Test
    fun `onBackClick pops the transaction's route from the back stack`() {
        val route = Route.TransactionDetails(existingTransaction.id)
        navigator.navigate { clear(); add(Route.AccountRegister(existingTransaction.accountId)); add(route) }
        val viewModel = viewModel(route)

        viewModel.onBackClick()

        assertEquals(listOf(Route.AccountRegister(existingTransaction.accountId)), navigator.backStack.value)
    }

    @Test
    fun `onEntryCategoryChange selects the category with that text`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(categories = flowOf(listOf(utilities, food))))
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key

        viewModel.onEntryCategoryChange(key, " FOOD ")

        assertEquals(
            TransactionCategory.Category(CategoryPath(food)),
            viewModel.state.value.entries.loadedOrNull!!.single().category,
        )
    }

    @Test
    fun `onEntryCategoryChange selects a nested category by its full path`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(categories = flowOf(listOf(utilities, electric, meter))))
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key

        viewModel.onEntryCategoryChange(key, " UTILITIES : electric : meter ")

        assertEquals(
            TransactionCategory.Category(CategoryPath(meter, listOf(utilities, electric))),
            viewModel.state.value.entries.loadedOrNull!!.single().category,
        )
    }

    @Test
    fun `onEntryCategoryChange selects no category for a nested category's name alone`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(categories = flowOf(listOf(utilities, electric, meter))))
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key

        viewModel.onEntryCategoryChange(key, "Meter")

        assertNull(viewModel.state.value.entries.loadedOrNull!!.single().category)
    }

    @Test
    fun `onEntryCategoryChange selects the transfer account with that text`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(accounts = flowOf(listOf(everyday, bills)), categories = flowOf(listOf(food))))
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key

        viewModel.onEntryCategoryChange(key, "bills")

        assertEquals(
            TransactionCategory.Transfer(bills),
            viewModel.state.value.entries.loadedOrNull!!.single().category,
        )
    }

    @Test
    fun `onEntryCategoryChange with text that isn't a category clears the category`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(categories = flowOf(listOf(food))))
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key
        viewModel.onEntryCategoryChange(key, "Food")

        viewModel.onEntryCategoryChange(key, "Foo")

        assertNull(viewModel.state.value.entries.loadedOrNull!!.single().category)
    }

    @Test
    fun `onEntryCategoryChange keeps the text as typed`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(categories = flowOf(listOf(food))))
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key

        viewModel.onEntryCategoryChange(key, " FOOD ")
        assertEquals(" FOOD ", viewModel.state.value.entries.loadedOrNull!!.single().categoryText)

        viewModel.onEntryCategoryChange(key, "Gifts")
        assertEquals("Gifts", viewModel.state.value.entries.loadedOrNull!!.single().categoryText)
    }

    @Test
    fun `an existing transaction's entry whose category isn't found has no category text`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(categoryEntries = flowOf(listOf(groceries)), categories = flowOf(emptyList())))

        val entry = viewModel.state.value.entries.loadedOrNull!!.single()
        assertNull(entry.category)
        assertEquals("", entry.categoryText)
    }

    @Test
    fun `onEntryAmountChange sets the entry's amount text`() {
        val viewModel = viewModel()
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key

        viewModel.onEntryAmountChange(key, "12.5")

        assertEquals("12.5", viewModel.state.value.entries.loadedOrNull!!.single().amountText)
    }

    @Test
    fun `onEntryAmountFocusLost reformats a valid amount`() {
        val viewModel = viewModel()
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key
        viewModel.onEntryAmountChange(key, "1234.5")

        viewModel.onEntryAmountFocusLost(key)

        val entry = viewModel.state.value.entries.loadedOrNull!!.single()
        assertEquals(Money(123450).toString(asCurrency = false), entry.amountText)
        assertFalse(entry.isAmountError)
    }

    @Test
    fun `onEntryAmountFocusLost shows an error for an invalid amount and keeps the text`() {
        val viewModel = viewModel()
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key
        viewModel.onEntryAmountChange(key, "lots")

        viewModel.onEntryAmountFocusLost(key)

        val entry = viewModel.state.value.entries.loadedOrNull!!.single()
        assertEquals("lots", entry.amountText)
        assertTrue(entry.isAmountError)
    }

    @Test
    fun `onEntryAmountFocusLost clears a blank amount without an error`() {
        val viewModel = viewModel()
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key
        viewModel.onEntryAmountChange(key, "  ")

        viewModel.onEntryAmountFocusLost(key)

        val entry = viewModel.state.value.entries.loadedOrNull!!.single()
        assertEquals("", entry.amountText)
        assertFalse(entry.isAmountError)
    }

    @Test
    fun `onEntryAmountChange keeps an amount error while the text is still invalid`() {
        val viewModel = viewModel()
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key
        viewModel.onEntryAmountChange(key, "lots")
        viewModel.onEntryAmountFocusLost(key)

        viewModel.onEntryAmountChange(key, "lots of")

        assertTrue(viewModel.state.value.entries.loadedOrNull!!.single().isAmountError)
    }

    @Test
    fun `onEntryAmountChange clears an amount error once the text is valid`() {
        val viewModel = viewModel()
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key
        viewModel.onEntryAmountChange(key, "lots")
        viewModel.onEntryAmountFocusLost(key)

        viewModel.onEntryAmountChange(key, "12")

        assertFalse(viewModel.state.value.entries.loadedOrNull!!.single().isAmountError)
    }

    @Test
    fun `onEntryAmountChange doesn't show an error while typing`() {
        val viewModel = viewModel()
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key

        viewModel.onEntryAmountChange(key, "lots")

        assertFalse(viewModel.state.value.entries.loadedOrNull!!.single().isAmountError)
    }

    @Test
    fun `onEntryMemoChange sets the entry's memo`() {
        val viewModel = viewModel()
        val key = viewModel.state.value.entries.loadedOrNull!!.single().key

        viewModel.onEntryMemoChange(key, "Weekly shop")

        assertEquals("Weekly shop", viewModel.state.value.entries.loadedOrNull!!.single().memo)
    }

    @Test
    fun `entry changes only change the entry with that key`() = runTest {
        val lunch = groceries.copy(categoryId = food.id, memo = "Lunch", orderInTransaction = 1)
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        fixture.connect(
            repository(
                categoryEntries = flowOf(listOf(groceries, lunch)),
                accounts = flowOf(listOf(bills)),
                categories = flowOf(listOf(food)),
            )
        )
        val (first, second) = viewModel.state.value.entries.loadedOrNull!!

        viewModel.onEntryCategoryChange(second.key, "Bills")
        viewModel.onEntryAmountChange(second.key, "5")
        viewModel.onEntryMemoChange(second.key, "Dinner")

        assertEquals(
            listOf(
                first,
                second.copy(
                    categoryText = "Bills",
                    category = TransactionCategory.Transfer(bills),
                    amountText = "5",
                    memo = "Dinner",
                ),
            ),
            viewModel.state.value.entries.loadedOrNull,
        )
    }

    @Test
    fun `onAddEntryClick adds an empty entry after the last one`() {
        val viewModel = viewModel()
        val first = viewModel.state.value.entries.loadedOrNull!!.single()
        viewModel.onEntryMemoChange(first.key, "First")

        viewModel.onAddEntryClick()

        val entries = viewModel.state.value.entries.loadedOrNull!!
        assertEquals(
            listOf(first.copy(memo = "First"), TransactionEntryInput(key = entries[1].key)),
            entries,
        )
        assertNotEquals(entries[0].key, entries[1].key)
    }

    @Test
    fun `onAddEntryClick does nothing while an existing transaction's entries are loading`() {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        viewModel.onAddEntryClick()

        assertEquals(LoadState.Loading, viewModel.state.value.entries)
    }

    @Test
    fun `onRemoveEntryClick removes the entry with that key`() {
        val viewModel = viewModel()
        viewModel.onAddEntryClick()
        viewModel.onAddEntryClick()
        val (first, second, third) = viewModel.state.value.entries.loadedOrNull!!

        viewModel.onRemoveEntryClick(second.key)

        assertEquals(listOf(first, third), viewModel.state.value.entries.loadedOrNull)
    }

    @Test
    fun `onRemoveEntryClick on the only entry leaves an empty entry in its place`() {
        val viewModel = viewModel()
        val only = viewModel.state.value.entries.loadedOrNull!!.single()
        viewModel.onEntryMemoChange(only.key, "Removed")

        viewModel.onRemoveEntryClick(only.key)

        val entry = viewModel.state.value.entries.loadedOrNull!!.single()
        assertEquals(TransactionEntryInput(key = entry.key), entry)
        assertNotEquals(only.key, entry.key)
    }

    @Test
    fun `onMoveEntryUpClick moves the entry with that key up one place`() {
        val viewModel = viewModel()
        viewModel.onAddEntryClick()
        viewModel.onAddEntryClick()
        val (first, second, third) = viewModel.state.value.entries.loadedOrNull!!

        viewModel.onMoveEntryUpClick(third.key)

        assertEquals(listOf(first, third, second), viewModel.state.value.entries.loadedOrNull)
    }

    @Test
    fun `onMoveEntryUpClick does nothing for the first entry`() {
        val viewModel = viewModel()
        viewModel.onAddEntryClick()
        val entries = viewModel.state.value.entries.loadedOrNull!!

        viewModel.onMoveEntryUpClick(entries.first().key)

        assertEquals(entries, viewModel.state.value.entries.loadedOrNull)
    }

    @Test
    fun `onMoveEntryDownClick moves the entry with that key down one place`() {
        val viewModel = viewModel()
        viewModel.onAddEntryClick()
        viewModel.onAddEntryClick()
        val (first, second, third) = viewModel.state.value.entries.loadedOrNull!!

        viewModel.onMoveEntryDownClick(first.key)

        assertEquals(listOf(second, first, third), viewModel.state.value.entries.loadedOrNull)
    }

    @Test
    fun `onMoveEntryDownClick does nothing for the last entry`() {
        val viewModel = viewModel()
        viewModel.onAddEntryClick()
        val entries = viewModel.state.value.entries.loadedOrNull!!

        viewModel.onMoveEntryDownClick(entries.last().key)

        assertEquals(entries, viewModel.state.value.entries.loadedOrNull)
    }

    @Test
    fun `onSplitClick opens the split dialog over the form`() {
        val route = Route.NewTransaction(bills.id)
        navigator.navigate { clear(); add(Route.AccountRegister(bills.id)); add(route) }
        val viewModel = viewModel(route)

        viewModel.onSplitClick()

        assertEquals(
            listOf(Route.AccountRegister(bills.id), route, Route.TransactionSplit(route)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onSplitClick doesn't open the split dialog again while it's open`() {
        val route = Route.NewTransaction()
        navigator.navigate { clear(); add(route) }
        val viewModel = viewModel(route)

        viewModel.onSplitClick()
        viewModel.onSplitClick()

        assertEquals(listOf(route, Route.TransactionSplit(route)), navigator.backStack.value)
    }

    @Test
    fun `onSplitClick does nothing while an existing transaction's entries are loading`() {
        val route = Route.TransactionDetails(existingTransaction.id)
        navigator.navigate { clear(); add(route) }
        val viewModel = viewModel(route)

        viewModel.onSplitClick()

        assertEquals(listOf(route), navigator.backStack.value)
    }

    /** Opens the split dialog over a new transaction's form at [route], with Food among the categories. */
    private suspend fun openSplit(route: Route.NewTransaction): TransactionDetailsViewModel {
        navigator.navigate { clear(); add(route) }
        val viewModel = viewModel(route)
        fixture.connect(repository(categories = flowOf(listOf(food))))
        viewModel.onSplitClick()
        return viewModel
    }

    /** Fills in the row with [key] with [categoryText], [amountText] and [memo]. */
    private fun TransactionDetailsViewModel.fillEntry(
        key: Uuid,
        categoryText: String = "Food",
        amountText: String = "12.34",
        memo: String = "",
    ) {
        onEntryCategoryChange(key, categoryText)
        onEntryAmountChange(key, amountText)
        onEntryMemoChange(key, memo)
    }

    /** The key of the row added by [TransactionDetailsViewModel.onAddEntryClick]. */
    private fun TransactionDetailsViewModel.addEntry(): Uuid {
        onAddEntryClick()
        return splitEntries.last().key
    }

    private val TransactionDetailsViewModel.splitEntries: List<TransactionEntryInput>
        get() = state.value.entries.loadedOrNull!!

    @Test
    fun `onSplitDoneClick closes the split dialog and keeps the entries as edited`() = runTest {
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        viewModel.fillEntry(viewModel.splitEntries.single().key, memo = "Edited")
        viewModel.fillEntry(viewModel.addEntry(), amountText = "5.00")
        val edited = viewModel.state.value.entries

        viewModel.onSplitDoneClick()

        assertEquals(listOf(route), navigator.backStack.value)
        assertEquals(edited, viewModel.state.value.entries)
    }

    @Test
    fun `onSplitDoneClick checks the entries' amounts`() = runTest {
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        viewModel.fillEntry(viewModel.splitEntries.single().key, amountText = "1234.5")

        viewModel.onSplitDoneClick()

        assertEquals(listOf(route), navigator.backStack.value)
        assertEquals("1,234.50", viewModel.splitEntries.single().amountText)
    }

    @Test
    fun `onSplitDoneClick shows an amount that isn't valid as an error`() = runTest {
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        viewModel.fillEntry(viewModel.splitEntries.single().key, amountText = "abc")

        viewModel.onSplitDoneClick()

        assertEquals(listOf(route), navigator.backStack.value)
        assertEquals(true, viewModel.splitEntries.single().isAmountError)
    }

    @Test
    fun `onSplitDoneClick shows a blank amount as an error`() = runTest {
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        viewModel.fillEntry(viewModel.splitEntries.single().key, amountText = "")

        viewModel.onSplitDoneClick()

        assertEquals(listOf(route), navigator.backStack.value)
        assertEquals(true, viewModel.splitEntries.single().isAmountError)
    }

    @Test
    fun `onSplitDoneClick shows an amount that can't be negated as an error`() = runTest {
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        // Long.MIN_VALUE cents, which has no positive counterpart.
        viewModel.fillEntry(viewModel.splitEntries.single().key, amountText = "-92,233,720,368,547,758.08")

        viewModel.onSplitDoneClick()

        assertEquals(listOf(route), navigator.backStack.value)
        assertEquals(true, viewModel.splitEntries.single().isAmountError)
    }

    @Test
    fun `onSplitDoneClick shows a missing category as an error`() = runTest {
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        viewModel.fillEntry(viewModel.splitEntries.single().key, categoryText = "")

        viewModel.onSplitDoneClick()

        assertEquals(listOf(route), navigator.backStack.value)
        assertEquals(EntryCategoryError.Missing, viewModel.splitEntries.single().categoryError)
    }

    @Test
    fun `onSplitDoneClick shows a category that isn't one of the categories as missing`() = runTest {
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        viewModel.fillEntry(viewModel.splitEntries.single().key, categoryText = "Travel")

        viewModel.onSplitDoneClick()

        assertEquals(listOf(route), navigator.backStack.value)
        assertEquals(EntryCategoryError.Missing, viewModel.splitEntries.single().categoryError)
        assertEquals("Travel", viewModel.splitEntries.single().categoryText)
    }

    @Test
    fun `onSplitDoneClick only shows errors on the rows that aren't valid`() = runTest {
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        viewModel.fillEntry(viewModel.splitEntries.single().key)
        viewModel.fillEntry(viewModel.addEntry(), categoryText = "")
        viewModel.fillEntry(viewModel.addEntry(), amountText = "abc")

        viewModel.onSplitDoneClick()

        assertEquals(listOf(route), navigator.backStack.value)
        assertEquals(listOf(null, EntryCategoryError.Missing, null), viewModel.splitEntries.map { it.categoryError })
        assertEquals(listOf(false, false, true), viewModel.splitEntries.map { it.isAmountError })
    }

    @Test
    fun `onSplitDoneClick removes the empty rows`() = runTest {
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        val first = viewModel.splitEntries.single().key
        viewModel.fillEntry(first)
        // Blank text counts as empty.
        viewModel.fillEntry(viewModel.addEntry(), categoryText = " ", amountText = " ", memo = " ")
        val last = viewModel.addEntry()
        viewModel.fillEntry(last, amountText = "5.00")
        viewModel.addEntry()

        viewModel.onSplitDoneClick()

        assertEquals(listOf(route), navigator.backStack.value)
        assertEquals(listOf(first, last), viewModel.splitEntries.map { it.key })
    }

    @Test
    fun `onSplitDoneClick keeps a row with only a memo and shows it as missing its category and amount`() = runTest {
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        viewModel.fillEntry(viewModel.splitEntries.single().key, categoryText = "", amountText = "", memo = "Note")

        viewModel.onSplitDoneClick()

        assertEquals(listOf(route), navigator.backStack.value)
        val entry = viewModel.splitEntries.single()
        assertEquals(EntryCategoryError.Missing, entry.categoryError)
        assertEquals(true, entry.isAmountError)
    }

    @Test
    fun `onSplitDoneClick keeps one row without errors when every row is empty`() = runTest {
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        val first = viewModel.splitEntries.single().key
        viewModel.addEntry()

        viewModel.onSplitDoneClick()

        assertEquals(listOf(route), navigator.backStack.value)
        val entry = viewModel.splitEntries.single()
        assertEquals(first, entry.key)
        assertNull(entry.categoryError)
        assertFalse(entry.isAmountError)
    }

    @Test
    fun `onSplitDoneClick shows a transfer to the transaction's own account as an error`() = runTest {
        navigator.navigate { clear(); add(newTransactionRoute) }
        val viewModel = viewModel(newTransactionRoute)
        fixture.connect(repository(accounts = flowOf(listOf(everyday, bills)), categories = flowOf(listOf(food))))
        viewModel.onSplitClick()
        viewModel.fillEntry(viewModel.splitEntries.single().key, categoryText = "everyday")

        viewModel.onSplitDoneClick()

        assertEquals(listOf(newTransactionRoute), navigator.backStack.value)
        assertEquals(EntryCategoryError.TransferToOwnAccount, viewModel.splitEntries.single().categoryError)
    }

    @Test
    fun `onSplitDoneClick clears the errors of rows that are now valid`() = runTest {
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        val key = viewModel.splitEntries.single().key
        viewModel.fillEntry(key, categoryText = "", amountText = "abc")
        viewModel.onSplitDoneClick()
        viewModel.onSplitClick()
        viewModel.fillEntry(key)

        viewModel.onSplitDoneClick()

        val entry = viewModel.splitEntries.single()
        assertNull(entry.categoryError)
        assertFalse(entry.isAmountError)
    }

    @Test
    fun `onSplitDoneClick only shows the rows' errors, not the rest of the form's`() = runTest {
        // No account is selected, which saving would show as an error.
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        viewModel.fillEntry(viewModel.splitEntries.single().key, amountText = "abc")

        viewModel.onSplitDoneClick()

        assertFalse(viewModel.state.value.isAccountError)
        assertFalse(viewModel.state.value.isTotalError)
        assertEquals(true, viewModel.splitEntries.single().isAmountError)
    }

    @Test
    fun `onSplitCancelClick closes the split dialog and puts the entries back as they were`() {
        val route = Route.NewTransaction()
        navigator.navigate { clear(); add(route) }
        val viewModel = viewModel(route)
        val first = viewModel.state.value.entries.loadedOrNull!!.single()
        viewModel.onEntryMemoChange(first.key, "Before")
        val before = viewModel.state.value.entries
        viewModel.onSplitClick()
        viewModel.onEntryMemoChange(first.key, "Edited")
        viewModel.onAddEntryClick()

        viewModel.onSplitCancelClick()

        assertEquals(listOf(route), navigator.backStack.value)
        assertEquals(before, viewModel.state.value.entries)
    }

    @Test
    fun `onSplitCancelClick after onSplitDoneClick doesn't undo the split`() = runTest {
        val route = Route.NewTransaction()
        val viewModel = openSplit(route)
        viewModel.fillEntry(viewModel.splitEntries.single().key)
        viewModel.fillEntry(viewModel.addEntry(), amountText = "5.00")
        viewModel.onSplitDoneClick()
        val edited = viewModel.state.value.entries

        // Such as a second close request for a dialog that's already closing.
        viewModel.onSplitCancelClick()

        assertEquals(listOf(route), navigator.backStack.value)
        assertEquals(edited, viewModel.state.value.entries)
    }

    /** The form's only entry. */
    private val TransactionDetailsViewModel.entry: TransactionEntryInput
        get() = state.value.entries.loadedOrNull!!.single()

    private val newTransactionRoute = Route.NewTransaction(everyday.id)

    private fun savedTransaction() = TransactionWithEntries(existingTransaction, listOf(groceries))

    @Test
    fun `onSaveClick passes the form's values to the use case`() = runTest {
        coEvery { createTransaction(any(), any()) } returns SaveTransactionResult.Invalid(emptySet())
        fixture.connect(
            repository(
                accounts = flowOf(listOf(everyday, bills)),
                categories = flowOf(listOf(food)),
                payees = flowOf(listOf(grocer)),
            )
        )
        val viewModel = viewModel(newTransactionRoute)
        viewModel.onPayeeChange(grocer)
        viewModel.onDateChange(LocalDate(2026, 5, 1))
        viewModel.onTypeChange(TransactionType.Increase)
        viewModel.onNumberChange("1042")
        viewModel.onMemoChange("Weekly shop")
        viewModel.onClearedChange(true)
        val key = viewModel.entry.key
        viewModel.onEntryCategoryChange(key, "Food")
        viewModel.onEntryAmountChange(key, "12.50")
        viewModel.onEntryMemoChange(key, "Lunch")
        viewModel.onAddEntryClick()
        val transferKey = viewModel.state.value.entries.loadedOrNull!!.last().key
        viewModel.onEntryCategoryChange(transferKey, "Bills")
        viewModel.onEntryAmountChange(transferKey, "5")

        viewModel.onSaveClick()

        coVerify {
            createTransaction(
                any(),
                TransactionInput(
                    accountId = everyday.id,
                    payeeName = "grocer",
                    payee = grocer,
                    date = LocalDate(2026, 5, 1),
                    type = TransactionType.Increase,
                    number = "1042",
                    memo = "Weekly shop",
                    isCleared = true,
                    entries = listOf(
                        TransactionInput.Entry(
                            target = TransactionEntryTarget.Category(food.id),
                            amount = "12.50",
                            memo = "Lunch",
                        ),
                        TransactionInput.Entry(
                            target = TransactionEntryTarget.Transfer(bills.id),
                            amount = "5",
                            memo = "",
                        ),
                    ),
                ),
            )
        }
    }

    @Test
    fun `onSaveClick saves a new transaction to the open repository`() = runTest {
        coEvery { createTransaction(any(), any()) } returns SaveTransactionResult.Invalid(emptySet())
        val repository = repository()
        fixture.connect(repository)
        val viewModel = viewModel()

        viewModel.onSaveClick()

        coVerify { createTransaction(repository, any()) }
        coVerify(exactly = 0) { updateTransaction(any(), any(), any()) }
    }

    @Test
    fun `onSaveClick updates the existing transaction`() = runTest {
        coEvery { updateTransaction(any(), any(), any()) } returns
            SaveTransactionResult.Success(savedTransaction())
        val repository = repository(accounts = flowOf(listOf(bills)))
        fixture.connect(repository)
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        viewModel.onSaveClick()

        coVerify {
            updateTransaction(
                repository,
                existingTransaction,
                match { it.accountId == bills.id && it.memo == "Weekly shop" },
            )
        }
        coVerify(exactly = 0) { createTransaction(any(), any()) }
    }

    @Test
    fun `onSaveClick is ignored until an existing transaction is loaded`() {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        viewModel.onSaveClick()

        assertEquals(SaveState.Idle, viewModel.state.value.saveState)
        coVerify(exactly = 0) { updateTransaction(any(), any(), any()) }
    }

    @Test
    fun `saving fails without an open repository`() = runTest {
        fixture.connect(repository())
        val viewModel = viewModel()
        fixture.controller.close()

        viewModel.onSaveClick()

        assertEquals(SaveState.Failed, viewModel.state.value.saveState)
        coVerify(exactly = 0) { createTransaction(any(), any()) }
    }

    @Test
    fun `invalid fields are marked as errors when saving`() = runTest {
        coEvery { createTransaction(any(), any()) } returns SaveTransactionResult.Invalid(
            setOf(
                TransactionInputError.MissingAccount,
                TransactionInputError.MissingEntryCategory(0),
                TransactionInputError.InvalidEntryAmount(1),
                TransactionInputError.TransferToOwnAccount(2),
            )
        )
        fixture.connect(repository())
        val viewModel = viewModel()
        viewModel.onAddEntryClick()
        viewModel.onAddEntryClick()

        viewModel.onSaveClick()

        val state = viewModel.state.value
        val entries = state.entries.loadedOrNull!!
        assertTrue(state.isAccountError)
        assertEquals(
            listOf(EntryCategoryError.Missing, null, EntryCategoryError.TransferToOwnAccount),
            entries.map { it.categoryError },
        )
        assertEquals(listOf(false, true, false), entries.map { it.isAmountError })
        assertEquals(SaveState.Idle, state.saveState)
    }

    @Test
    fun `a total too large to save is marked as an error when saving`() = runTest {
        coEvery { createTransaction(any(), any()) } returns
            SaveTransactionResult.Invalid(setOf(TransactionInputError.TotalOutOfRange))
        fixture.connect(repository())
        val viewModel = viewModel()

        assertFalse(viewModel.state.value.isTotalError)
        viewModel.onSaveClick()

        assertTrue(viewModel.state.value.isTotalError)
        assertEquals(SaveState.Idle, viewModel.state.value.saveState)
    }

    @Test
    fun `onEntryAmountChange clears the total error`() = runTest {
        coEvery { createTransaction(any(), any()) } returns
            SaveTransactionResult.Invalid(setOf(TransactionInputError.TotalOutOfRange))
        fixture.connect(repository())
        val viewModel = viewModel()
        viewModel.onSaveClick()

        viewModel.onEntryAmountChange(viewModel.entry.key, "1")

        assertFalse(viewModel.state.value.isTotalError)
    }

    @Test
    fun `onRemoveEntryClick clears the total error`() = runTest {
        coEvery { createTransaction(any(), any()) } returns
            SaveTransactionResult.Invalid(setOf(TransactionInputError.TotalOutOfRange))
        fixture.connect(repository())
        val viewModel = viewModel()
        viewModel.onAddEntryClick()
        viewModel.onSaveClick()

        viewModel.onRemoveEntryClick(viewModel.state.value.entries.loadedOrNull!!.last().key)

        assertFalse(viewModel.state.value.isTotalError)
    }

    @Test
    fun `valid fields are not marked as errors when saving`() = runTest {
        coEvery { createTransaction(any(), any()) } returns
            SaveTransactionResult.Invalid(setOf(TransactionInputError.MissingEntryCategory(0)))
        fixture.connect(repository())
        val viewModel = viewModel()
        viewModel.onEntryAmountChange(viewModel.entry.key, "lots")
        viewModel.onEntryAmountFocusLost(viewModel.entry.key)

        viewModel.onSaveClick()

        assertFalse(viewModel.state.value.isAccountError)
        assertEquals(EntryCategoryError.Missing, viewModel.entry.categoryError)
        assertFalse(viewModel.entry.isAmountError)
    }

    @Test
    fun `picking an account clears the account error`() = runTest {
        coEvery { createTransaction(any(), any()) } returns
            SaveTransactionResult.Invalid(setOf(TransactionInputError.MissingAccount))
        fixture.connect(repository(accounts = flowOf(listOf(everyday))))
        val viewModel = viewModel()
        viewModel.onSaveClick()

        viewModel.onAccountChange(everyday)

        assertFalse(viewModel.state.value.isAccountError)
    }

    @Test
    fun `picking a category clears the entry's category error`() = runTest {
        coEvery { createTransaction(any(), any()) } returns
            SaveTransactionResult.Invalid(setOf(TransactionInputError.MissingEntryCategory(0)))
        fixture.connect(repository(categories = flowOf(listOf(food))))
        val viewModel = viewModel()
        viewModel.onSaveClick()
        val key = viewModel.entry.key

        viewModel.onEntryCategoryChange(key, "Foo")
        assertEquals(EntryCategoryError.Missing, viewModel.entry.categoryError)

        viewModel.onEntryCategoryChange(key, "Food")
        assertNull(viewModel.entry.categoryError)
    }

    @Test
    fun `changing the category clears a transfer to the transaction's own account error`() = runTest {
        coEvery { createTransaction(any(), any()) } returns
            SaveTransactionResult.Invalid(setOf(TransactionInputError.TransferToOwnAccount(0)))
        fixture.connect(repository(accounts = flowOf(listOf(everyday, bills)), categories = flowOf(listOf(food))))
        val viewModel = viewModel(newTransactionRoute)
        val key = viewModel.entry.key
        viewModel.onEntryCategoryChange(key, "everyday")
        viewModel.onSaveClick()

        viewModel.onEntryCategoryChange(key, "EVERYDAY")
        assertEquals(EntryCategoryError.TransferToOwnAccount, viewModel.entry.categoryError)

        viewModel.onEntryCategoryChange(key, "Bills")
        assertNull(viewModel.entry.categoryError)
    }

    @Test
    fun `changing the account clears a transfer to the transaction's own account error`() = runTest {
        coEvery { createTransaction(any(), any()) } returns
            SaveTransactionResult.Invalid(setOf(TransactionInputError.TransferToOwnAccount(0)))
        fixture.connect(repository(accounts = flowOf(listOf(everyday, bills))))
        val viewModel = viewModel(newTransactionRoute)
        viewModel.onEntryCategoryChange(viewModel.entry.key, "everyday")
        viewModel.onSaveClick()

        viewModel.onAccountChange(bills)

        assertNull(viewModel.entry.categoryError)
    }

    @Test
    fun `an existing transfer's saved transfer is passed to the use case`() = runTest {
        coEvery { updateTransaction(any(), any(), any()) } returns SaveTransactionResult.Success(savedTransaction())
        val transfer = TransferEntry(
            transactionId = existingTransaction.id,
            accountId = everyday.id,
            amount = Money(-1000),
            number = "7",
            status = reconciled,
            orderInTransaction = 0,
        )
        fixture.connect(
            repository(
                categoryEntries = flowOf(emptyList()),
                transferEntries = flowOf(listOf(transfer)),
                accounts = flowOf(listOf(everyday, bills)),
            )
        )
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        viewModel.onEntryCategoryChange(viewModel.entry.key, "Bills")

        viewModel.onSaveClick()

        coVerify {
            updateTransaction(
                any(),
                any(),
                match {
                    val entry = it.entries.single()
                    entry.target == TransactionEntryTarget.Transfer(bills.id) &&
                        entry.savedTransfer == SavedTransfer(everyday.id, "7", reconciled)
                },
            )
        }
    }

    @Test
    fun `onSaveClick is ignored while the payees are loading`() = runTest {
        fixture.connect(repository(payees = MutableSharedFlow()))
        val viewModel = viewModel()

        viewModel.onSaveClick()

        assertFalse(viewModel.state.value.canSave)
        coVerify(exactly = 0) { createTransaction(any(), any()) }
    }

    @Test
    fun `saving a payee name fails when the payees couldn't be loaded`() = runTest {
        fixture.connect(repository(payees = failingFlow()))
        val viewModel = viewModel()
        viewModel.onPayeeNameChange("grocer")

        viewModel.onSaveClick()

        assertEquals(SaveState.Failed, viewModel.state.value.saveState)
        coVerify(exactly = 0) { createTransaction(any(), any()) }
    }

    @Test
    fun `saving without a payee works when the payees couldn't be loaded`() = runTest {
        coEvery { createTransaction(any(), any()) } returns SaveTransactionResult.Invalid(emptySet())
        fixture.connect(repository(payees = failingFlow()))
        val viewModel = viewModel()

        viewModel.onSaveClick()

        coVerify { createTransaction(any(), any()) }
    }

    @Test
    fun `the form is saving until the use case returns`() = runTest {
        val result = CompletableDeferred<SaveTransactionResult>()
        coEvery { createTransaction(any(), any()) } coAnswers { result.await() }
        fixture.connect(repository())
        val viewModel = viewModel()

        viewModel.onSaveClick()
        assertEquals(SaveState.Saving, viewModel.state.value.saveState)

        result.complete(SaveTransactionResult.Failure(IllegalStateException("write failed")))
        assertEquals(SaveState.Failed, viewModel.state.value.saveState)
    }

    @Test
    fun `onSaveClick is ignored while already saving`() = runTest {
        coEvery { createTransaction(any(), any()) } coAnswers { CompletableDeferred<SaveTransactionResult>().await() }
        fixture.connect(repository())
        val viewModel = viewModel()

        viewModel.onSaveClick()
        viewModel.onSaveClick()

        coVerify(exactly = 1) { createTransaction(any(), any()) }
    }

    @Test
    fun `onBackClick is ignored while saving`() = runTest {
        coEvery { createTransaction(any(), any()) } coAnswers { CompletableDeferred<SaveTransactionResult>().await() }
        fixture.connect(repository())
        navigator.navigate { clear(); add(Route.AccountList); add(newTransactionRoute) }
        val viewModel = viewModel(newTransactionRoute)
        viewModel.onSaveClick()

        viewModel.onBackClick()

        assertEquals(listOf(Route.AccountList, newTransactionRoute), navigator.backStack.value)
    }

    @Test
    fun `saving successfully pops the transaction's route from the back stack`() = runTest {
        coEvery { createTransaction(any(), any()) } returns SaveTransactionResult.Success(savedTransaction())
        navigator.navigate { clear(); add(Route.AccountRegister(everyday.id)); add(newTransactionRoute) }
        fixture.connect(repository())
        val viewModel = viewModel(newTransactionRoute)

        viewModel.onSaveClick()

        assertEquals(listOf(Route.AccountRegister(everyday.id)), navigator.backStack.value)
    }

    @Test
    fun `a save that finishes after leaving the screen doesn't pop another screen`() = runTest {
        val result = CompletableDeferred<SaveTransactionResult>()
        coEvery { createTransaction(any(), any()) } coAnswers { result.await() }
        navigator.navigate { clear(); add(Route.AccountRegister(everyday.id)); add(newTransactionRoute) }
        fixture.connect(repository())
        val viewModel = viewModel(newTransactionRoute)

        viewModel.onSaveClick()
        navigator.navigate { clear(); add(Route.CategoryList) }
        result.complete(SaveTransactionResult.Success(savedTransaction()))

        assertEquals(listOf(Route.CategoryList), navigator.backStack.value)
    }

    @Test
    fun `a failed save can be retried`() = runTest {
        coEvery { createTransaction(any(), any()) } returns
            SaveTransactionResult.Failure(IllegalStateException("write failed"))
        fixture.connect(repository())
        val viewModel = viewModel()
        viewModel.onSaveClick()
        assertEquals(SaveState.Failed, viewModel.state.value.saveState)

        viewModel.onSaveClick()

        coVerify(exactly = 2) { createTransaction(any(), any()) }
    }

    private val cleared = TransactionStatus(TransactionStatusId(2), TransactionStatusConstant.Cleared)

    @Test
    fun `a new transaction isn't cleared`() {
        assertFalse(viewModel().state.value.isCleared)
    }

    @Test
    fun `onClearedChange sets whether the transaction is cleared`() {
        val viewModel = viewModel()

        viewModel.onClearedChange(true)

        assertTrue(viewModel.state.value.isCleared)
    }

    @Test
    fun `an existing cleared transaction is loaded as cleared`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))

        fixture.connect(repository(transaction = flowOf(existingTransaction.copy(status = cleared))))

        assertTrue(viewModel.state.value.isCleared)
        assertFalse(viewModel.state.value.isReconciled)
    }

    @Test
    fun `changing to another account unchecks cleared, and changing back puts it back`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        fixture.connect(
            repository(
                transaction = flowOf(existingTransaction.copy(status = cleared)),
                accounts = flowOf(listOf(everyday, bills)),
            )
        )

        viewModel.onAccountChange(everyday)
        assertFalse(viewModel.state.value.isCleared)

        viewModel.onAccountChange(bills)
        assertTrue(viewModel.state.value.isCleared)
    }

    @Test
    fun `choosing the same account keeps cleared`() = runTest {
        fixture.connect(repository(accounts = flowOf(listOf(everyday, bills))))
        val viewModel = viewModel(newTransactionRoute)
        viewModel.onClearedChange(true)

        viewModel.onAccountChange(everyday)

        assertTrue(viewModel.state.value.isCleared)
    }

    @Test
    fun `choosing the first account keeps cleared`() = runTest {
        fixture.connect(repository(accounts = flowOf(listOf(everyday, bills))))
        val viewModel = viewModel()
        viewModel.onClearedChange(true)

        viewModel.onAccountChange(everyday)

        assertTrue(viewModel.state.value.isCleared)
    }

    @Test
    fun `a reconciled transaction is reconciled while it's in the same account`() = runTest {
        val viewModel = viewModel(Route.TransactionDetails(existingTransaction.id))
        fixture.connect(
            repository(
                transaction = flowOf(existingTransaction.copy(status = reconciled)),
                accounts = flowOf(listOf(everyday, bills)),
            )
        )
        assertTrue(viewModel.state.value.isReconciled)
        assertFalse(viewModel.state.value.isCleared)

        viewModel.onAccountChange(everyday)
        assertFalse(viewModel.state.value.isReconciled)

        viewModel.onAccountChange(bills)
        assertTrue(viewModel.state.value.isReconciled)
    }

    @Test
    fun `a new transaction isn't reconciled`() {
        assertFalse(viewModel().state.value.isReconciled)
    }
}
