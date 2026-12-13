package com.munzenberger.money.data.sqlite.register

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.register.CategoryRegisterEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Tests [SqliteRegisterRepository.registerEntriesForCategory]. */
class SqliteCategoryRegisterRepositoryTest {

    @Test
    fun `registerEntriesForCategory emits empty list for an unknown category`() = runTest {
        val fixture = createFixture()
        assertTrue(fixture.repository.registerEntriesForCategory(CategoryId()).first().isEmpty())
    }

    @Test
    fun `category register entry is mapped with its transaction's account, date and payee`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(name = "Checking")
        val payee = Payee(name = "Grocer").also { fixture.payees.add(it) }
        val groceries = fixture.createCategory("Groceries")
        val transaction = fixture.createTransaction(account, date = LocalDate(2024, 2, 3), payee = payee)
        val entry = fixture.addCategoryEntry(transaction, groceries, amount = -2500)

        val expected = CategoryRegisterEntry(
            transactionId = transaction.id,
            accountId = account.id,
            accountName = "Checking",
            date = LocalDate(2024, 2, 3),
            payeeId = payee.id,
            payeeName = "Grocer",
            categoryEntryId = entry.id,
            categoryId = groceries.id,
            categoryName = "Groceries",
            ancestorCategoryNames = emptyList(),
            amount = Money(-2500),
        )
        assertEquals(listOf(expected), fixture.register(groceries))
    }

    @Test
    fun `category register includes entries in descendant categories but not in ancestors or siblings`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val auto = fixture.createCategory("Auto")
        val fuel = fixture.createCategory("Fuel", parent = auto)
        val premium = fixture.createCategory("Premium", parent = fuel)
        val repairs = fixture.createCategory("Repairs", parent = auto)
        val transaction = fixture.createTransaction(account)
        fixture.addCategoryEntry(transaction, auto, amount = -100, orderInTransaction = 0)
        fixture.addCategoryEntry(transaction, fuel, amount = -200, orderInTransaction = 1)
        fixture.addCategoryEntry(transaction, premium, amount = -300, orderInTransaction = 2)
        fixture.addCategoryEntry(transaction, repairs, amount = -400, orderInTransaction = 3)

        assertEquals(
            listOf(
                "Fuel" to listOf("Auto"),
                "Premium" to listOf("Auto", "Fuel"),
            ),
            fixture.register(fuel).map { it.categoryName to it.ancestorCategoryNames },
        )
    }

    @Test
    fun `category register entries from every account are ordered by date, creation, then order in transaction`() =
        runTest {
            val fixture = createFixture()
            val checkingAccount = fixture.createAccount(name = "Checking")
            val savings = fixture.createAccount(name = "Savings")
            val category = fixture.createCategory("Misc")

            val march = fixture.createTransaction(checkingAccount, date = LocalDate(2024, 3, 1))
            val marchEntry = fixture.addCategoryEntry(march, category, amount = -400)
            val jan1 = fixture.createTransaction(savings, date = LocalDate(2024, 1, 1))
            val jan1Second = fixture.addCategoryEntry(jan1, category, amount = -20, orderInTransaction = 1)
            val jan1First = fixture.addCategoryEntry(jan1, category, amount = -10, orderInTransaction = 0)
            val jan1Later = fixture.createTransaction(checkingAccount, date = LocalDate(2024, 1, 1))
            val jan1LaterEntry = fixture.addCategoryEntry(jan1Later, category, amount = -50)

            assertEquals(
                listOf(jan1First.id, jan1Second.id, jan1LaterEntry.id, marchEntry.id),
                fixture.register(category).map { it.categoryEntryId },
            )
        }

    @Test
    fun `category register ends a parent cycle instead of repeating it`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount()
        val a = fixture.createCategory("A")
        val b = fixture.createCategory("B", parent = a)
        val c = fixture.createCategory("C", parent = b)
        fixture.categories.update(a.copy(parentId = c.id))
        val transaction = fixture.createTransaction(account)
        val aEntry = fixture.addCategoryEntry(transaction, a, amount = -100, orderInTransaction = 0)
        val bEntry = fixture.addCategoryEntry(transaction, b, amount = -200, orderInTransaction = 1)
        val cEntry = fixture.addCategoryEntry(transaction, c, amount = -300, orderInTransaction = 2)

        assertEquals(listOf(aEntry.id, bEntry.id, cEntry.id), fixture.register(a).map { it.categoryEntryId })
    }

    @Test
    fun `category register reflects later entries and renamed accounts, payees and ancestor categories`() = runTest {
        val fixture = createFixture()
        val account = fixture.createAccount(name = "Checking")
        val payee = Payee(name = "Grocer").also { fixture.payees.add(it) }
        val food = fixture.createCategory("Food")
        val groceries = fixture.createCategory("Groceries", parent = food)
        val transaction = fixture.createTransaction(account, payee = payee)
        val flow = fixture.repository.registerEntriesForCategory(groceries.id)
        assertTrue(flow.first().isEmpty())

        fixture.addCategoryEntry(transaction, groceries, amount = -100)
        assertEquals(Money(-100), flow.first().single().amount)

        fixture.accounts.update(account.copy(name = "Main"))
        fixture.payees.update(payee.copy(name = "Market"))
        fixture.categories.update(food.copy(name = "Household"))
        val entry = flow.first().single()
        assertEquals("Main", entry.accountName)
        assertEquals("Market", entry.payeeName)
        assertEquals(listOf("Household"), entry.ancestorCategoryNames)
    }
}
