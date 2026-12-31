package dev.qborder.argon.gui.options

import dev.qborder.argon.gui.SoundUtil
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.HoverState
import dev.qborder.argon.gui.render.UIRenderer
import dev.qborder.argon.gui.screens.OptionRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import kotlin.math.max

class ActionControl(
    private val labelProvider: () -> Component,
    private val onClick: () -> Unit
) : AbstractControl<Boolean>(false) {
    constructor(label: Component, onClick: () -> Unit) : this({ label }, onClick)

    private val hover = HoverState()
    private val currentLabel: Component get() = labelProvider()

    override fun render(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, focused: Boolean) {
        val label = currentLabel
        val btnW = max(UIRenderer.textWidth(label) + BTN_PADDING * 2, MIN_BTN_WIDTH)
        val btnH = OptionRenderer.CONTROL_BTN_HEIGHT
        val btnX = x + w - btnW - OptionRenderer.CONTROL_PADDING
        val btnY = y + (h - btnH) / 2
        hover.update(mouseX in btnX..(btnX + btnW) && mouseY in btnY..(btnY + btnH))
        val m = hover.multiplier()

        UIRenderer.fill(context, btnX, btnY, btnW, btnH, Colors.lerp(0xFF1E1E1E.toInt(), 0xFF2A2A2A.toInt(), m))
        UIRenderer.fill(context, btnX, btnY + btnH - 2, btnW, 2, Colors.lerp(Colors.ACCENT_DIM, Colors.ACCENT, m))
        UIRenderer.drawText(
            context,
            label,
            btnX + (btnW - UIRenderer.textWidth(label)) / 2,
            UIRenderer.textCenterY(btnY, btnH),
            Colors.lerp(Colors.FOREGROUND_DIM, Colors.FOREGROUND, m)
        )
    }

    override fun mouseClick(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, button: Int): Boolean {
        if (button != 0) return false
        val label = currentLabel
        val btnW = max(UIRenderer.textWidth(label) + BTN_PADDING * 2, MIN_BTN_WIDTH)
        val btnH = OptionRenderer.CONTROL_BTN_HEIGHT
        val btnX = x + w - btnW - OptionRenderer.CONTROL_PADDING
        val btnY = y + (h - btnH) / 2
        if (mouseX in btnX..(btnX + btnW) && mouseY in btnY..(btnY + btnH)) {
            SoundUtil.playClick()
            onClick()
            return true
        }
        return false
    }

    override fun getDisplayValue(): Component = currentLabel
    override fun formatValue(value: Boolean): Component = currentLabel

    companion object {
        private const val BTN_PADDING = 10
        private const val MIN_BTN_WIDTH = 50
        fun of(label: Component, onClick: () -> Unit): ActionControl = ActionControl(label, onClick)
        fun dynamic(labelProvider: () -> Component, onClick: () -> Unit): ActionControl = ActionControl(labelProvider, onClick)
    }
}
