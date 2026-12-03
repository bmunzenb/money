package com.munzenberger.money.presentation.categories

import com.munzenberger.money.core.category.CategoryInput
import com.munzenberger.money.core.category.CategoryInputError
import com.munzenberger.money.core.category.CategoryPath
import com.munzenberger.money.core.category.CreateCategoryUseCase
import com.munzenberger.money.core.category.GetCategoriesUseCase
import com.munzenberger.money.core.category.GetCategoryUseCase
import com.munzenberger.money.core.category.SaveCategoryResult
import com.munzenberger.money.core.category.UpdateCategoryUseCase
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.category.CategoryType
import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.data.api.category.CategoryTypeId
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
import kotlinx.coroutines.flow.MutableSharedFlow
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
class CategorySettingsViewModelTest {

    private val navigator = Navigator()
    private val fixture = MoneyRepositoryControllerFixture()
    private val createCategory = mockk<CreateCategoryUseCase>()
    private val updateCategory = mockk<UpdateCategoryUseCase>()

    // The real use case, a thin read over the repository mock's categoryById, so these tests cover how the form
    // treats a missing or unreadable category without restating the use case's mapping in a mock.
    private val getCategory = GetCategoryUseCase()
    private val getCategories = GetCategoriesUseCase()

    // Formats a category by the names on its path, separated by " : ".
    private val categoryPathFormatter = CategoryPathFormatter { path ->
        (path.ancestors + path.category).joinToString(" : ") { it.name }
    }

    private fun viewModel(route: Route.CategoryFormRoute = Route.NewCategory) = CategorySettingsViewModel(
        route,
        fixture.controller,
        navigator,
        createCategory,
        updateCategory,
        getCategory,
        getCategories,
        categoryPathFormatter,
    )

    private val income = CategoryType(id = CategoryTypeId(1), value = CategoryTypeConstant.Income)
    private val expense = CategoryType(id = CategoryTypeId(2), value = CategoryTypeConstant.Expense)

    private val existingCategory = Category(name = "Groceries", type = expense, memo = "Weekly shopping.")

