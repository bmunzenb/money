package com.munzenberger.money.desktop

/** Whether the app is running on macOS, whose conventions differ, e.g. in its menus and window titles. */
val isMacOs: Boolean = System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)
