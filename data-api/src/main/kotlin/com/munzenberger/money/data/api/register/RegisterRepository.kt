package com.munzenberger.money.data.api.register

import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.payee.PayeeId
import kotlinx.coroutines.flow.Flow

interface RegisterRepository {
    fun registerEntriesForAccount(accountId: AccountId): Flow<List<AccountRegisterEntry>>

    /**
     * The category entries in the category with [categoryId] or any of its descendant categories, from every account,
     * ordered by their transaction's date, then by when their transaction was created, then by their order in the
     * transaction. Emits an empty list for an unknown category.
     */
    fun registerEntriesForCategory(categoryId: CategoryId): Flow<List<CategoryRegisterEntry>>

    /**
     * The transactions with the payee with [payeeId], from every account, each with its entries, ordered by their
     * date, then by when they were created. Emits an empty list for an unknown payee.
     */
    fun registerEntriesForPayee(payeeId: PayeeId): Flow<List<PayeeRegisterEntry>>
}
