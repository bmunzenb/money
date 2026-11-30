package com.munzenberger.money.core.transaction

import com.munzenberger.money.core.asResult
import com.munzenberger.money.core.requireFound
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.transaction.TransferEntry
import com.munzenberger.money.data.api.transaction.TransferEntryId
import kotlinx.coroutines.flow.Flow

class GetTransferEntryUseCase {
    operator fun invoke(
        repository: MoneyRepository,
        transferEntryId: TransferEntryId,
    ): Flow<Result<TransferEntry>> =
        repository.transferEntryById(transferEntryId)
            .asResult()
            .requireFound { "No transfer entry with id ${transferEntryId.value}" }
}