    private fun repository(
        categories: Flow<List<Category>> = flowOf(emptyList()),
        // Out of their constants' order, to show the form sorts them.
        categoryTypes: Flow<List<CategoryType>> = flowOf(listOf(expense, income)),
    ) =
        mockk<MoneyRepository>(relaxUnitFun = true) {
            every { this@mockk.categories } returns categories
            every { this@mockk.categoryTypes } returns categoryTypes
            val categoryId = slot<CategoryId>()
            every { categoryById(capture(categoryId)) } answers {
                val id = categoryId.captured
                categories.map { list -> list.firstOrNull { it.id == id } }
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
    fun `a new category isn't editing an existing one`() {
        val viewModel = viewModel(Route.NewCategory)

        assertNull(viewModel.state.value.existingCategory)
        assertFalse(viewModel.state.value.isEditing)
        assertTrue(viewModel.state.value.isFormReady)
    }

    @Test
    fun `an existing category is loading until a repository is connected`() {
        val viewModel = viewModel(Route.CategorySettings(existingCategory.id))

        assertEquals(LoadState.Loading, viewModel.state.value.existingCategory)
        assertTrue(viewModel.state.value.isEditing)
        assertFalse(viewModel.state.value.isFormReady)
    }

    @Test
    fun `an existing category fills in the form`() = runTest {
        val viewModel = viewModel(Route.CategorySettings(existingCategory.id))

        fixture.connect(repository(categories = flowOf(listOf(existingCategory))))

        val state = viewModel.state.value
        assertEquals(LoadState.Loaded(existingCategory), state.existingCategory)
        assertTrue(state.isFormReady)
        assertEquals("Groceries", state.name)
        assertEquals(expense, state.type)
        assertEquals("Weekly shopping.", state.memo)
    }

    @Test
    fun `an existing income category fills in its type`() = runTest {
        val salary = Category(name = "Salary", type = income)
        val viewModel = viewModel(Route.CategorySettings(salary.id))

        fixture.connect(repository(categories = flowOf(listOf(salary))))

        assertEquals(income, viewModel.state.value.type)
    }

    @Test
    fun `an existing income category keeps its type when the category types load after it`() = runTest {
        val salary = Category(name = "Salary", type = income)
        val categoryTypes = MutableSharedFlow<List<CategoryType>>()
        val viewModel = viewModel(Route.CategorySettings(salary.id))
        fixture.connect(repository(categories = flowOf(listOf(salary)), categoryTypes = categoryTypes))

        categoryTypes.emit(listOf(income, expense))

        assertEquals(income, viewModel.state.value.type)
    }

    @Test
    fun `an existing category is an error when it isn't found`() = runTest {
        val viewModel = viewModel(Route.CategorySettings(CategoryId()))

        fixture.connect(repository(categories = flowOf(listOf(existingCategory))))

        assertEquals(LoadState.Error, viewModel.state.value.existingCategory)
        assertFalse(viewModel.state.value.isFormReady)
    }

    @Test
    fun `an existing category is an error when it can't be loaded`() = runTest {
        val viewModel = viewModel(Route.CategorySettings(existingCategory.id))

        fixture.connect(repository(categories = flow { error("query failed") }))

        assertEquals(LoadState.Error, viewModel.state.value.existingCategory)
    }

    @Test
    fun `later changes to an existing category don't overwrite the form`() = runTest {
        val categories = MutableStateFlow(listOf(existingCategory))
        val viewModel = viewModel(Route.CategorySettings(existingCategory.id))
        fixture.connect(repository(categories = categories))
        viewModel.onNameChange("Food")

        categories.value = listOf(existingCategory.copy(name = "Renamed elsewhere"))

        assertEquals("Food", viewModel.state.value.name)
    }

    @Test
    fun `the name starts blank`() {
        assertEquals("", viewModel().state.value.name)
    }

    @Test
    fun `onNameChange updates the name`() {
        val viewModel = viewModel()

        viewModel.onNameChange("Groceries")

        assertEquals("Groceries", viewModel.state.value.name)
    }

    @Test
    fun `the comments start blank`() {
        assertEquals("", viewModel().state.value.memo)
    }

    @Test
    fun `onMemoChange updates the comments, keeping line breaks`() {
        val viewModel = viewModel()

        viewModel.onMemoChange("Weekly shopping.\nIncludes household goods.")

        assertEquals("Weekly shopping.\nIncludes household goods.", viewModel.state.value.memo)
    }

    @Test
    fun `an existing category without a memo fills in blank comments`() = runTest {
        val category = Category(name = "Rent", type = expense)
        val viewModel = viewModel(Route.CategorySettings(category.id))

        fixture.connect(repository(categories = flowOf(listOf(category))))

        assertEquals("", viewModel.state.value.memo)
    }

    @Test
    fun `the category types are loading until a repository is connected`() {
        val state = viewModel().state.value

        assertEquals(LoadState.Loading, state.categoryTypes)
        assertNull(state.type)
    }

    @Test
    fun `the category types are loaded in the order of their constants`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository())

        assertEquals(LoadState.Loaded(listOf(income, expense)), viewModel.state.value.categoryTypes)
    }

