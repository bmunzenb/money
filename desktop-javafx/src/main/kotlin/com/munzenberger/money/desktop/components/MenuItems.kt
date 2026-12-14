package com.munzenberger.money.desktop.components

import javafx.beans.binding.Bindings
import javafx.scene.control.MenuItem
import javafx.scene.control.SeparatorMenuItem

/**
 * A separator to put before [menuItems] in a menu, which shows only while at least one of them does, so a menu whose
 * items are hidden for some entries doesn't show a separator with nothing after it.
 */
fun separatorBefore(vararg menuItems: MenuItem): SeparatorMenuItem = SeparatorMenuItem().apply {
    visibleProperty().bind(
        Bindings.createBooleanBinding(
            { menuItems.any { it.isVisible } },
            *menuItems.map { it.visibleProperty() }.toTypedArray(),
        )
    )
}
