package dev.qborder.argon.gui.options

import dev.qborder.argon.gui.SoundUtil
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.HoverState
import dev.qborder.argon.gui.render.UIRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component

class TickBoxControl(
    initial: Boolean,
    private val variant: TickBoxVariant = TickBoxVariant.CHECKBOX
) : AbstractControl<Boolean>(initial) {
    private val hover = HoverState()
    private var toggleProgress = if (initial) 1f else 0f

    companion object {
        private const val BOX_SIZE = 16
        private const val BOX_PADDING = 8
        private const val CHECK_PADDING = 3
        private const val TOGGLE_W = 28
        private const val TOGGLE_H = 14
        private const val THUMB_SIZE = 10
        private const val THUMB_PADDING = 2

        fun of(initial: Boolean): TickBoxControl = TickBoxControl(initial)
        fun toggle(initial: Boolean): TickBoxControl = TickBoxControl(initial, TickBoxVariant.TOGGLE)
    }

    override fun render(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, focused: Boolean) {
        when (variant) {
            TickBoxVariant.CHECKBOX -> renderCheckbox(context, x, y, w, h, mouseX, mouseY)
            TickBoxVariant.TOGGLE -> renderToggle(context, x, y, w, h, mouseX, mouseY)
        }
    }

    private fun renderCheckbox(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int) {
        val boxX = x + w - BOX_SIZE - BOX_PADDING
        val boxY = y + (h - BOX_SIZE) / 2
        hover.update(mouseX in boxX..(boxX + BOX_SIZE) && mouseY in boxY..(boxY + BOX_SIZE))
        val m = hover.multiplier()

        val bgColor = Colors.lerp(0xFF1E1E1E.toInt(), 0xFF2A2A2A.toInt(), m)
        val borderColor = if (value) Colors.ACCENT else Colors.lerp(Colors.BORDER_LIGHT, Colors.THEME, m)

        UIRenderer.fill(context, boxX, boxY, BOX_SIZE, BOX_SIZE, bgColor)
        UIRenderer.drawBorder(context, boxX, boxY, BOX_SIZE, BOX_SIZE, borderColor)
        if (value) {
            UIRenderer.fill(context, boxX + CHECK_PADDING, boxY + CHECK_PADDING, BOX_SIZE - CHECK_PADDING * 2, BOX_SIZE - CHECK_PADDING * 2, Colors.ACCENT)
        }
    }

    private fun renderToggle(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int) {
        val trackX = x + w - TOGGLE_W - BOX_PADDING
        val trackY = y + (h - TOGGLE_H) / 2
        hover.update(mouseX in trackX..(trackX + TOGGLE_W) && mouseY in trackY..(trackY + TOGGLE_H))
        val m = hover.multiplier()

        val target = if (value) 1f else 0f
        toggleProgress += (target - toggleProgress) * Colors.UI_ANIMATION_SPEED
        if ((toggleProgress - target).let { it * it } < 0.0001f) toggleProgress = target

        val trackColor = Colors.lerp(0xFF333333.toInt(), Colors.ACCENT, toggleProgress)
        val trackBorder = Colors.lerp(Colors.lerp(Colors.BORDER_LIGHT, Colors.THEME, m), Colors.ACCENT, toggleProgress)

        UIRenderer.fill(context, trackX, trackY, TOGGLE_W, TOGGLE_H, trackColor)
        UIRenderer.drawBorder(context, trackX, trackY, TOGGLE_W, TOGGLE_H, trackBorder)

        val thumbTravel = TOGGLE_W - THUMB_SIZE - THUMB_PADDING * 2
        val thumbX = trackX + THUMB_PADDING + (thumbTravel * toggleProgress).toInt()
        val thumbColor = Colors.lerp(Colors.FOREGROUND_DIM, Colors.FOREGROUND, toggleProgress.coerceAtLeast(m))
        UIRenderer.fill(context, thumbX, trackY + THUMB_PADDING, THUMB_SIZE, THUMB_SIZE, thumbColor)
    }

    override fun mouseClick(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, button: Int): Boolean {
        if (button != 0) return false
        if (mouseX in x..(x + w) && mouseY in y..(y + h)) {
            value = !value
            SoundUtil.playClick()
            notifyChange()
            return true
        }
        return false
    }

    override fun getDisplayValue(): Component =
        Component.translatable(if (value) "argon.control.on" else "argon.control.off")

    override fun formatValue(value: Boolean): Component =
        Component.translatable(if (value) "argon.control.on" else "argon.control.off")

    override fun renderedWidth(): Int = when (variant) {
        TickBoxVariant.CHECKBOX -> BOX_SIZE
        TickBoxVariant.TOGGLE -> TOGGLE_W
    }
}
