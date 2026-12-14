package com.munzenberger.money.core.reconcile

import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.account.Statement
import com.munzenberger.money.data.api.account.StatementId
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

/** Validating the input and building the statement is covered by [ValidatedStatementInputTest]. */
class StartReconciliationUseCaseTest {

    private val newInput = StatementInput(
        id = null,
        accountId = AccountId(),
        closingDate = LocalDate(2026, 11, 30),
        startingBalance = "100",
        endingBalance = "125",
        isAmountOwed = false,
    )

    private val writer = mockk<MoneyWriter>(relaxUnitFun = true)
    private val repository = mockk<MoneyRepository> {
        coEvery { transaction<Unit>(any()) } answers { firstArg<MoneyWriter.() -> Unit>().invoke(writer) }
    }

    private val startReconciliation = StartReconciliationUseCase()

    @Test
    fun `adds a new statement when the input has no id`() = runTest {
        val result = startReconciliation(repository, newInput)

        val statement = slot<Statement>()
        verify { writer.add(capture(statement)) }
        verify(exactly = 0) { writer.update(any<Statement>()) }
        assertEquals(StartReconciliationResult.Success(statement.captured), result)
    }

    @Test
    fun `updates the saved statement when the input has its id`() = runTest {
        val statementId = StatementId()

        val result = startReconciliation(repository, newInput.copy(id = statementId))

        val statement = slot<Statement>()
        verify { writer.update(capture(statement)) }
        verify(exactly = 0) { writer.add(any<Statement>()) }
        assertEquals(statementId, statement.captured.id)
        assertEquals(StartReconciliationResult.Success(statement.captured), result)
    }

    @Test
    fun `invalid input is reported without writing`() = runTest {
        val result = startReconciliation(repository, newInput.copy(endingBalance = ""))

        assertEquals(StartReconciliationResult.Invalid(setOf(StatementInputError.InvalidEndingBalance)), result)
        coVerify(exactly = 0) { repository.transaction<Any?>(any()) }
    }

    @Test
    fun `fails when the saved statement no longer exists`() = runTest {
        val error = EntityNotFoundException("No statement")
        every { writer.update(any<Statement>()) } throws error

        val result = startReconciliation(repository, newInput.copy(id = StatementId()))

        assertIs<StartReconciliationResult.Failure>(result)
        assertSame(error, result.cause)
    }

    @Test
    fun `fails when the transaction throws`() = runTest {
        val error = IllegalStateException("write failed")
        coEvery { repository.transaction<Unit>(any()) } throws error

        val result = startReconciliation(repository, newInput)

        assertIs<StartReconciliationResult.Failure>(result)
        assertSame(error, result.cause)
    }
}
