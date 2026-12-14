package com.munzenberger.money.core.reconcile

import com.munzenberger.money.data.api.EntityNotFoundException
import com.munzenberger.money.data.api.Money
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.account.AccountId
import com.munzenberger.money.data.api.account.Statement
import com.munzenberger.money.data.api.today
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.cancellation.CancellationException

private val logger = Logger.getLogger("com.munzenberger.money.core.reconcile.GetCurrentStatementUseCase")

/**
 * Returns the statement to reconcile next for the account with [AccountId]: its unreconciled statement with the
 * latest closing date.
 *
 * If all of the account's statements are reconciled, or it has none, it returns a new statement instead, without
 * adding anything to the repository, so a statement is only saved once [StartReconciliationUseCase] starts reconciling
 * it. The new statement has no id, since it isn't saved, and closes on [today]. Its starting balance is the ending
 * balance of the reconciled statement with the latest closing date, or the account's initial balance if it has no
 * statements. It has no ending balance, which the user enters.
 *
 * Returns a failure, which is logged, if the statements couldn't be read. If the account has no statements and
 * doesn't exist, the failure is an [EntityNotFoundException].
 */
class GetCurrentStatementUseCase(
    private val today: () -> LocalDate = { LocalDate.today() },
) {
    suspend operator fun invoke(repository: MoneyRepository, accountId: AccountId): Result<CurrentStatement> =
        try {
            val statements = repository.statementsByAccountId(accountId).first()
            val unreconciled = statements.filterNot { it.isReconciled }.maxByOrNull { it.closingDate }
            Result.success(
                if (unreconciled != null) {
                    CurrentStatement(
                        id = unreconciled.id,
                        accountId = unreconciled.accountId,
                        closingDate = unreconciled.closingDate,
                        startingBalance = unreconciled.startingBalance,
                        endingBalance = unreconciled.endingBalance,
                    )
                } else {
                    CurrentStatement(
                        id = null,
                        accountId = accountId,
                        closingDate = today(),
                        startingBalance = repository.nextStartingBalance(accountId, statements),
                        endingBalance = null,
                    )
                },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            logger.log(Level.WARNING, "Failed to get the current statement", e)
            Result.failure(e)
        }

    /**
     * The starting balance of the statement that follows [reconciled], the account's statements, which are all
     * reconciled.
     */
    private suspend fun MoneyRepository.nextStartingBalance(accountId: AccountId, reconciled: List<Statement>): Money =
        reconciled.maxByOrNull { it.closingDate }?.endingBalance
            ?: accountById(accountId).first()?.initialBalance
            ?: throw EntityNotFoundException("No account with id ${accountId.value}")
}