    @Test
    fun `the category types are an error when they can't be loaded`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(categoryTypes = flow { error("query failed") }))

        assertEquals(LoadState.Error, viewModel.state.value.categoryTypes)
        assertNull(viewModel.state.value.type)
    }

    @Test
    fun `a new category's type starts as expense once the category types load`() = runTest {
        val viewModel = viewModel(Route.NewCategory)

        fixture.connect(repository())

        assertEquals(expense, viewModel.state.value.type)
    }

    @Test
    fun `onTypeChange updates the type`() {
        val viewModel = viewModel()

        viewModel.onTypeChange(income)

        assertEquals(income, viewModel.state.value.type)
    }

    @Test
    fun `a type chosen before the category types load is kept`() = runTest {
        val viewModel = viewModel()
        viewModel.onTypeChange(income)

        fixture.connect(repository())

        assertEquals(income, viewModel.state.value.type)
    }

    @Test
    fun `the parent categories are loading until a repository is connected`() {
        assertEquals(LoadState.Loading, viewModel().state.value.parentCategories)
    }

    @Test
    fun `the parent categories are all the categories by path, each after its parent`() = runTest {
        val utilities = Category(name = "utilities", type = expense)
        val electric = Category(name = "Electric", parentId = utilities.id, type = expense)
        val salary = Category(name = "Salary", type = income)
        val viewModel = viewModel()

        fixture.connect(repository(categories = flowOf(listOf(utilities, electric, salary, existingCategory))))

        assertEquals(
            LoadState.Loaded(
                listOf(
                    CategoryPath(existingCategory),
                    CategoryPath(salary),
                    CategoryPath(utilities),
                    CategoryPath(electric, ancestors = listOf(utilities)),
                )
            ),
            viewModel.state.value.parentCategories,
        )
    }

    @Test
    fun `the parent categories leave out the category being edited and its subcategories`() = runTest {
        val utilities = Category(name = "Utilities", type = expense)
        val electric = Category(name = "Electric", parentId = utilities.id, type = expense)
        val peak = Category(name = "Peak", parentId = electric.id, type = expense)
        val water = Category(name = "Water", parentId = utilities.id, type = expense)
        val viewModel = viewModel(Route.CategorySettings(electric.id))

        fixture.connect(repository(categories = flowOf(listOf(utilities, electric, peak, water))))

        assertEquals(
            LoadState.Loaded(listOf(CategoryPath(utilities), CategoryPath(water, ancestors = listOf(utilities)))),
            viewModel.state.value.parentCategories,
        )
    }

    @Test
    fun `onParentNameChange matches a subcategory by its path`() = runTest {
        val utilities = Category(name = "Utilities", type = expense)
        val electric = Category(name = "Electric", parentId = utilities.id, type = expense)
        val viewModel = viewModel()
        fixture.connect(repository(categories = flowOf(listOf(utilities, electric))))

        viewModel.onParentNameChange("utilities : electric")

        assertEquals(CategoryPath(electric, ancestors = listOf(utilities)), viewModel.state.value.parent)
    }

    @Test
    fun `the parent categories follow changes to the categories`() = runTest {
        val categories = MutableStateFlow(listOf(existingCategory))
        val viewModel = viewModel()
        fixture.connect(repository(categories = categories))
        val salary = Category(name = "Salary", type = income)

        categories.value = listOf(existingCategory, salary)

        assertEquals(
            LoadState.Loaded(listOf(CategoryPath(existingCategory), CategoryPath(salary))),
            viewModel.state.value.parentCategories,
        )
    }

    @Test
    fun `the parent categories are an error when they can't be loaded`() = runTest {
        val viewModel = viewModel()

        fixture.connect(repository(categories = flow { error("query failed") }))

        assertEquals(LoadState.Error, viewModel.state.value.parentCategories)
    }

    @Test
    fun `a new category starts without a parent`() {
        val state = viewModel(Route.NewCategory).state.value

        assertEquals("", state.parentName)
        assertNull(state.parent)
    }

    @Test
    fun `an existing subcategory fills in its parent`() = runTest {
        val utilities = Category(name = "Utilities", type = expense)
        val electric = Category(name = "Electric", parentId = utilities.id, type = expense)
        val viewModel = viewModel(Route.CategorySettings(electric.id))

        fixture.connect(repository(categories = flowOf(listOf(utilities, electric))))

        assertEquals("Utilities", viewModel.state.value.parentName)
        assertEquals(CategoryPath(utilities), viewModel.state.value.parent)
    }

    @Test
    fun `an existing category fills in its parent by the parent's path`() = runTest {
        val utilities = Category(name = "Utilities", type = expense)
        val electric = Category(name = "Electric", parentId = utilities.id, type = expense)
        val peak = Category(name = "Peak", parentId = electric.id, type = expense)
        val viewModel = viewModel(Route.CategorySettings(peak.id))

        fixture.connect(repository(categories = flowOf(listOf(utilities, electric, peak))))

        assertEquals("Utilities : Electric", viewModel.state.value.parentName)
        assertEquals(CategoryPath(electric, ancestors = listOf(utilities)), viewModel.state.value.parent)
    }

    @Test
    fun `an existing top-level category has no parent`() = runTest {
        val viewModel = viewModel(Route.CategorySettings(existingCategory.id))

        fixture.connect(repository(categories = flowOf(listOf(existingCategory))))

        assertEquals("", viewModel.state.value.parentName)
        assertNull(viewModel.state.value.parent)
    }

    @Test
    fun `onParentNameChange matches a parent category by name, ignoring case and spaces`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(categories = flowOf(listOf(existingCategory))))

        viewModel.onParentNameChange(" groceries ")

        assertEquals(" groceries ", viewModel.state.value.parentName)
        assertEquals(CategoryPath(existingCategory), viewModel.state.value.parent)
    }

    @Test
    fun `onParentNameChange matches no parent for a blank or unknown name`() = runTest {
        val viewModel = viewModel()
        fixture.connect(repository(categories = flowOf(listOf(existingCategory))))

        viewModel.onParentNameChange("Groceries")
        viewModel.onParentNameChange("Gro")
        assertNull(viewModel.state.value.parent)

        viewModel.onParentNameChange("")
        assertNull(viewModel.state.value.parent)
    }

    @Test
    fun `a parent name typed before the parent categories load is matched once they do`() = runTest {
        val viewModel = viewModel()
        viewModel.onParentNameChange("Groceries")

        fixture.connect(repository(categories = flowOf(listOf(existingCategory))))

        assertEquals(CategoryPath(existingCategory), viewModel.state.value.parent)
    }

    @Test
    fun `onBackClick pops the category form route from the back stack`() {
        navigator.navigate { clear(); add(Route.CategoryList); add(Route.NewCategory) }

        viewModel().onBackClick()

        assertEquals(listOf(Route.CategoryList), navigator.backStack.value)
    }

    @Test
    fun `onBackClick doesn't pop another screen after the user has left`() {
        navigator.navigate { clear(); add(Route.CategoryList) }

        viewModel().onBackClick()

        assertEquals(listOf(Route.CategoryList), navigator.backStack.value)
    }

    @Test
    fun `onBackClick is ignored while saving`() = runTest {
        coEvery { createCategory(any(), any()) } coAnswers { CompletableDeferred<SaveCategoryResult>().await() }
        fixture.connect(repository())
        navigator.navigate { clear(); add(Route.CategoryList); add(Route.NewCategory) }
        val viewModel = viewModel()
        viewModel.onSaveClick()

        viewModel.onBackClick()

        assertEquals(listOf(Route.CategoryList, Route.NewCategory), navigator.backStack.value)
    }

    @Test
    fun `onSaveClick passes the form's values to the use case`() = runTest {
        coEvery { createCategory(any(), any()) } returns SaveCategoryResult.Invalid(emptySet())
        val utilities = Category(name = "Utilities", type = expense)
        fixture.connect(repository(categories = flowOf(listOf(utilities))))
        val viewModel = viewModel()
        viewModel.onNameChange("Electric")
        viewModel.onTypeChange(expense)
        viewModel.onParentNameChange("Utilities")
        viewModel.onMemoChange("Monthly bill.")

        viewModel.onSaveClick()

        coVerify {
            createCategory(
                any(),
                CategoryInput(
                    name = "Electric",
                    categoryType = expense,
                    parentName = "Utilities",
                    parent = utilities,
                    memo = "Monthly bill.",
                )
            )
        }
    }

    @Test
    fun `onSaveClick saves to the open repository`() = runTest {
        coEvery { createCategory(any(), any()) } returns SaveCategoryResult.Invalid(emptySet())
        val repository = repository()
        fixture.connect(repository)
        val viewModel = viewModel()

        viewModel.onSaveClick()

        coVerify { createCategory(repository, any()) }
    }

    @Test
    fun `saving fails without an open repository`() = runTest {
        fixture.connect(repository())
        val viewModel = viewModel()
        fixture.controller.close()

        viewModel.onSaveClick()

        assertEquals(SaveState.Failed, viewModel.state.value.saveState)
        coVerify(exactly = 0) { createCategory(any(), any()) }
    }

    @Test
    fun `invalid fields are marked as errors when saving`() = runTest {
        coEvery { createCategory(any(), any()) } returns SaveCategoryResult.Invalid(
            setOf(
                CategoryInputError.BlankName,
                CategoryInputError.MissingCategoryType,
                CategoryInputError.UnknownParent,
            )
        )
        fixture.connect(repository())
        val viewModel = viewModel()

        viewModel.onSaveClick()

        val state = viewModel.state.value
        assertTrue(state.isNameError)
        assertTrue(state.isTypeError)
        assertTrue(state.isParentError)
        assertEquals(SaveState.Idle, state.saveState)
    }

    @Test
    fun `valid fields are not marked as errors when saving`() = runTest {
        coEvery { createCategory(any(), any()) } returns SaveCategoryResult.Invalid(setOf(CategoryInputError.BlankName))
        fixture.connect(repository())
        val viewModel = viewModel()

        viewModel.onSaveClick()

        assertTrue(viewModel.state.value.isNameError)
        assertFalse(viewModel.state.value.isTypeError)
        assertFalse(viewModel.state.value.isParentError)
    }

    @Test
    fun `entering a name clears the name error`() = runTest {
        coEvery { createCategory(any(), any()) } returns SaveCategoryResult.Invalid(setOf(CategoryInputError.BlankName))
        fixture.connect(repository())
        val viewModel = viewModel()
        viewModel.onSaveClick()

        viewModel.onNameChange(" ")
        assertTrue(viewModel.state.value.isNameError)

        viewModel.onNameChange("Groceries")
        assertFalse(viewModel.state.value.isNameError)
    }

    @Test
    fun `picking a type clears the type error`() = runTest {
        coEvery { createCategory(any(), any()) } returns
            SaveCategoryResult.Invalid(setOf(CategoryInputError.MissingCategoryType))
        fixture.connect(repository())
        val viewModel = viewModel()
        viewModel.onSaveClick()

        viewModel.onTypeChange(income)

        assertFalse(viewModel.state.value.isTypeError)
    }

    @Test
    fun `matching or clearing the parent clears the parent error`() = runTest {
        coEvery { createCategory(any(), any()) } returns
            SaveCategoryResult.Invalid(setOf(CategoryInputError.UnknownParent))
        fixture.connect(repository(categories = flowOf(listOf(existingCategory))))
        val viewModel = viewModel()
        viewModel.onParentNameChange("Unknown")
        viewModel.onSaveClick()

        viewModel.onParentNameChange("Gro")
        assertTrue(viewModel.state.value.isParentError)

        viewModel.onParentNameChange("Groceries")
        assertFalse(viewModel.state.value.isParentError)

        viewModel.onParentNameChange("Unknown")
        viewModel.onSaveClick()
        viewModel.onParentNameChange("")
        assertFalse(viewModel.state.value.isParentError)
    }

    @Test
    fun `the form is saving until the use case returns`() = runTest {
        val result = CompletableDeferred<SaveCategoryResult>()
        coEvery { createCategory(any(), any()) } coAnswers { result.await() }
        fixture.connect(repository())
        val viewModel = viewModel()

        viewModel.onSaveClick()
        assertEquals(SaveState.Saving, viewModel.state.value.saveState)

        result.complete(SaveCategoryResult.Failure(IllegalStateException("write failed")))
        assertEquals(SaveState.Failed, viewModel.state.value.saveState)
    }

    @Test
    fun `onSaveClick is ignored while already saving`() = runTest {
        coEvery { createCategory(any(), any()) } coAnswers { CompletableDeferred<SaveCategoryResult>().await() }
        fixture.connect(repository())
        val viewModel = viewModel()

        viewModel.onSaveClick()
        viewModel.onSaveClick()

        coVerify(exactly = 1) { createCategory(any(), any()) }
    }

    @Test
    fun `saving successfully pops the new category route from the back stack`() = runTest {
        coEvery { createCategory(any(), any()) } returns SaveCategoryResult.Success(existingCategory)
        navigator.navigate { clear(); add(Route.CategoryList); add(Route.NewCategory) }
        fixture.connect(repository())
        val viewModel = viewModel()

        viewModel.onSaveClick()

        assertEquals(listOf(Route.CategoryList), navigator.backStack.value)
    }

    @Test
    fun `a save that finishes after leaving the screen doesn't pop another screen`() = runTest {
        val result = CompletableDeferred<SaveCategoryResult>()
        coEvery { createCategory(any(), any()) } coAnswers { result.await() }
        navigator.navigate { clear(); add(Route.CategoryList); add(Route.NewCategory) }
        fixture.connect(repository())
        val viewModel = viewModel()

        viewModel.onSaveClick()
        navigator.navigate { clear(); add(Route.AccountList) }
        result.complete(SaveCategoryResult.Success(existingCategory))

        assertEquals(listOf(Route.AccountList), navigator.backStack.value)
    }

    @Test
    fun `a failed save can be retried`() = runTest {
        coEvery { createCategory(any(), any()) } returns
            SaveCategoryResult.Failure(IllegalStateException("write failed"))
        fixture.connect(repository())
        val viewModel = viewModel()
        viewModel.onSaveClick()
        assertEquals(SaveState.Failed, viewModel.state.value.saveState)

        viewModel.onSaveClick()

        coVerify(exactly = 2) { createCategory(any(), any()) }
    }

    @Test
    fun `onSaveClick is ignored until an existing category is loaded`() {
        val viewModel = viewModel(Route.CategorySettings(existingCategory.id))

        viewModel.onSaveClick()

        assertEquals(SaveState.Idle, viewModel.state.value.saveState)
        coVerify(exactly = 0) { updateCategory(any(), any(), any()) }
    }

    @Test
    fun `onSaveClick is ignored while the parent categories are loading`() = runTest {
        fixture.connect(repository(categories = MutableSharedFlow()))
        val viewModel = viewModel()

        viewModel.onSaveClick()

        assertFalse(viewModel.state.value.canSave)
        coVerify(exactly = 0) { createCategory(any(), any()) }
    }

    @Test
    fun `saving an existing category updates it with the form's values`() = runTest {
        coEvery { updateCategory(any(), any(), any()) } returns SaveCategoryResult.Success(existingCategory)
        navigator.navigate { clear(); add(Route.CategoryList); add(Route.CategorySettings(existingCategory.id)) }
        val viewModel = viewModel(Route.CategorySettings(existingCategory.id))
        fixture.connect(repository(categories = flowOf(listOf(existingCategory))))
        viewModel.onNameChange("Food")

        viewModel.onSaveClick()

        coVerify {
            updateCategory(
                any(),
                existingCategory.id,
                CategoryInput(
                    name = "Food",
                    categoryType = expense,
                    parentName = "",
                    parent = null,
                    memo = "Weekly shopping.",
                ),
            )
        }
        coVerify(exactly = 0) { createCategory(any(), any()) }
        assertEquals(listOf(Route.CategoryList), navigator.backStack.value)
    }

    @Test
    fun `saving a parent's path fails when the parent categories couldn't be loaded`() = runTest {
        fixture.connect(repository(categories = flow { error("query failed") }))
        val viewModel = viewModel()
        viewModel.onParentNameChange("Utilities")

        viewModel.onSaveClick()

        assertEquals(SaveState.Failed, viewModel.state.value.saveState)
        coVerify(exactly = 0) { createCategory(any(), any()) }
    }

    @Test
    fun `saving a top-level category works when the parent categories couldn't be loaded`() = runTest {
        coEvery { createCategory(any(), any()) } returns SaveCategoryResult.Invalid(emptySet())
        fixture.connect(repository(categories = flow { error("query failed") }))
        val viewModel = viewModel()

        viewModel.onSaveClick()

        coVerify(exactly = 1) { createCategory(any(), any()) }
    }
}
