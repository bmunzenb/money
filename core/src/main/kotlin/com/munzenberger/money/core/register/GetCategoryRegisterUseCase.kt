package com.munzenberger.money.core.register

import com.munzenberger.money.core.asResult
import com.munzenberger.money.data.api.MoneyRepository
import com.munzenberger.money.data.api.category.CategoryId
import com.munzenberger.money.data.api.register.CategoryRegisterEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Returns a flow of the register entries of the repository's category with [CategoryId], from every account, in the
 * order the repository lists them, wrapped in a [Result] (see [asResult]). While the latest [includeSubcategories] is
 * true, they're the category entries in the category and in its subcategories; while it's false, only those in the
 * category itself. It emits again whenever the entries change.
 *
 * A new [includeSubcategories] refilters the entries already read, without reading them from the repository again.
 *
 * An unknown category, such as one that's been removed, has no entries.
 */
class GetCategoryRegisterUseCase {
    operator fun invoke(
        repository: MoneyRepository,
        categoryId: CategoryId,
        includeSubcategories: Flow<Boolean>,
    ): Flow<Result<List<CategoryRegisterEntry>>> =
        combine(
            repository.registerEntriesForCategory(categoryId),
            includeSubcategories,
        ) { entries, includeSubcategories ->
            if (includeSubcategories) entries else entries.filter { it.categoryId == categoryId }
        }.asResult()
}
