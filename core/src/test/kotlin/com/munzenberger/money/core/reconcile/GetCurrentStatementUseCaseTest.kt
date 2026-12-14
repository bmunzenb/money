package com.munzenberger.money.core.reconcile

import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.Account
import com.munzenberger.money.data.api.account.AccountClass
import com.munzenberger.money.data.api.account.AccountClassConstant
import com.munzenberger.money.data.api.account.AccountClassId
import com.munzenberger.money.data.api.account.AccountType
import com.munzenberger.money.data.api.account.AccountTypeConstant
import com.munzenberger.money.data.api.account.AccountTypeId
import com.munzenberger.money.data.api.account.Statement
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

class GetCurrentStatementUseCaseTest {

    private val checking = AccountType(
        id = AccountTypeId(2),
        accountClass = AccountClass(id = AccountClassId(1), value = AccountClassConstant.Asset),
        value = AccountTypeConstant.Checking,
    )

    private val account = Account(name = "Checking", accountType = checking, initialBalance = Money(10_000))

    private val today = LocalDate(2026, 12, 14)

    private val repository = mockk<MoneyRepository> {
        every { accountById(account.id) } returns flowOf(account)
    }

    private val getCurrentStatement = GetCurrentStatementUseCase(today = { today })

    private fun statement(closingDate: LocalDate, endingBalance: Long, isReconciled: Boolean) = Statement(
        accountId = account.id,
        closingDate = closingDate,
        startingBalance = Money(0),
        endingBalance = Money(endingBalance),
        isReconciled = isReconciled,
    )

    /** A new, unsaved statement for the account, closing today, with no ending balance. */
    private fun newStatement(startingBalance: Money) = CurrentStatement(
        id = null,
        accountId = account.id,
        closingDate = today,
        startingBalance = startingBalance,
        endingBalance = null,
    )

    private fun givenStatements(vararg statements: Statement) {
        every { repository.statementsByAccountId(account.id) } returns flowOf(statements.toList())
    }

    @Test
    fun `returns the unreconciled statement with the latest closing date`() = runTest {
        val older = statement(LocalDate(2026, 10, 31), 1_000, isReconciled = false)
        val latest = statement(LocalDate(2026, 11, 30), 2_000, isReconciled = false)
        val reconciled = statement(LocalDate(2026, 12, 1), 3_000, isReconciled = true)
        givenStatements(older, latest, reconciled)

        val result = getCurrentStatement(repository, account.id)

        val expected = CurrentStatement(
            id = latest.id,
            accountId = account.id,
            closingDate = latest.closingDate,
            startingBalance = latest.startingBalance,
            endingBalance = latest.endingBalance,
        )
        assertEquals(Result.success(expected), result)
    }

    @Test
    fun `returns a new statement starting at the latest reconciled ending balance when all are reconciled`() =
        runTest {
            givenStatements(
                statement(LocalDate(2026, 11, 30), 2_000, isReconciled = true),
                statement(LocalDate(2026, 10, 31), 1_000, isReconciled = true),
            )

            val result = getCurrentStatement(repository, account.id)

            assertEquals(Result.success(newStatement(startingBalance = Money(2_000))), result)
        }

    @Test
    fun `returns a new statement starting at the account's initial balance when it has none`() = runTest {
        givenStatements()

        val result = getCurrentStatement(repository, account.id)

        assertEquals(Result.success(newStatement(startingBalance = account.initialBalance)), result)
    }

    @Test
    fun `doesn't save the new statement`() = runTest {
        givenStatements()

        getCurrentStatement(repository, account.id)

        coVerify(exactly = 0) { repository.transaction<Any?>(any()) }
    }

    @Test
    fun `returns a not-found failure when there are no statements and no such account`() = runTest {
        givenStatements()
        every { repository.accountById(account.id) } returns flowOf(null)

        val result = getCurrentStatement(repository, account.id)

        assertIs<EntityNotFoundException>(result.exceptionOrNull())
    }

    @Test
    fun `a failed read is returned as a failure`() = runTest {
        val error = IllegalStateException("read failed")
        every { repository.statementsByAccountId(account.id) } returns flow { throw error }

        val result = getCurrentStatement(repository, account.id)

        assertSame(error, result.exceptionOrNull())
    }
}
