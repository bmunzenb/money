package com.munzenberger.money.presentation.categories

import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.navigation.Route
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CategorySettingsViewModelTest {

    private val navigator = Navigator()

    private fun viewModel(route: Route.CategoryFormRoute = Route.NewCategory) =
        CategorySettingsViewModel(route, navigator)

    @Test
    fun `a new category isn't editing`() {
        assertFalse(viewModel(Route.NewCategory).state.value.isEditing)
    }

    @Test
    fun `category settings is editing`() {
        assertTrue(viewModel(Route.CategorySettings(CategoryId())).state.value.isEditing)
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
}
