package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.transaction.CategoryEntry
import com.munzenberger.money.data.api.transaction.Transaction
import com.munzenberger.money.data.api.transaction.TransactionId
import com.munzenberger.money.data.api.transaction.TransactionStatus
import com.munzenberger.money.data.api.transaction.TransactionStatusConstant
import com.munzenberger.money.data.api.transaction.TransactionStatusId
import com.munzenberger.money.data.api.transaction.TransferEntry
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class ValidatedTransactionInputTest {

    private val transactionId = TransactionId()
    private val accountId = AccountId()
    private val savingsId = AccountId()
    private val foodId = CategoryId()

    private val unreconciled = TransactionStatus(TransactionStatusId(1), TransactionStatusConstant.Unreconciled)
    private val reconciled = TransactionStatus(TransactionStatusId(3), TransactionStatusConstant.Reconciled)

    private val foodEntry = TransactionInput.Entry(
        target = TransactionEntryTarget.Category(foodId),
        amount = "12.34",
        memo = "",
    )
    private val savingsEntry = TransactionInput.Entry(
        target = TransactionEntryTarget.Transfer(savingsId),
        amount = "5",
        memo = "",
    )

    private val validInput = TransactionInput(
        accountId = accountId,
        payeeName = "",
        payee = null,
        date = LocalDate(2026, 11, 30),
        type = TransactionType.Increase,
        number = "",
        memo = "",
        isCleared = false,
        entries = listOf(foodEntry),
    )

    // The amounts are parsed for the default locale.
    private val defaultLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun tearDown() {
        Locale.setDefault(defaultLocale)
    }

    private fun TransactionInput.valid() = assertIs<ValidatedTransactionInput.Valid>(validate())

    private fun TransactionInput.errors() = assertIs<ValidatedTransactionInput.Invalid>(validate()).errors

    @Test
    fun `valid input becomes the transaction`() {
        val input = validInput.copy(number = " 1042 ", memo = " rent ")

        val transaction = input.valid().toTransaction(transactionId, reconciled)

        assertEquals(
            Transaction(
                id = transactionId,
                accountId = accountId,
                payeeId = null,
                date = LocalDate(2026, 11, 30),
                number = "1042",
                memo = "rent",
                status = reconciled,
            ),
            transaction,
        )
    }

    @Test
    fun `blank number and memo are left out`() {
        val transaction = validInput.copy(number = " ", memo = "").valid().toTransaction(transactionId, unreconciled)

        assertNull(transaction.number)
        assertNull(transaction.memo)
    }

    @Test
    fun `an existing payee is used`() {
        val payee = Payee(name = "Grocer")

        val valid = validInput.copy(payeeName = "Grocer", payee = payee).valid()

        assertEquals(payee.id, valid.toTransaction(transactionId, unreconciled).payeeId)
        assertNull(valid.newPayee)
    }

    @Test
    fun `a new payee name becomes a new payee`() {
        val valid = validInput.copy(payeeName = "  Grocer  ").valid()

        assertEquals("Grocer", valid.newPayee?.name)
        assertEquals(valid.newPayee?.id, valid.toTransaction(transactionId, unreconciled).payeeId)
    }

    @Test
    fun `a blank payee name is no payee`() {
        val valid = validInput.copy(payeeName = " ").valid()

        assertNull(valid.newPayee)
        assertNull(valid.toTransaction(transactionId, unreconciled).payeeId)
    }

    @Test
    fun `a category entry becomes a category entry`() {
        val input = validInput.copy(entries = listOf(foodEntry.copy(memo = " lunch ")))

        val entry = input.valid().toEntries(transactionId, unreconciled).single() as CategoryEntry

        assertEquals(
            CategoryEntry(
                id = entry.id,
                transactionId = transactionId,
                categoryId = foodId,
                amount = Money(1234),
                memo = "lunch",
                orderInTransaction = 0,
            ),
            entry,
        )
    }

    @Test
    fun `a transfer entry becomes a transfer entry`() {
        val transfer = savingsEntry.copy(memo = "move", savedTransfer = SavedTransfer(savingsId, "1042", reconciled))
        val input = validInput.copy(entries = listOf(transfer))

        val entry = input.valid().toEntries(transactionId, unreconciled).single() as TransferEntry

        assertEquals(
            TransferEntry(
                id = entry.id,
                transactionId = transactionId,
                accountId = savingsId,
                amount = Money(500),
                number = "1042",
                memo = "move",
                status = reconciled,
                orderInTransaction = 0,
            ),
            entry,
        )
    }

    @Test
    fun `a decrease negates the amounts`() {
        val input = validInput.copy(type = TransactionType.Decrease, entries = listOf(foodEntry, savingsEntry))

        val entries = input.valid().toEntries(transactionId, unreconciled)

        assertEquals(listOf(Money(-1234), Money(-500)), entries.map { it.amount })
    }

    @Test
    fun `the entries are ordered as the input's are`() {
        val input = validInput.copy(entries = listOf(savingsEntry, foodEntry))

        val entries = input.valid().toEntries(transactionId, unreconciled)

        assertEquals(listOf(0, 1), entries.map { it.orderInTransaction })
        assertEquals(listOf(TransferEntry::class, CategoryEntry::class), entries.map { it::class })
    }

    @Test
    fun `blank entry memos are left out`() {
        val input = validInput.copy(entries = listOf(foodEntry.copy(memo = " "), savingsEntry.copy(memo = "")))

        val entries = input.valid().toEntries(transactionId, unreconciled)

        assertEquals(listOf(null, null), entries.map { it.memo })
    }

    @Test
    fun `a new transfer gets the new transfer status and no number`() {
        val input = validInput.copy(entries = listOf(savingsEntry))

        val entry = input.valid().toEntries(transactionId, newTransferStatus = unreconciled).single() as TransferEntry

        assertEquals(unreconciled, entry.status)
        assertNull(entry.number)
    }

    @Test
    fun `a transfer moved to another account is a new transfer`() {
        val moved = savingsEntry.copy(savedTransfer = SavedTransfer(AccountId(), "1042", reconciled))
        val input = validInput.copy(entries = listOf(moved))

        val entry = input.valid().toEntries(transactionId, newTransferStatus = unreconciled).single() as TransferEntry

        assertEquals(savingsId, entry.accountId)
        assertEquals(unreconciled, entry.status)
        assertNull(entry.number)
    }

    @Test
    fun `a transfer changed to a category is a category entry`() {
        val changed = foodEntry.copy(savedTransfer = SavedTransfer(savingsId, "1042", reconciled))
        val input = validInput.copy(entries = listOf(changed))

        assertIs<CategoryEntry>(input.valid().toEntries(transactionId, unreconciled).single())
    }

    @Test
    fun `each entry gets a new id`() {
        val valid = validInput.valid()

        val first = valid.toEntries(transactionId, unreconciled).single() as CategoryEntry
        val second = valid.toEntries(transactionId, unreconciled).single() as CategoryEntry

        assertNotEquals(first.id, second.id)
    }

    @Test
    fun `no entries are invalid`() {
        assertEquals(setOf(TransactionInputError.NoEntries), validInput.copy(entries = emptyList()).errors())
    }

    @Test
    fun `a transfer to the transaction's own account is invalid`() {
        val input = validInput.copy(
            entries = listOf(foodEntry, savingsEntry.copy(target = TransactionEntryTarget.Transfer(accountId))),
        )

        assertEquals(setOf(TransactionInputError.TransferToOwnAccount(1)), input.errors())
    }

    @Test
    fun `a missing account is invalid`() {
        assertEquals(setOf(TransactionInputError.MissingAccount), validInput.copy(accountId = null).errors())
    }

    @Test
    fun `an entry without a category is invalid`() {
        val input = validInput.copy(entries = listOf(foodEntry, foodEntry.copy(target = null)))

        assertEquals(setOf(TransactionInputError.MissingEntryCategory(1)), input.errors())
    }

    @Test
    fun `an entry with an invalid amount is invalid`() {
        val input = validInput.copy(entries = listOf(foodEntry.copy(amount = "lots")))

        assertEquals(setOf(TransactionInputError.InvalidEntryAmount(0)), input.errors())
    }

    @Test
    fun `an entry with a blank amount is invalid`() {
        val input = validInput.copy(entries = listOf(foodEntry.copy(amount = " ")))

        assertEquals(setOf(TransactionInputError.InvalidEntryAmount(0)), input.errors())
    }

    @Test
    fun `an amount that can't be negated is invalid`() {
        // Long.MIN_VALUE cents, which has no positive counterpart.
        val amount = "-92,233,720,368,547,758.08"

        TransactionType.entries.forEach { type ->
            val input = validInput.copy(type = type, entries = listOf(foodEntry.copy(amount = amount)))

            assertEquals(setOf(TransactionInputError.InvalidEntryAmount(0)), input.errors(), "for $type")
        }
    }

    @Test
    fun `validationErrors is empty for valid input`() {
        assertEquals(emptySet(), validInput.validationErrors())
    }

    @Test
    fun `validationErrors reports why the input is invalid`() {
        val input = validInput.copy(
            accountId = null,
            entries = listOf(foodEntry.copy(target = null), foodEntry.copy(amount = "lots")),
        )

        assertEquals(
            setOf(
                TransactionInputError.MissingAccount,
                TransactionInputError.MissingEntryCategory(0),
                TransactionInputError.InvalidEntryAmount(1),
            ),
            input.validationErrors(),
        )
    }

    @Test
    fun `a total too large to fit in a Money is invalid`() {
        val entry = foodEntry.copy(amount = "50,000,000,000,000,000.00")
        val input = validInput.copy(entries = listOf(entry, entry))

        assertEquals(setOf(TransactionInputError.TotalOutOfRange), input.errors())
    }

    @Test
    fun `a decrease's total too large to fit in a Money is invalid`() {
        val entry = foodEntry.copy(amount = "50,000,000,000,000,000.00")
        val input = validInput.copy(type = TransactionType.Decrease, entries = listOf(entry, entry))

        assertEquals(setOf(TransactionInputError.TotalOutOfRange), input.errors())
    }

    @Test
    fun `a total that can't be negated is invalid`() {
        // Together they're Long.MIN_VALUE cents, which has no positive counterpart.
        val input = validInput.copy(
            type = TransactionType.Decrease,
            entries = listOf(
                foodEntry.copy(amount = "92,233,720,368,547,758.07"),
                foodEntry.copy(amount = "0.01"),
            ),
        )

        assertEquals(setOf(TransactionInputError.TotalOutOfRange), input.errors())
    }

    @Test
    fun `the largest total is valid`() {
        val input = validInput.copy(
            entries = listOf(
                foodEntry.copy(amount = "92,233,720,368,547,758.06"),
                foodEntry.copy(amount = "0.01"),
            ),
        )

        val entries = input.valid().toEntries(transactionId, unreconciled)

        assertEquals(listOf(Money(Long.MAX_VALUE - 1), Money(1)), entries.map { it.amount })
    }

    @Test
    fun `the total isn't checked while an amount is invalid`() {
        val input = validInput.copy(
            entries = listOf(foodEntry.copy(amount = "92,233,720,368,547,758.07"), foodEntry.copy(amount = "lots")),
        )

        assertEquals(setOf(TransactionInputError.InvalidEntryAmount(1)), input.errors())
    }

    @Test
    fun `every invalid field is reported`() {
        val input = validInput.copy(
            accountId = null,
            entries = listOf(foodEntry, TransactionInput.Entry(target = null, amount = "", memo = "")),
        )

        assertEquals(
            setOf(
                TransactionInputError.MissingAccount,
                TransactionInputError.MissingEntryCategory(1),
                TransactionInputError.InvalidEntryAmount(1),
            ),
            input.errors(),
        )
    }
}
