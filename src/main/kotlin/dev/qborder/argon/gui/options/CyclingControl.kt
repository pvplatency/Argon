package dev.qborder.argon.gui.options

import dev.qborder.argon.gui.SoundUtil
import dev.qborder.argon.gui.input.KeyCodes
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.HoverState
import dev.qborder.argon.gui.render.UIRenderer
import dev.qborder.argon.gui.screens.OptionRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component

class CyclingControl<T>(
    initial: T,
    private val options: List<T>,
    private val displayer: (T) -> String = { it.toString() }
) : AbstractControl<T>(initial) {
    private var index = options.indexOf(initial).coerceAtLeast(0)
    private val hover = HoverState()

    override fun render(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, focused: Boolean) {
        val btnW = OptionRenderer.CONTROL_WIDTH
        val btnH = OptionRenderer.CONTROL_BTN_HEIGHT
        val btnX = x + w - btnW - OptionRenderer.CONTROL_PADDING
        val btnY = y + (h - btnH) / 2
        hover.update(mouseX in btnX..(btnX + btnW) && mouseY in btnY..(btnY + btnH))
        val m = hover.multiplier()

        UIRenderer.fill(context, btnX, btnY, btnW, btnH, Colors.lerp(0xFF1E1E1E.toInt(), 0xFF2A2A2A.toInt(), m))
        UIRenderer.fill(context, btnX, btnY + btnH - 2, btnW, 2, Colors.lerp(Colors.ACCENT_DIM, Colors.ACCENT, m))

        val arrowPad = 12
        val innerW = (btnW - arrowPad * 2).coerceAtLeast(16)
        val text = UIRenderer.ellipsize(displayer(value), innerW)
        val textY = UIRenderer.textCenterY(btnY, btnH)
        UIRenderer.drawText(context, text, btnX + arrowPad + (innerW - UIRenderer.textWidth(text)) / 2, textY, Colors.lerp(Colors.FOREGROUND_DIM, Colors.FOREGROUND, m))

        val arrowColor = Colors.lerp(0xFF555555.toInt(), Colors.ACCENT, m)
        UIRenderer.drawText(context, "◀", btnX + 3, textY, arrowColor)
        UIRenderer.drawText(context, "▶", btnX + btnW - 10, textY, arrowColor)
    }

    override fun mouseClick(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, button: Int): Boolean {
        val btnW = OptionRenderer.CONTROL_WIDTH
        val btnH = OptionRenderer.CONTROL_BTN_HEIGHT
        val btnX = x + w - btnW - OptionRenderer.CONTROL_PADDING
        val btnY = y + (h - btnH) / 2
        if (mouseX in btnX..(btnX + btnW) && mouseY in btnY..(btnY + btnH)) {
            if (button == 0) index = (index + 1) % options.size
            else if (button == 1) index = (index - 1 + options.size) % options.size
            value = options[index]
            SoundUtil.playClick()
            notifyChange()
            return true
        }
        return false
    }

    override fun keyPress(keyCode: Int, scanCode: Int, modifiers: Int): Boolean = when (keyCode) {
        KeyCodes.RIGHT -> {
            index = (index + 1) % options.size
            value = options[index]
            SoundUtil.playClick()
            notifyChange()
            true
        }
        KeyCodes.LEFT -> {
            index = (index - 1 + options.size) % options.size
            value = options[index]
            SoundUtil.playClick()
            notifyChange()
            true
        }
        else -> false
    }

    override fun syncValue(newValue: T) {
        super.syncValue(newValue)
        index = options.indexOf(newValue).coerceAtLeast(0)
    }

    override fun getDisplayValue(): Component = Component.literal(displayer(value))
    override fun formatValue(value: T): Component = Component.literal(displayer(value))

    companion object {
        fun <T> of(initial: T, options: List<T>, displayer: (T) -> String = { it.toString() }): CyclingControl<T> =
            CyclingControl(initial, options, displayer)

        inline fun <reified E : Enum<E>> ofEnum(initial: E, noinline displayer: (E) -> String = { it.name }): CyclingControl<E> =
            of(initial, enumValues<E>().toList(), displayer)
    }
}
