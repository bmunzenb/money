package com.munzenberger.money.data.sqlite.category

import com.munzenberger.money.data.api.category.CategoryTypeConstant
import com.munzenberger.money.data.sqlite.createTestDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class SqliteCategoryTypeRepositoryTest {

    private fun createRepository(context: CoroutineDispatcher): SqliteCategoryTypeRepository {
        return SqliteCategoryTypeRepository(createTestDatabase(), context)
    }

    @Test
    fun `categoryTypes emits every seeded variant exactly once`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val values = repository.categoryTypes.first().map { it.value }
        assertEquals(CategoryTypeConstant.entries, values.sortedBy { it.ordinal })
    }
}
