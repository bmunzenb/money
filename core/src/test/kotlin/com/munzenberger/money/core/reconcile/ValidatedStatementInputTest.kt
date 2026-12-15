package com.munzenberger.money.core.reconcile

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.account.Statement
import com.munzenberger.money.data.api.account.StatementId
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ValidatedStatementInputTest {

    private val statementId = StatementId()

    private val validInput = StatementInput(
        id = null,
        accountId = AccountId(),
        closingDate = LocalDate(2026, 11, 30),
        startingBalance = "100.00",
        endingBalance = "125.00",
        isAmountOwed = false,
    )

    private val defaultLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun tearDown() {
        Locale.setDefault(defaultLocale)
    }

    private fun StatementInput.validStatement() =
        assertIs<ValidatedStatementInput.Valid>(validate(statementId)).statement

    private fun StatementInput.errors() =
        assertIs<ValidatedStatementInput.Invalid>(validate(statementId)).errors

    @Test
    fun `a valid input is the unreconciled statement with the given id`() {
        val expected = Statement(
            id = statementId,
            accountId = validInput.accountId,
            closingDate = validInput.closingDate,
            startingBalance = Money(10_000),
            endingBalance = Money(12_500),
            isReconciled = false,
        )
        assertEquals(expected, validInput.validStatement())
    }

    @Test
    fun `balances owed are negated`() {
        val statement = validInput.copy(isAmountOwed = true).validStatement()

        assertEquals(Money(-10_000), statement.startingBalance)
        assertEquals(Money(-12_500), statement.endingBalance)
    }

    @Test
    fun `blank balances are invalid`() {
        val errors = validInput.copy(startingBalance = " ", endingBalance = "").errors()

        assertEquals(
            setOf(StatementInputError.InvalidStartingBalance, StatementInputError.InvalidEndingBalance),
            errors,
        )
    }

    @Test
    fun `a balance that isn't an amount is invalid`() {
        assertEquals(
            setOf(StatementInputError.InvalidStartingBalance),
            validInput.copy(startingBalance = "abc").errors(),
        )
        assertEquals(
            setOf(StatementInputError.InvalidEndingBalance),
            validInput.copy(endingBalance = "12.5x").errors(),
        )
    }

    @Test
    fun `a balance that can't be negated is invalid`() {
        val errors = validInput.copy(endingBalance = "-92233720368547758.08").errors()

        assertEquals(setOf(StatementInputError.InvalidEndingBalance), errors)
    }
}
