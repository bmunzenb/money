package com.munzenberger.money.core.payee

/** The values entered for a payee, as typed into the form. */
data class PayeeInput(
    val name: String,
    val memo: String,
)
