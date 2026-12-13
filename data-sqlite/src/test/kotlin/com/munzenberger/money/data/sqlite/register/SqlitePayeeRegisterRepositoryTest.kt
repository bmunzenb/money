package com.munzenberger.money.data.sqlite.register

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.payee.PayeeId
import com.munzenberger.money.data.api.register.PayeeRegisterEntry
import com.munzenberger.money.data.api.register.RegisterTransactionEntry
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
    fun `payee register entry is mapped with its transaction's account and date, and its entries and their sum`() =
        runTest {
            val fixture = createFixture()
            val account = fixture.createAccount(name = "Checking")
            val savings = fixture.createAccount(name = "Savings")
            val payee = fixture.createPayee("Grocer")
            val food = fixture.createCategory("Food")
            val groceries = fixture.createCategory("Groceries", parent = food)
            val household = fixture.createCategory("Household")
            val transaction = fixture.createTransaction(account, date = LocalDate(2024, 2, 3), payee = payee)
            val transfer = fixture.addTransferEntry(transaction, savings, amount = 1000, orderInTransaction = 2)
            val second = fixture.addCategoryEntry(transaction, household, amount = -700, orderInTransaction = 1)
            val first = fixture.addCategoryEntry(transaction, groceries, amount = -2500, orderInTransaction = 0)

            val expected = PayeeRegisterEntry(
                transactionId = transaction.id,
                accountId = account.id,
                accountName = "Checking",
                date = LocalDate(2024, 2, 3),
                payeeId = payee.id,
                payeeName = "Grocer",
                amount = Money(-2200),
                entries = listOf(
                    RegisterTransactionEntry.Category(
                        categoryEntryId = first.id,
                        categoryId = groceries.id,
                        categoryName = "Groceries",
                        ancestorCategoryNames = listOf("Food"),
                        amount = Money(-2500),
                    ),
                    RegisterTransactionEntry.Category(
                        categoryEntryId = second.id,
                        categoryId = household.id,
                        categoryName = "Household",
                        ancestorCategoryNames = emptyList(),
                        amount = Money(-700),
                    ),
                    RegisterTransactionEntry.Transfer(
                        transferEntryId = transfer.id,
                        accountId = savings.id,
                        accountName = "Savings",
                        amount = Money(1000),
                    ),
                ),
            )
            assertEquals(listOf(expected), fixture.register(payee))
        }

    @Test
    fun `payee register entry for a transaction without entries has no entries and zero amount`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val payee = fixture.createPayee("Grocer")
        fixture.createTransaction(account, payee = payee)

        val entry = fixture.register(payee).single()
        assertEquals(emptyList(), entry.entries)
        assertEquals(Money(0), entry.amount)
    }

    @Test
    fun `payee register entries have only their own transaction's entries, not other payees'`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val savings = fixture.createAccount(name = "Savings")
        val payee = fixture.createPayee("Grocer")
        val other = fixture.createPayee("Utility")
        val groceries = fixture.createCategory("Groceries")
        val first = fixture.createTransaction(account, date = LocalDate(2024, 1, 1), payee = payee)
        val second = fixture.createTransaction(account, date = LocalDate(2024, 1, 2), payee = payee)
        val otherTransaction = fixture.createTransaction(account, date = LocalDate(2024, 1, 1), payee = other)
        val firstEntry = fixture.addCategoryEntry(first, groceries, amount = -100)
        val secondEntry = fixture.addTransferEntry(second, savings, amount = -200)
        fixture.addCategoryEntry(otherTransaction, groceries, amount = -300)
        fixture.addTransferEntry(otherTransaction, savings, amount = -400, orderInTransaction = 1)

        val register = fixture.register(payee)
        assertEquals(
            listOf(listOf<Any>(firstEntry.id), listOf<Any>(secondEntry.id)),
            register.map { entry ->
                entry.entries.map {
                    when (it) {
                        is RegisterTransactionEntry.Category -> it.categoryEntryId
                        is RegisterTransactionEntry.Transfer -> it.transferEntryId
                    }
                }
            },
        )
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
    fun `payee register reflects later entries and renamed accounts, payees and categories`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(name = "Checking")
        val savings = fixture.createAccount(name = "Savings")
        val payee = fixture.createPayee("Grocer")
        val food = fixture.createCategory("Food")
        val groceries = fixture.createCategory("Groceries", parent = food)
        val transaction = fixture.createTransaction(account, payee = payee)
        val flow = fixture.repository.registerEntriesForPayee(payee.id)
        assertEquals(Money(0), flow.first().single().amount)

        fixture.addCategoryEntry(transaction, groceries, amount = -100, orderInTransaction = 0)
        fixture.addTransferEntry(transaction, savings, amount = -50, orderInTransaction = 1)
        assertEquals(Money(-150), flow.first().single().amount)

        fixture.accounts.update(account.copy(name = "Main"))
        fixture.accounts.update(savings.copy(name = "Reserve"))
        fixture.payees.update(payee.copy(name = "Market"))
        fixture.categories.update(groceries.copy(name = "Produce"))
        fixture.categories.update(food.copy(name = "Household"))
        val entry = flow.first().single()
        assertEquals("Main", entry.accountName)
        assertEquals("Market", entry.payeeName)
        val (category, transfer) = entry.entries
        assertEquals("Produce", (category as RegisterTransactionEntry.Category).categoryName)
        assertEquals(listOf("Household"), category.ancestorCategoryNames)
        assertEquals("Reserve", (transfer as RegisterTransactionEntry.Transfer).accountName)

        fixture.transactions.update(transaction.copy(payeeId = null))
        assertTrue(flow.first().isEmpty())
    }
}
