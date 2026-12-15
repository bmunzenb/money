package com.munzenberger.money.data.api.account

import kotlinx.coroutines.flow.Flow

interface StatementRepository {
    /** The statement with [statementId], or null if there's none, such as after it's removed. */
    fun statementById(statementId: StatementId): Flow<Statement?>

    /** The statements of the account with [accountId], in no particular order. */
    fun statementsByAccountId(accountId: AccountId): Flow<List<Statement>>
}
