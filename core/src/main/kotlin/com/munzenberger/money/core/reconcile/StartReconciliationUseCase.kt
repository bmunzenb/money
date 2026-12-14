package com.munzenberger.money.core.reconcile

import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.StatementId
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.cancellation.CancellationException

private val logger = Logger.getLogger("com.munzenberger.money.core.reconcile.StartReconciliationUseCase")

/**
 * Starts reconciling an account against the statement in a [StatementInput]: it validates the input and, if it's
 * valid, saves the statement's closing date and balances. It adds a new statement, with a new id, if the input has no
 * id, and otherwise updates the saved statement with that id, so resuming a reconciliation keeps any changes the user
 * made to them.
 *
 * The statement is always saved as unreconciled. It's marked reconciled only when reconciliation finishes, together
 * with its transactions.
 *
 * Returns a failure, which is logged, if the statement couldn't be written, including an [EntityNotFoundException] if
 * the input has an id but there's no statement with it, such as when it's been removed since it was read.
 */
class StartReconciliationUseCase {
    suspend operator fun invoke(repository: MoneyRepository, input: StatementInput): StartReconciliationResult {
        val statement = when (val validated = input.validate(input.id ?: StatementId())) {
            is ValidatedStatementInput.Invalid -> return StartReconciliationResult.Invalid(validated.errors)
            is ValidatedStatementInput.Valid -> validated.statement
        }

        return try {
            repository.transaction {
                if (input.id == null) add(statement) else update(statement)
            }
            StartReconciliationResult.Success(statement)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            logger.log(Level.WARNING, "Failed to start reconciliation", e)
            StartReconciliationResult.Failure(e)
        }
    }
}
