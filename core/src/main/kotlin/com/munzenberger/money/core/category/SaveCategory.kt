package com.munzenberger.money.core.category

import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.MoneyWriter
import com.munzenberger.money.data.api.category.Category
import com.munzenberger.money.data.api.category.CategoryId
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.cancellation.CancellationException

private val logger = Logger.getLogger("com.munzenberger.money.core.category.SaveCategory")

/**
 * Validates [input] and, if it's valid, writes it to this repository as the category with [categoryId].
 * [write] writes the category, in a transaction.
 */
internal suspend fun MoneyRepository.saveCategory(
    input: CategoryInput,
    categoryId: CategoryId,
    write: MoneyWriter.(Category) -> Unit,
): SaveCategoryResult {
    val category = when (val validated = input.validate(categoryId)) {
        is ValidatedCategoryInput.Invalid -> return SaveCategoryResult.Invalid(validated.errors)
        is ValidatedCategoryInput.Valid -> validated.category
    }

    return try {
        transaction { write(category) }
        SaveCategoryResult.Success(category)
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        logger.log(Level.WARNING, "Failed to save the category", e)
        SaveCategoryResult.Failure(e)
    }
}
