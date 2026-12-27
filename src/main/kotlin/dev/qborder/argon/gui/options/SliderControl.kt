package dev.qborder.argon.gui.options

import dev.qborder.argon.gui.SoundUtil
import dev.qborder.argon.gui.input.KeyCodes
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.HoverState
import dev.qborder.argon.gui.render.UIRenderer
import dev.qborder.argon.gui.screens.OptionRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt

class SliderControl(
    initial: Int,
    private val min: Int,
    private val max: Int,
    private val step: Int = 1,
    private val formatter: (Int) -> String = { it.toString() },
    private val variant: SliderVariant = SliderVariant.DEFAULT
) : AbstractControl<Int>(initial) {
    private var dragging = false
    private val hover = HoverState()
    private val sliderW = if (variant == SliderVariant.BAR) BAR_WIDTH else OptionRenderer.CONTROL_WIDTH

    override fun render(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, focused: Boolean) {
        val sliderX = x + w - sliderW - OptionRenderer.CONTROL_PADDING
        hover.update((mouseX in sliderX..(sliderX + sliderW) && mouseY in y..(y + h)) || dragging)
        val m = hover.multiplier()
        val progress = ((value - min).toFloat() / (max - min).toFloat()).coerceIn(0f, 1f)
        val fillW = (sliderW * progress).toInt()

        when (variant) {
            SliderVariant.DEFAULT -> renderDefault(context, sliderX, y, h, m, fillW)
            SliderVariant.BAR -> renderBar(context, sliderX, y, h, m, fillW)
        }

        val valueText = formatter(value)
        UIRenderer.drawText(
            context,
            valueText,
            sliderX - UIRenderer.textWidth(valueText) - OptionRenderer.CONTROL_PADDING,
            UIRenderer.textCenterY(y, h),
            Colors.lerp(Colors.FOREGROUND_DIM, Colors.ACCENT, m)
        )
    }

    private fun renderDefault(context: GuiGraphicsExtractor, sliderX: Int, y: Int, h: Int, m: Float, fillW: Int) {
        val trackY = y + h / 2
        UIRenderer.fill(context, sliderX, trackY, sliderW, 2, Colors.lerp(0xFF2A2A2A.toInt(), 0xFF3A3A3A.toInt(), m))
        UIRenderer.fill(context, sliderX, trackY, fillW, 2, Colors.lerp(Colors.ACCENT_DIM, Colors.ACCENT, m))
        val thumbR = if (dragging) 5 else 4
        val thumbX = sliderX + fillW
        val thumbColor = if (dragging) Colors.FOREGROUND else Colors.lerp(Colors.FOREGROUND_DIM, Colors.FOREGROUND, m)
        UIRenderer.fill(context, thumbX - thumbR, trackY - thumbR + 1, thumbR * 2, thumbR * 2, thumbColor)
    }

    private fun renderBar(context: GuiGraphicsExtractor, sliderX: Int, y: Int, h: Int, m: Float, fillW: Int) {
        val barH = 8
        val barY = y + (h - barH) / 2
        UIRenderer.fill(context, sliderX, barY, sliderW, barH, Colors.lerp(0xFF1E1E1E.toInt(), 0xFF2A2A2A.toInt(), m))
        UIRenderer.drawBorder(context, sliderX, barY, sliderW, barH, Colors.lerp(Colors.BORDER, Colors.BORDER_LIGHT, m))
        if (fillW > 2) {
            UIRenderer.fill(context, sliderX + 1, barY + 1, fillW - 2, barH - 2, Colors.lerp(Colors.ACCENT_DIM, Colors.ACCENT, m))
        }
    }

    override fun mouseClick(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, button: Int): Boolean {
        if (button != 0) return false
        val sx = x + w - sliderW - OptionRenderer.CONTROL_PADDING
        if (mouseX in sx..(sx + sliderW) && mouseY in y..(y + h)) {
            dragging = true
            SoundUtil.playClickQuiet()
            updateValue(mouseX, sx)
            return true
        }
        return false
    }

    override fun mouseDrag(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, deltaX: Double, deltaY: Double): Boolean {
        if (!dragging) return false
        updateValue(mouseX, x + w - sliderW - OptionRenderer.CONTROL_PADDING)
        return true
    }

    override fun mouseRelease(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, button: Int): Boolean {
        if (dragging && button == 0) {
            dragging = false
            return true
        }
        return false
    }

    override fun keyPress(keyCode: Int, scanCode: Int, modifiers: Int): Boolean = when (keyCode) {
        KeyCodes.RIGHT -> { value = (value + step).coerceAtMost(max); notifyChange(); true }
        KeyCodes.LEFT -> { value = (value - step).coerceAtLeast(min); notifyChange(); true }
        else -> false
    }

    override fun renderedWidth(): Int = sliderW + OptionRenderer.CONTROL_PADDING + UIRenderer.textWidth(formatter(value))

    override fun getDisplayValue(): Component = Component.literal(formatter(value))
    override fun formatValue(value: Int): Component = Component.literal(formatter(value))

    private fun updateValue(mouseX: Int, sliderX: Int) {
        val progress = ((mouseX - sliderX).toFloat() / sliderW).coerceIn(0f, 1f)
        val rawValue = min + (progress * (max - min))
        val steppedValue = ((rawValue / step).roundToInt() * step).coerceIn(min, max)
        if (steppedValue != value) {
            value = steppedValue
            notifyChange()
        }
    }

    companion object {
        private const val BAR_WIDTH = 80

        fun of(initial: Int, min: Int, max: Int, step: Int = 1, formatter: (Int) -> String = { it.toString() }): SliderControl =
            SliderControl(initial, min, max, step, formatter)

        fun bar(initial: Int, min: Int, max: Int, step: Int = 1, formatter: (Int) -> String = { it.toString() }): SliderControl =
            SliderControl(initial, min, max, step, formatter, SliderVariant.BAR)

        fun percentage(initial: Int, step: Int = 5): SliderControl =
            SliderControl(initial, 0, 100, step, { "$it%" }, SliderVariant.BAR)

        fun range(initial: Int, min: Int, max: Int): SliderControl = of(initial, min, max, 1)
    }
}
