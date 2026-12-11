package com.munzenberger.money.presentation.payees

/** The payee form, for adding a new payee or editing an existing one. */
data class PayeeSettingsUiState(
    val name: String = "",
    /** The payee's comments, saved as its memo. */
    val memo: String = "",
)
