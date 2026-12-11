package com.munzenberger.money.data.api.payee

import kotlinx.datetime.LocalDate

/** A [payee], with the date of its most recent transaction, or null if it has none. */
data class PayeeWithLastTransactionDate(
    val payee: Payee,
    val lastTransactionDate: LocalDate?,
)
