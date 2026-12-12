package com.munzenberger.money.data.sqlite.account

import com.munzenberger.money.data.api.account.AccountClassConstant
import com.munzenberger.money.data.api.account.AccountTypeConstant
import com.munzenberger.money.data.sqlite.createTestDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class SqliteAccountTypeRepositoryTest {

    private fun createRepository(context: CoroutineDispatcher): SqliteAccountTypeRepository {
        return SqliteAccountTypeRepository(createTestDatabase(), context)
    }

    @Test
    fun `accountTypes emits every seeded variant exactly once`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val values = repository.accountTypes.first().map { it.value }
        assertEquals(AccountTypeConstant.entries, values.sortedBy { it.ordinal })
    }

    @Test
    fun `accountTypes joins each variant to its class`() = runTest {
        val repository = createRepository(UnconfinedTestDispatcher(testScheduler))
        val classesByType = repository.accountTypes.first()
            .associate { it.value to it.accountClass.value }

        assertEquals(
            mapOf(
                AccountTypeConstant.Savings to AccountClassConstant.Asset,
                AccountTypeConstant.Checking to AccountClassConstant.Asset,
                AccountTypeConstant.Asset to AccountClassConstant.Asset,
                AccountTypeConstant.Cash to AccountClassConstant.Asset,
                AccountTypeConstant.Credit to AccountClassConstant.Liability,
                AccountTypeConstant.Loan to AccountClassConstant.Liability,
            ),
            classesByType,
        )
    }
}
