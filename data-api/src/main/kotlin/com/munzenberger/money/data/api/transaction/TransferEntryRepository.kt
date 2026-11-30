package com.munzenberger.money.data.api.transaction

import kotlinx.coroutines.flow.Flow

interface TransferEntryRepository {
    /** Emits the transfer entry with [transferEntryId], or null if there's none, again whenever it changes. */
    fun transferEntryById(transferEntryId: TransferEntryId): Flow<TransferEntry?>

    fun transferEntriesByTransactionId(transactionId: TransactionId): Flow<List<TransferEntry>>
}
