package com.munzenberger.money.data.api.payee

import kotlinx.coroutines.flow.Flow

interface PayeeRepository {
    val payees: Flow<List<Payee>>

    /** Every payee, each with the date of its most recent transaction, or null if it has none. */
    val payeesWithLastTransactionDate: Flow<List<PayeeWithLastTransactionDate>>
}
