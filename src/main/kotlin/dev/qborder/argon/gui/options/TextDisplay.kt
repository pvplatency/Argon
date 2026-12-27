package dev.qborder.argon.gui.options

import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.UIRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component

class TextDisplay(private val display: () -> String) : AbstractControl<String>(display()) {
    override fun render(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, focused: Boolean) {
        val text = display()
        UIRenderer.drawText(context, text, x + w - UIRenderer.textWidth(text) - 8, UIRenderer.textCenterY(y, h), Colors.FOREGROUND_DIM)
    }

    override fun mouseClick(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, button: Int) = false
    override fun getDisplayValue(): Component = Component.literal(display())
    override fun formatValue(value: String): Component = Component.literal(value)

    companion object {
        fun of(display: () -> String): TextDisplay = TextDisplay(display)
    }
}
