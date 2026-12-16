package com.munzenberger.money.data.api

import com.munzenberger.money.data.api.account.AccountRepository
import com.munzenberger.money.data.api.account.AccountTypeRepository
import com.munzenberger.money.data.api.account.StatementRepository
import com.munzenberger.money.data.api.bank.BankRepository
import com.munzenberger.money.data.api.category.CategoryRepository
import com.munzenberger.money.data.api.category.CategoryTypeRepository
import com.munzenberger.money.data.api.payee.PayeeRepository
import com.munzenberger.money.data.api.reconcile.ReconciliationRepository
import com.munzenberger.money.data.api.register.RegisterRepository
import com.munzenberger.money.data.api.transaction.CategoryEntryRepository
import com.munzenberger.money.data.api.transaction.TransactionRepository
import com.munzenberger.money.data.api.transaction.TransactionStatusRepository
import com.munzenberger.money.data.api.transaction.TransferEntryRepository
import java.io.Closeable

interface MoneyRepository : AccountRepository, AccountTypeRepository, StatementRepository, BankRepository,
    CategoryRepository, CategoryTypeRepository,
    PayeeRepository, CategoryEntryRepository, TransactionRepository, TransactionStatusRepository,
    TransferEntryRepository, RegisterRepository, ReconciliationRepository, Closeable {

    /** The database's name, for display, such as its file name without its extension. */
    val name: String

    /**
     * Runs [block] in a single database transaction, off the calling thread, and returns its result.
     * The writes in [block] are committed together when it returns, or rolled back together if it
     * throws.
     */
    suspend fun <R> transaction(block: MoneyWriter.() -> R): R
}
