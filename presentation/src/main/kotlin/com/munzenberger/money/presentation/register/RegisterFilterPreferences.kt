package com.munzenberger.money.presentation.register

import com.munzenberger.money.core.register.RegisterDateFilter
import com.munzenberger.money.core.register.RegisterStatusFilter
import com.munzenberger.money.presentation.preferences.PreferenceKey
import com.munzenberger.money.presentation.preferences.UserPreferences
import kotlinx.serialization.serializer

// Each filter has its own key, so a stored value that can no longer be read resets only that filter.
private val registerDateFilterKey = PreferenceKey("register.date.filter", RegisterDateFilter.AllDates, serializer())

private val registerStatusFilterKey =
    PreferenceKey("register.status.filter", RegisterStatusFilter.AllTransactions, serializer())

/** The date filter last selected on the register of the account these preferences are for (see forAccount). */
var UserPreferences.registerDateFilter: RegisterDateFilter
    get() = get(registerDateFilterKey)
    set(value) = set(registerDateFilterKey, value)

/** The status filter last selected on the register of the account these preferences are for (see forAccount). */
var UserPreferences.registerStatusFilter: RegisterStatusFilter
    get() = get(registerStatusFilterKey)
    set(value) = set(registerStatusFilterKey, value)
