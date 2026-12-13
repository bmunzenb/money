package com.munzenberger.money.data.sqlite.register

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.register.PayeeRegisterEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Tests [SqliteRegisterRepository.registerEntriesForPayee]. */
class SqlitePayeeRegisterRepositoryTest {

    @Test
    fun `registerEntriesForPayee emits empty list for an unknown payee`() = runTest {
        val fixture = createFixture()
        assertTrue(fixture.repository.registerEntriesForPayee(PayeeId()).first().isEmpty())
    }

    @Test
    fun `payee register entry is mapped with its transaction's account and date, and the sum of its entries`() =
        runTest {
            val fixture = createFixture()
            val account = fixture.createAccount(name = "Checking")
            val savings = fixture.createAccount(name = "Savings")
            val payee = fixture.createPayee("Grocer")
            val groceries = fixture.createCategory("Groceries")
            val household = fixture.createCategory("Household")
            val transaction = fixture.createTransaction(account, date = LocalDate(2024, 2, 3), payee = payee)
            fixture.addCategoryEntry(transaction, groceries, amount = -2500, orderInTransaction = 0)
            fixture.addCategoryEntry(transaction, household, amount = -700, orderInTransaction = 1)
            fixture.addTransferEntry(transaction, savings, amount = 1000, orderInTransaction = 2)

            val expected = PayeeRegisterEntry(
                transactionId = transaction.id,
                accountId = account.id,
                accountName = "Checking",
                date = LocalDate(2024, 2, 3),
                payeeId = payee.id,
                payeeName = "Grocer",
                amount = Money(-2200),
            )
            assertEquals(listOf(expected), fixture.register(payee))
        }

    @Test
    fun `payee register entry for a transaction without entries has zero amount`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val payee = fixture.createPayee("Grocer")
        fixture.createTransaction(account, payee = payee)

        assertEquals(listOf(Money(0)), fixture.register(payee).map { it.amount })
    }

    @Test
    fun `payee register includes only the payee's transactions, from every account, ordered by date then creation`() =
        runTest {
            val fixture = createFixture()
            val checkingAccount = fixture.createAccount(name = "Checking")
            val savings = fixture.createAccount(name = "Savings")
            val payee = fixture.createPayee("Grocer")
            val other = fixture.createPayee("Utility")

            val march = fixture.createTransaction(checkingAccount, date = LocalDate(2024, 3, 1), payee = payee)
            val jan1 = fixture.createTransaction(savings, date = LocalDate(2024, 1, 1), payee = payee)
            fixture.createTransaction(checkingAccount, date = LocalDate(2024, 1, 1), payee = other)
            fixture.createTransaction(checkingAccount, date = LocalDate(2024, 1, 1))
            val jan1Later = fixture.createTransaction(checkingAccount, date = LocalDate(2024, 1, 1), payee = payee)

            assertEquals(
                listOf(jan1.id, jan1Later.id, march.id),
                fixture.register(payee).map { it.transactionId },
            )
        }

    @Test
    fun `payee register reflects later entries and renamed accounts and payees`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(name = "Checking")
        val payee = fixture.createPayee("Grocer")
        val groceries = fixture.createCategory("Groceries")
        val transaction = fixture.createTransaction(account, payee = payee)
        val flow = fixture.repository.registerEntriesForPayee(payee.id)
        assertEquals(Money(0), flow.first().single().amount)

        fixture.addCategoryEntry(transaction, groceries, amount = -100)
        assertEquals(Money(-100), flow.first().single().amount)

        fixture.accounts.update(account.copy(name = "Main"))
        fixture.payees.update(payee.copy(name = "Market"))
        val entry = flow.first().single()
        assertEquals("Main", entry.accountName)
        assertEquals("Market", entry.payeeName)

        fixture.transactions.update(transaction.copy(payeeId = null))
        assertTrue(flow.first().isEmpty())
    }
}
