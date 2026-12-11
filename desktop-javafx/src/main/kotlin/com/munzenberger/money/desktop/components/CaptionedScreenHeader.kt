package com.munzenberger.money.desktop.components

import javafx.geometry.Pos
import javafx.scene.Node
import javafx.scene.control.Label
import javafx.scene.layout.HBox
import javafx.scene.layout.VBox

/**
 * The header of a screen that shows one thing, such as an account's register: a [caption] naming what kind of thing
 * it is, above the content [show] gives it, usually a [ScreenHeading] with the thing's name. The caption shows
 * throughout, even while that content is a progress indicator or an error message, since the screen's kind is known
 * before the thing loads.
 */
class CaptionedScreenHeader(caption: String) : VBox() {
    private val content = HBox().apply {
        alignment = Pos.CENTER_LEFT
    }

    init {
        val captionLabel = Label(caption).apply {
            styleClass += "screen-heading-caption"
        }
        children.setAll(captionLabel, content)
    }

    /** Shows [node] below the caption, in place of what it showed before. */
    fun show(node: Node) {
        content.children.setAll(node)
    }
}
