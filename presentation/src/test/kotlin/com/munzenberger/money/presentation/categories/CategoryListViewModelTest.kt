package com.munzenberger.money.presentation.categories

import app.cash.turbine.test
import com.munzenberger.money.core.category.CategoryGroup
import com.munzenberger.money.core.category.CategoryGrouping
import com.munzenberger.money.core.category.CategoryPath
import com.munzenberger.money.core.category.GetCategoryGroupsUseCase
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.data.api.category.CategoryTypeId
import com.munzenberger.money.presentation.MoneyRepositoryControllerFixture
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import com.munzenberger.money.presentation.preferences.InMemoryPreferences
import com.munzenberger.money.presentation.preferences.UserPreferences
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
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryListViewModelTest {

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val fixture = MoneyRepositoryControllerFixture()
    private val repository = mockk<MoneyRepository>()
    private val getCategoryGroups = mockk<GetCategoryGroupsUseCase>()
    private val navigator = Navigator()
    private val preferencesNode = InMemoryPreferences()
    private val preferences = UserPreferences(preferencesNode)

    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)

    private fun path(name: String) = CategoryPath(Category(name = name, type = expense))

    private fun loaded(groups: List<CategoryGroup>, grouping: CategoryGrouping = CategoryGrouping.None) =
        CategoryListUiState(grouping, LoadState.Loaded(groups))

    private suspend fun viewModel(connect: Boolean = true): CategoryListViewModel {
        if (connect) fixture.connect(repository)
        return CategoryListViewModel(fixture.controller, getCategoryGroups, navigator, preferences)
    }

    @Test
    fun `state stays loading while no repository is open`() = runTest {
        viewModel(connect = false).state.test {
            assertEquals(CategoryListUiState(groups = LoadState.Loading), awaitItem())
            runCurrent()
            expectNoEvents()
        }

        verify(exactly = 0) { getCategoryGroups(any(), any()) }
    }

    @Test
    fun `state starts loading the category groups with no grouping`() = runTest {
        every { getCategoryGroups(any(), any()) } returns emptyFlow()

        viewModel().state.test {
            assertEquals(
                CategoryListUiState(grouping = CategoryGrouping.None, groups = LoadState.Loading),
                awaitItem(),
            )
            runCurrent()
        }

        verify(exactly = 1) { getCategoryGroups(repository, any()) }
    }

    @Test
    fun `state starts with the saved grouping`() = runTest {
        preferences.categoryGrouping = CategoryGrouping.CategoryType
        every { getCategoryGroups(any(), any()) } answers {
            secondArg<Flow<CategoryGrouping>>().map { grouping ->
                assertEquals(CategoryGrouping.CategoryType, grouping)
                Result.success(emptyList())
            }
        }

        viewModel().state.test {
            assertEquals(
                CategoryListUiState(grouping = CategoryGrouping.CategoryType, groups = LoadState.Loading),
                awaitItem(),
            )
            assertEquals(loaded(emptyList(), CategoryGrouping.CategoryType), awaitItem())
        }
    }

    @Test
    fun `onGroupingChange saves the grouping`() = runTest {
        every { getCategoryGroups(any(), any()) } returns emptyFlow()

        viewModel().onGroupingChange(CategoryGrouping.CategoryType)

        assertEquals(CategoryGrouping.CategoryType, preferences.categoryGrouping)
    }

    @Test
    fun `onGroupingChange doesn't save the current grouping`() = runTest {
        every { getCategoryGroups(any(), any()) } returns emptyFlow()

        viewModel().onGroupingChange(CategoryGrouping.None)

        assertEquals(emptyList(), preferencesNode.keys().toList())
    }

    @Test
    fun `state emits the category groups`() = runTest {
        val groups = listOf(CategoryGroup.All(listOf(path("Groceries"), path("Rent"))))
        every { getCategoryGroups(any(), any()) } returns flowOf(Result.success(groups))

        viewModel().state.test {
            assertEquals(CategoryListUiState(groups = LoadState.Loading), awaitItem())
            assertEquals(loaded(groups), awaitItem())
        }
    }

    @Test
    fun `state reflects subsequent emissions of the category groups`() = runTest {
        val first = listOf(CategoryGroup.All(listOf(path("Groceries"))))
        val second = listOf(CategoryGroup.All(listOf(path("Groceries"), path("Rent"))))
        val groupsFlow = MutableStateFlow(Result.success<List<CategoryGroup>>(first))
        every { getCategoryGroups(any(), any()) } returns groupsFlow

        viewModel().state.test {
            assertEquals(CategoryListUiState(groups = LoadState.Loading), awaitItem())
            assertEquals(loaded(first), awaitItem())

            groupsFlow.value = Result.success(second)
            assertEquals(loaded(second), awaitItem())
        }
    }

    @Test
    fun `state emits error when getting the category groups fails`() = runTest {
        every { getCategoryGroups(any(), any()) } returns
            flowOf(Result.failure(IllegalStateException("query failed")))

        viewModel().state.test {
            assertEquals(CategoryListUiState(groups = LoadState.Loading), awaitItem())
            assertEquals(CategoryListUiState(groups = LoadState.Error), awaitItem())
        }
    }

    @Test
    fun `state switches to the newly connected repository`() = runTest {
        val second = mockk<MoneyRepository>()
        val firstGroups = listOf(CategoryGroup.All(listOf(path("Groceries"))))
        val secondGroups = listOf(CategoryGroup.All(listOf(path("Rent"))))
        every { getCategoryGroups(repository, any()) } returns flowOf(Result.success(firstGroups))
        every { getCategoryGroups(second, any()) } returns flowOf(Result.success(secondGroups))

        viewModel().state.test {
            assertEquals(CategoryListUiState(groups = LoadState.Loading), awaitItem())
            assertEquals(loaded(firstGroups), awaitItem())

            fixture.connect(second)
            runCurrent()
            assertEquals(loaded(secondGroups), expectMostRecentItem())
        }
    }

    @Test
    fun `onGroupingChange switches to the groups for the new grouping`() = runTest {
        val all = listOf(CategoryGroup.All(listOf(path("Groceries"))))
        val byType = listOf(CategoryGroup.ByCategoryType(expense, listOf(path("Groceries"))))
        every { getCategoryGroups(any(), any()) } answers {
            secondArg<Flow<CategoryGrouping>>().map { grouping ->
                Result.success(if (grouping == CategoryGrouping.CategoryType) byType else all)
            }
        }
        val viewModel = viewModel()

        viewModel.state.test {
            assertEquals(CategoryListUiState(groups = LoadState.Loading), awaitItem())
            assertEquals(loaded(all), awaitItem())

            // The new grouping may show over the old groups until they're regrouped.
            viewModel.onGroupingChange(CategoryGrouping.CategoryType)
            runCurrent()
            assertEquals(loaded(byType, CategoryGrouping.CategoryType), expectMostRecentItem())
        }

        verify(exactly = 1) { getCategoryGroups(repository, any()) }
    }

    @Test
    fun `onGroupingChange shows the selected grouping while loading`() = runTest {
        every { getCategoryGroups(any(), any()) } returns emptyFlow()
        val viewModel = viewModel()

        viewModel.state.test {
            assertEquals(CategoryListUiState(groups = LoadState.Loading), awaitItem())

            viewModel.onGroupingChange(CategoryGrouping.CategoryType)
            assertEquals(
                CategoryListUiState(grouping = CategoryGrouping.CategoryType, groups = LoadState.Loading),
                awaitItem(),
            )
        }
    }

    @Test
    fun `onGroupingChange shows the selected grouping after an error`() = runTest {
        every { getCategoryGroups(any(), any()) } returns
            flowOf(Result.failure(IllegalStateException("query failed")))
        val viewModel = viewModel()

        viewModel.state.test {
            assertEquals(CategoryListUiState(groups = LoadState.Loading), awaitItem())
            assertEquals(CategoryListUiState(groups = LoadState.Error), awaitItem())

            viewModel.onGroupingChange(CategoryGrouping.CategoryType)
            assertEquals(
                CategoryListUiState(grouping = CategoryGrouping.CategoryType, groups = LoadState.Error),
                awaitItem(),
            )
        }
    }

    @Test
    fun `onAddCategoryClick pushes the new category route`() = runTest {
        every { getCategoryGroups(any(), any()) } returns emptyFlow()
        navigator.navigate { clear(); add(Route.CategoryList) }

        viewModel().onAddCategoryClick()

        assertEquals(listOf(Route.CategoryList, Route.NewCategory), navigator.backStack.value)
    }

    @Test
    fun `onCategoryClick pushes the category register route for the category`() = runTest {
        every { getCategoryGroups(any(), any()) } returns emptyFlow()
        navigator.navigate { clear(); add(Route.CategoryList) }
        val category = Category(name = "Groceries", type = expense)

        viewModel().onCategoryClick(category)

        assertEquals(listOf(Route.CategoryList, Route.CategoryRegister(category.id)), navigator.backStack.value)
    }

    @Test
    fun `onCategorySettingsClick pushes the category settings route for the category`() = runTest {
        every { getCategoryGroups(any(), any()) } returns emptyFlow()
        navigator.navigate { clear(); add(Route.CategoryList) }
        val category = Category(name = "Groceries", type = expense)

        viewModel().onCategorySettingsClick(category)

        assertEquals(listOf(Route.CategoryList, Route.CategorySettings(category.id)), navigator.backStack.value)
    }
}
