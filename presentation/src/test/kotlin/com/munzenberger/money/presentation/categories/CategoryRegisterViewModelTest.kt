package com.munzenberger.money.presentation.categories

import app.cash.turbine.test
import com.munzenberger.money.core.category.CategoryPath
import com.munzenberger.money.core.category.GetCategoryPathUseCase
import com.munzenberger.money.core.register.GetCategoryRegisterUseCase
import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.data.api.category.CategoryTypeId
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.register.CategoryRegisterEntry
import com.munzenberger.money.data.api.transaction.CategoryEntryId
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.presentation.MoneyRepositoryControllerFixture
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.preferences.InMemoryPreferences
import com.munzenberger.money.presentation.preferences.UserPreferences
import com.munzenberger.money.presentation.preferences.forCategory
import com.munzenberger.money.presentation.state.LoadState
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
class CategoryRegisterViewModelTest {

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

    // Emits nothing unless a test stubs it, so the category stays loading.
    private val getCategoryPath = mockk<GetCategoryPathUseCase> {
        every { this@mockk(any(), any()) } returns emptyFlow()
    }

    // Emits nothing unless a test stubs it, so the register stays loading.
    private val getCategoryRegister = mockk<GetCategoryRegisterUseCase> {
        every { this@mockk(any(), any(), any()) } returns emptyFlow()
    }
    private val navigator = Navigator()
    private val preferencesNode = InMemoryPreferences()
    private val preferences = UserPreferences(preferencesNode)

    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)
    private val food = Category(name = "Food", type = expense)
    private val category = Category(name = "Groceries", parentId = food.id, type = expense)
    private val subcategory = Category(name = "Produce", parentId = category.id, type = expense)
    private val path = CategoryPath(category, listOf(food))

    private val groceries = registerEntry(category, listOf("Food"))
    private val produce = registerEntry(subcategory, listOf("Food", "Groceries"))

    private suspend fun viewModel(connect: Boolean = true): CategoryRegisterViewModel {
        if (connect) fixture.connect(repository)
        return CategoryRegisterViewModel(
            Route.CategoryRegister(category.id),
            fixture.controller,
            getCategoryPath,
            getCategoryRegister,
            navigator,
            preferences,
        )
    }

    @Test
    fun `state stays loading while no repository is open`() = runTest {
        viewModel(connect = false).state.test {
            assertEquals(CategoryRegisterUiState(), awaitItem())
            runCurrent()
            expectNoEvents()
        }

        verify(exactly = 0) { getCategoryPath(any(), any()) }
        verify(exactly = 0) { getCategoryRegister(any(), any(), any()) }
    }

    @Test
    fun `state loads the route's category's register`() = runTest {
        every { getCategoryRegister(repository, category.id, any()) } returns
            flowOf(Result.success(listOf(groceries, produce)))

        viewModel().state.test {
            assertEquals(CategoryRegisterUiState(), awaitItem())
            assertEquals(CategoryRegisterUiState(register = LoadState.Loaded(listOf(groceries, produce))), awaitItem())
        }
    }

    @Test
    fun `state follows changes to the category's register`() = runTest {
        val results = MutableStateFlow(Result.success(listOf(groceries)))
        every { getCategoryRegister(repository, category.id, any()) } returns results

        viewModel().state.test {
            runCurrent()
            expectMostRecentItem()

            results.value = Result.success(listOf(groceries, produce))

            assertEquals(CategoryRegisterUiState(register = LoadState.Loaded(listOf(groceries, produce))), awaitItem())
        }
    }

    @Test
    fun `state's register is an error when it can't be read`() = runTest {
        every { getCategoryRegister(repository, category.id, any()) } returns
            flowOf(Result.failure(IllegalStateException("Read failed")))

        viewModel().state.test {
            runCurrent()
            assertEquals(CategoryRegisterUiState(register = LoadState.Error), expectMostRecentItem())
        }
    }

    @Test
    fun `onIncludeSubcategoriesChange is passed on to the register`() = runTest {
        // Filters like the use case, so the register shows which value it was last given.
        every { getCategoryRegister(repository, category.id, any()) } answers {
            thirdArg<Flow<Boolean>>().map { include ->
                Result.success(if (include) listOf(groceries, produce) else listOf(groceries))
            }
        }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertEquals(LoadState.Loaded(listOf(groceries, produce)), expectMostRecentItem().register)

            viewModel.onIncludeSubcategoriesChange(false)
            runCurrent()
            assertEquals(
                CategoryRegisterUiState(register = LoadState.Loaded(listOf(groceries)), includeSubcategories = false),
                expectMostRecentItem(),
            )

            viewModel.onIncludeSubcategoriesChange(true)
            runCurrent()
            assertEquals(
                CategoryRegisterUiState(
                    register = LoadState.Loaded(listOf(groceries, produce)),
                    includeSubcategories = true,
                ),
                expectMostRecentItem(),
            )
        }

        // The register follows the flow rather than being read again for each value.
        verify(exactly = 1) { getCategoryRegister(repository, category.id, any()) }
    }

    @Test
    fun `state's total follows the entries shown`() = runTest {
        every { getCategoryRegister(repository, category.id, any()) } answers {
            thirdArg<Flow<Boolean>>().map { include ->
                Result.success(if (include) listOf(groceries, produce) else listOf(groceries))
            }
        }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertEquals(LoadState.Loaded(Money(-50)), expectMostRecentItem().total)

            viewModel.onIncludeSubcategoriesChange(false)
            runCurrent()
            assertEquals(LoadState.Loaded(Money(-25)), expectMostRecentItem().total)
        }
    }

    @Test
    fun `state loads the path to the route's category`() = runTest {
        every { getCategoryPath(repository, category.id) } returns flowOf(Result.success(path))

        viewModel().state.test {
            assertEquals(CategoryRegisterUiState(), awaitItem())
            assertEquals(CategoryRegisterUiState(category = LoadState.Loaded(path)), awaitItem())
        }
    }

    @Test
    fun `state follows changes to the category's path`() = runTest {
        val results = MutableStateFlow(Result.success(path))
        every { getCategoryPath(repository, category.id) } returns results

        viewModel().state.test {
            runCurrent()
            expectMostRecentItem()

            val renamed = path.copy(ancestors = listOf(food.copy(name = "Household")))
            results.value = Result.success(renamed)

            assertEquals(CategoryRegisterUiState(category = LoadState.Loaded(renamed)), awaitItem())
        }
    }

    @Test
    fun `state is an error when there's no such category`() = runTest {
        every { getCategoryPath(repository, category.id) } returns
            flowOf(Result.failure(EntityNotFoundException("No category")))

        viewModel().state.test {
            runCurrent()
            assertEquals(CategoryRegisterUiState(category = LoadState.Error), expectMostRecentItem())
        }
    }

    @Test
    fun `state is an error when the category is removed`() = runTest {
        val results = MutableStateFlow(Result.success(path))
        every { getCategoryPath(repository, category.id) } returns results

        viewModel().state.test {
            runCurrent()
            expectMostRecentItem()

            results.value = Result.failure(EntityNotFoundException("No category"))

            assertEquals(CategoryRegisterUiState(category = LoadState.Error), awaitItem())
        }
    }

    @Test
    fun `state includes subcategories by default`() = runTest {
        viewModel().state.test {
            runCurrent()
            assertTrue(expectMostRecentItem().includeSubcategories)
        }
    }

    @Test
    fun `state starts with the category's saved choice of including subcategories`() = runTest {
        preferences.forCategory(category.id).registerIncludesSubcategories = false
        every { getCategoryRegister(repository, category.id, any()) } answers {
            thirdArg<Flow<Boolean>>().map { include ->
                assertFalse(include)
                Result.success(listOf(groceries))
            }
        }

        viewModel().state.test {
            assertFalse(awaitItem().includeSubcategories)
            runCurrent()
            assertEquals(LoadState.Loaded(listOf(groceries)), expectMostRecentItem().register)
        }
    }

    @Test
    fun `state ignores the choice saved for another category`() = runTest {
        preferences.forCategory(subcategory.id).registerIncludesSubcategories = false

        viewModel(connect = false).state.test {
            assertTrue(awaitItem().includeSubcategories)
        }
    }

    @Test
    fun `onIncludeSubcategoriesChange saves the choice for the route's category`() = runTest {
        val viewModel = viewModel(connect = false)

        viewModel.onIncludeSubcategoriesChange(false)

        assertFalse(preferences.forCategory(category.id).registerIncludesSubcategories)
        assertTrue(preferences.forCategory(subcategory.id).registerIncludesSubcategories)

        viewModel.onIncludeSubcategoriesChange(true)

        assertTrue(preferences.forCategory(category.id).registerIncludesSubcategories)
    }

    @Test
    fun `onIncludeSubcategoriesChange doesn't save the choice it already has`() = runTest {
        viewModel(connect = false).onIncludeSubcategoriesChange(true)

        assertEquals(emptyList(), preferencesNode.node(category.id.value.toString()).keys().toList())
    }

    @Test
    fun `onIncludeSubcategoriesChange updates the state while no repository is open`() = runTest {
        val viewModel = viewModel(connect = false)

        viewModel.state.test {
            runCurrent()
            expectMostRecentItem()

            viewModel.onIncludeSubcategoriesChange(false)

            assertEquals(CategoryRegisterUiState(includeSubcategories = false), awaitItem())
        }
    }

    @Test
    fun `onIncludeSubcategoriesChange updates the state and keeps the loaded category`() = runTest {
        every { getCategoryPath(repository, category.id) } returns flowOf(Result.success(path))
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            expectMostRecentItem()

            viewModel.onIncludeSubcategoriesChange(false)
            assertEquals(
                CategoryRegisterUiState(category = LoadState.Loaded(path), includeSubcategories = false),
                awaitItem(),
            )

            viewModel.onIncludeSubcategoriesChange(true)
            assertEquals(
                CategoryRegisterUiState(category = LoadState.Loaded(path), includeSubcategories = true),
                awaitItem(),
            )
        }
    }

    @Test
    fun `onCategorySettingsClick pushes the category settings route for the route's category`() = runTest {
        every { getCategoryPath(repository, category.id) } returns flowOf(Result.success(path))
        navigator.navigate { clear(); add(Route.CategoryRegister(category.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertTrue(expectMostRecentItem().canOpenCategorySettings)

            viewModel.onCategorySettingsClick()
        }

        assertEquals(
            listOf(Route.CategoryRegister(category.id), Route.CategorySettings(category.id)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onCategorySettingsClick does nothing while the category loads`() = runTest {
        navigator.navigate { clear(); add(Route.CategoryRegister(category.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertFalse(expectMostRecentItem().canOpenCategorySettings)

            viewModel.onCategorySettingsClick()
        }

        assertEquals(listOf(Route.CategoryRegister(category.id)), navigator.backStack.value)
    }

    @Test
    fun `onCategorySettingsClick does nothing when the category can't be loaded`() = runTest {
        every { getCategoryPath(repository, category.id) } returns
            flowOf(Result.failure(EntityNotFoundException("No category")))
        navigator.navigate { clear(); add(Route.CategoryRegister(category.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertFalse(expectMostRecentItem().canOpenCategorySettings)

            viewModel.onCategorySettingsClick()
        }

        assertEquals(listOf(Route.CategoryRegister(category.id)), navigator.backStack.value)
    }

    @Test
    fun `onTransactionClick pushes the transaction details route for the transaction`() = runTest {
        navigator.navigate { clear(); add(Route.CategoryRegister(category.id)) }

        viewModel().onTransactionClick(groceries.transactionId)

        assertEquals(
            listOf(Route.CategoryRegister(category.id), Route.TransactionDetails(groceries.transactionId)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onPayeeClick pushes the payee register route for the payee`() = runTest {
        navigator.navigate { clear(); add(Route.CategoryRegister(category.id)) }
        val payeeId = PayeeId()

        viewModel().onPayeeClick(payeeId)

        assertEquals(
            listOf(Route.CategoryRegister(category.id), Route.PayeeRegister(payeeId)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onAccountClick pushes the account register route for the account`() = runTest {
        navigator.navigate { clear(); add(Route.CategoryRegister(category.id)) }
        val accountId = AccountId()

        viewModel().onAccountClick(accountId)

        assertEquals(
            listOf(Route.CategoryRegister(category.id), Route.AccountRegister(accountId)),
            navigator.backStack.value,
        )
    }

    private fun registerEntry(category: Category, ancestorCategoryNames: List<String>) = CategoryRegisterEntry(
        transactionId = TransactionId(),
        accountId = AccountId(),
        accountName = "Checking",
        date = LocalDate(2026, 5, 1),
        payeeId = null,
        payeeName = null,
        categoryEntryId = CategoryEntryId(),
        categoryId = category.id,
        categoryName = category.name,
        ancestorCategoryNames = ancestorCategoryNames,
        amount = Money(-25),
    )
}
