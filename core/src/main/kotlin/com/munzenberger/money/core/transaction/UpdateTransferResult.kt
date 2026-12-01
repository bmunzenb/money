package com.munzenberger.money.core.transaction

import com.munzenberger.money.data.api.transaction.TransferEntry

sealed interface UpdateTransferResult {
    data class Success(val transfer: TransferEntry) : UpdateTransferResult

    /** The input failed validation, so nothing was written. */
    data class Invalid(val errors: Set<TransferInputError>) : UpdateTransferResult

    /** The transfer couldn't be validated or written, such as when its transaction couldn't be read. */
    data class Failure(val cause: Throwable) : UpdateTransferResult
}
