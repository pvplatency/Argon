package dev.qborder.argon.gui.options

import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.UIRenderer
import dev.qborder.argon.gui.screens.OptionRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component

class InfoControl(initial: String) : AbstractControl<String>(initial) {
    override fun render(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, focused: Boolean) {
        UIRenderer.drawText(
            context,
            value,
            x + w - UIRenderer.textWidth(value) - OptionRenderer.CONTROL_PADDING,
            UIRenderer.textCenterY(y, h),
            Colors.FOREGROUND_DIM
        )
    }

    override fun mouseClick(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, button: Int) = false
    override fun getDisplayValue(): Component = Component.literal(value)
    override fun formatValue(value: String): Component = Component.literal(value)

    companion object {
        fun of(text: String): InfoControl = InfoControl(text)
    }
}
