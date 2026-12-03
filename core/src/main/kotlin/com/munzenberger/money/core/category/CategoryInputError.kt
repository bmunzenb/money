package com.munzenberger.money.core.category

/** Why a [CategoryInput] can't be saved. Each error is for a single field. */
enum class CategoryInputError {
    BlankName,
    MissingCategoryType,
    /** A parent category was named, but it isn't an existing category. */
    UnknownParent,
}
