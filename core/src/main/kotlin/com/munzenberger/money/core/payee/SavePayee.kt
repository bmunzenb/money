package com.munzenberger.money.core.payee

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.payee.Payee
import com.munzenberger.money.data.api.payee.PayeeId
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.cancellation.CancellationException

private val logger = Logger.getLogger("com.munzenberger.money.core.payee.SavePayee")

/**
 * Validates [input] and, if it's valid, writes it to this repository as the payee with [payeeId].
 * [write] writes the payee, in a transaction.
 */
internal suspend fun MoneyRepository.savePayee(
    input: PayeeInput,
    payeeId: PayeeId,
    write: MoneyWriter.(Payee) -> Unit,
): SavePayeeResult {
    val payee = when (val validated = input.validate(payeeId)) {
        is ValidatedPayeeInput.Invalid -> return SavePayeeResult.Invalid(validated.errors)
        is ValidatedPayeeInput.Valid -> validated.payee
    }

    return try {
        transaction { write(payee) }
        SavePayeeResult.Success(payee)
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        logger.log(Level.WARNING, "Failed to save the payee", e)
        SavePayeeResult.Failure(e)
    }
}
