package com.munzenberger.money.presentation.categories

import app.cash.turbine.test
import com.munzenberger.money.core.category.GetCategoryUseCase
import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.data.api.category.CategoryTypeId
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
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryDetailsViewModelTest {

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
    private val getCategory = mockk<GetCategoryUseCase> {
        every { this@mockk(any(), any()) } returns emptyFlow()
    }
    private val navigator = Navigator()

    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)
    private val category = Category(name = "Groceries", type = expense)

    private suspend fun viewModel(connect: Boolean = true): CategoryDetailsViewModel {
        if (connect) fixture.connect(repository)
        return CategoryDetailsViewModel(Route.CategoryDetails(category.id), fixture.controller, getCategory, navigator)
    }

    @Test
    fun `state stays loading while no repository is open`() = runTest {
        viewModel(connect = false).state.test {
            assertEquals(CategoryDetailsUiState(), awaitItem())
            runCurrent()
            expectNoEvents()
        }

        verify(exactly = 0) { getCategory(any(), any()) }
    }

    @Test
    fun `state loads the route's category`() = runTest {
        every { getCategory(repository, category.id) } returns flowOf(Result.success(category))

        viewModel().state.test {
            assertEquals(CategoryDetailsUiState(), awaitItem())
            assertEquals(CategoryDetailsUiState(category = LoadState.Loaded(category)), awaitItem())
        }
    }

    @Test
    fun `state follows changes to the category`() = runTest {
        val results = MutableStateFlow(Result.success(category))
        every { getCategory(repository, category.id) } returns results

        viewModel().state.test {
            runCurrent()
            expectMostRecentItem()

            val renamed = category.copy(name = "Food")
            results.value = Result.success(renamed)

            assertEquals(CategoryDetailsUiState(category = LoadState.Loaded(renamed)), awaitItem())
        }
    }

    @Test
    fun `state is an error when there's no such category`() = runTest {
        every { getCategory(repository, category.id) } returns
            flowOf(Result.failure(EntityNotFoundException("No category")))

        viewModel().state.test {
            runCurrent()
            assertEquals(CategoryDetailsUiState(category = LoadState.Error), expectMostRecentItem())
        }
    }

    @Test
    fun `state is an error when the category is removed`() = runTest {
        val results = MutableStateFlow(Result.success(category))
        every { getCategory(repository, category.id) } returns results

        viewModel().state.test {
            runCurrent()
            expectMostRecentItem()

            results.value = Result.failure(EntityNotFoundException("No category"))

            assertEquals(CategoryDetailsUiState(category = LoadState.Error), awaitItem())
        }
    }

    @Test
    fun `onCategorySettingsClick pushes the category settings route for the route's category`() = runTest {
        every { getCategory(repository, category.id) } returns flowOf(Result.success(category))
        navigator.navigate { clear(); add(Route.CategoryDetails(category.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertTrue(expectMostRecentItem().canOpenCategorySettings)

            viewModel.onCategorySettingsClick()
        }

        assertEquals(
            listOf(Route.CategoryDetails(category.id), Route.CategorySettings(category.id)),
            navigator.backStack.value,
        )
    }

    @Test
    fun `onCategorySettingsClick does nothing while the category loads`() = runTest {
        navigator.navigate { clear(); add(Route.CategoryDetails(category.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertFalse(expectMostRecentItem().canOpenCategorySettings)

            viewModel.onCategorySettingsClick()
        }

        assertEquals(listOf(Route.CategoryDetails(category.id)), navigator.backStack.value)
    }

    @Test
    fun `onCategorySettingsClick does nothing when the category can't be loaded`() = runTest {
        every { getCategory(repository, category.id) } returns
            flowOf(Result.failure(EntityNotFoundException("No category")))
        navigator.navigate { clear(); add(Route.CategoryDetails(category.id)) }
        val viewModel = viewModel()

        viewModel.state.test {
            runCurrent()
            assertFalse(expectMostRecentItem().canOpenCategorySettings)

            viewModel.onCategorySettingsClick()
        }

        assertEquals(listOf(Route.CategoryDetails(category.id)), navigator.backStack.value)
    }
}
