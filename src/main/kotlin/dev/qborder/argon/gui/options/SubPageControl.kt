package dev.qborder.argon.gui.options

import dev.qborder.argon.gui.SoundUtil
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.HoverState
import dev.qborder.argon.gui.render.UIRenderer
import dev.qborder.argon.gui.screens.OptionRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component

class SubPageControl(
    private val summary: () -> Component,
    private val onOpen: () -> Unit
) : AbstractControl<Boolean>(false) {
    private val hover = HoverState()

    override fun render(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, focused: Boolean) {
        val hovered = mouseX in x..(x + w) && mouseY in y..(y + h)
        hover.update(hovered)
        val m = hover.multiplier()

        val textY = UIRenderer.textCenterY(y, h)
        val chevronX = x + w - OptionRenderer.CONTROL_PADDING - 6
        val chevronColor = Colors.lerp(Colors.FOREGROUND_DIM, Colors.ACCENT, m)
        UIRenderer.drawText(context, "›", chevronX, textY, chevronColor)

        val sumText = summary()
        if (sumText.string.isNotEmpty()) {
            val sumW = UIRenderer.textWidth(sumText)
            val sumColor = Colors.lerp(Colors.FOREGROUND_DIM, Colors.FOREGROUND, m * 0.5f)
            UIRenderer.drawText(context, sumText, chevronX - sumW - 8, textY, sumColor)
        }
    }

    override fun mouseClick(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, button: Int): Boolean {
        if (button != 0) return false
        if (mouseX in x..(x + w) && mouseY in y..(y + h)) {
            SoundUtil.playClick()
            onOpen()
            return true
        }
        return false
    }

    override fun getDisplayValue(): Component = summary()
    override fun formatValue(value: Boolean): Component = summary()

    companion object {
        fun of(summary: () -> Component, onOpen: () -> Unit): SubPageControl =
            SubPageControl(summary, onOpen)
    }
}
