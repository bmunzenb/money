package com.munzenberger.money.presentation

/** [repositoryName] is the open repository's name, for the window title, or `null` while none is open. */
data class AppUiState(
    val isRepositoryConnected: Boolean = false,
    val repositoryName: String? = null,
)
