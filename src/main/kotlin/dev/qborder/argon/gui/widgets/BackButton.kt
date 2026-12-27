package dev.qborder.argon.gui.widgets

import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.HoverState
import dev.qborder.argon.gui.render.UIRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component

class BackButton(
    private val panelX: () -> Int,
    private val panelY: () -> Int,
    private val headerH: () -> Int,
    private val title: () -> Component
) {
    private val hover = HoverState()
    private val x: Int get() = panelX() + 8
    private val y: Int get() = panelY() + 4
    private val text: String get() = "◀  " + title().string
    private val w: Int get() = UIRenderer.textWidth(text) + 8
    private val h: Int get() = headerH() - 8

    fun hitTest(mx: Int, my: Int): Boolean = mx >= x && mx < x + w && my >= y && my < y + h

    fun render(graphics: GuiGraphicsExtractor, textY: Int, mouseX: Int, mouseY: Int) {
        hover.update(hitTest(mouseX, mouseY))
        UIRenderer.drawText(graphics, text, x, textY, Colors.lerp(Colors.FOREGROUND_DIM, Colors.FOREGROUND, hover.multiplier()))
    }
}
