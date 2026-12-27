package dev.qborder.argon.gui.widgets

import dev.qborder.argon.gui.SoundUtil
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.HoverState
import dev.qborder.argon.gui.render.Icon
import dev.qborder.argon.gui.render.PressState
import dev.qborder.argon.gui.render.UIRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component

class Button(
    var x: Int,
    var y: Int,
    var w: Int,
    var h: Int,
    var label: Component,
    var enabled: Boolean = true,
    var selected: Boolean = false,
    var variant: ButtonVariant = ButtonVariant.TAB,
    var badge: Badge? = null,
    var icon: Icon? = null,
    private val onClick: () -> Unit
) {
    private var hovered = false
    private var pressed = false
    private val hover = HoverState()
    private val press = PressState()

    companion object {
        private const val BADGE_GAP = 4
        private const val PRESS_SCALE_AMOUNT = 0.05f
        private const val ICON_TEXT_GAP = 5
    }

    var iconOnlyProgress: Float = 0f
    var iconRight: Boolean = false
    var dirty: Boolean = false

    private var _cachedLabel: Component? = null
    private var _labelWidth = -1
    private var _shortCharWidth = -1

    private fun labelWidth(): Int {
        if (_cachedLabel !== label || _labelWidth < 0) {
            _labelWidth = UIRenderer.textWidth(label)
            _shortCharWidth = UIRenderer.textWidth(label.string.take(1).uppercase())
            _cachedLabel = label
        }
        return _labelWidth
    }

    private fun shortCharWidth(): Int {
        labelWidth()
        return _shortCharWidth
    }

    fun render(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        hovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h && enabled
        hover.update(hovered)
        press.update(pressed && hovered)

        val p = press.multiplier()
        if (p > 0f) {
            val scale = 1f - p * PRESS_SCALE_AMOUNT
            val cx = (x + w / 2).toFloat()
            val cy = (y + h / 2).toFloat()
            context.pose().pushMatrix()
            context.pose().translate(cx, cy)
            context.pose().scale(scale, scale)
            context.pose().translate(-cx, -cy)
        }

        when (variant) {
            ButtonVariant.TAB -> renderTab(context)
            ButtonVariant.DEFAULT -> renderDefault(context)
            ButtonVariant.GHOST -> renderGhost(context)
            ButtonVariant.FLAT -> renderFlat(context)
            ButtonVariant.DANGER -> renderDanger(context)
        }

        if (dirty && enabled) {
            UIRenderer.fill(context, x + 1, y + h - 2, w - 2, 2, Colors.ACCENT)
            UIRenderer.fill(context, x + w - 5, y + 3, 3, 3, Colors.ACCENT)
        }

        if (p > 0f) context.pose().popMatrix()
    }

    private fun renderTab(context: GuiGraphicsExtractor) {
        val m = hover.multiplier()
        val p = iconOnlyProgress.coerceIn(0f, 1f)

        val bgAlpha = if (selected) 0.06f else m * 0.04f
        if (bgAlpha > 0f) UIRenderer.fillCutRect(context, x, y, w, h, Colors.withAlpha(Colors.FOREGROUND, bgAlpha))

        val currentIcon = icon
        val iconSize = if (currentIcon is Icon.Texture) 10 else UIRenderer.textHeight()

        val baseIconColor = when {
            !enabled -> Colors.FOREGROUND_DISABLED
            selected -> Colors.FOREGROUND
            else -> Colors.lerp(Colors.FOREGROUND_DIM, Colors.FOREGROUND, m)
        }
        val baseTextColor = when {
            !enabled -> Colors.FOREGROUND_DISABLED
            selected -> Colors.FOREGROUND
            else -> Colors.lerp(Colors.FOREGROUND_DIM, Colors.FOREGROUND, m)
        }

        if (currentIcon != null) {
            val iconXExpanded = if (iconRight) x + w - 6 - iconSize else x + 6
            val iconXCollapsed = x + (w - iconSize) / 2
            val iconX = (iconXExpanded + (iconXCollapsed - iconXExpanded) * p).toInt()
            val iconY = y + (h - iconSize) / 2
            UIRenderer.drawIcon(context, currentIcon, iconX, iconY, iconSize, baseIconColor)
        }

        val textFadeEnd = 0.6f
        if (p < textFadeEnd) {
            val textAlpha = 1f - (p / textFadeEnd)
            val textColor = Colors.withAlpha(baseTextColor, textAlpha)
            val iconOffset = if (currentIcon != null && !iconRight) iconSize + ICON_TEXT_GAP else 0
            val textX = x + 6 + iconOffset
            val textY = UIRenderer.textCenterY(y, h)
            UIRenderer.drawText(context, label, textX, textY, textColor)
            drawBadge(context, textX + labelWidth(), textY)
        } else if (currentIcon == null) {
            val shortChar = label.string.take(1).uppercase()
            val shortAlpha = (p - textFadeEnd) / (1f - textFadeEnd)
            val textColor = Colors.withAlpha(baseTextColor, shortAlpha)
            val textX = x + (w - shortCharWidth()) / 2
            val textY = UIRenderer.textCenterY(y, h)
            UIRenderer.drawText(context, shortChar, textX, textY, textColor)
        }
    }

    private fun renderDefault(context: GuiGraphicsExtractor) {
        val m = hover.multiplier()
        UIRenderer.fillCutRect(context, x, y, w, h, if (!enabled) Colors.BACKGROUND_CONTROL else 0x60000000)
        if (enabled && m > 0f) UIRenderer.fillCutRect(context, x + 1, y + 1, w - 2, h - 2, Colors.withAlpha(Colors.FOREGROUND, m * 0.06f))
        UIRenderer.drawCutBorder(context, x, y, w, h, if (enabled) Colors.lerp(Colors.BORDER_LIGHT, Colors.FOREGROUND_DIM, m) else Colors.BORDER)

        val textColor = if (!enabled) Colors.FOREGROUND_DISABLED else Colors.lerp(Colors.FOREGROUND_DIM, Colors.FOREGROUND, m)
        val textW = UIRenderer.textWidth(label)
        val textX = x + (w - textW) / 2
        val textY = UIRenderer.textCenterY(y, h)
        UIRenderer.drawText(context, label, textX, textY, textColor)
        drawBadge(context, textX + textW, textY)
    }

    private fun renderGhost(context: GuiGraphicsExtractor) {
        val m = hover.multiplier()
        if (enabled && m > 0f) UIRenderer.renderHover(context, x, y, w, h, m)
        UIRenderer.drawBorder(context, x, y, w, h, if (enabled) Colors.lerp(Colors.BORDER, Colors.BORDER_LIGHT, m) else Colors.BORDER)

        val textColor = if (!enabled) Colors.FOREGROUND_DISABLED else Colors.lerp(Colors.FOREGROUND_DIM, Colors.FOREGROUND, m)
        val centerX = x + w / 2
        val textY = UIRenderer.textCenterY(y, h)
        UIRenderer.drawCenteredText(context, label, centerX, textY, textColor)
        drawBadge(context, centerX + UIRenderer.textWidth(label) / 2, textY)
    }

    private fun renderFlat(context: GuiGraphicsExtractor) {
        val m = hover.multiplier()
        if (enabled && m > 0f) UIRenderer.fill(context, x, y, w, h, Colors.withAlpha(Colors.THEME, m * 0.1f))

        val textColor = if (!enabled) Colors.FOREGROUND_DISABLED else Colors.lerp(Colors.FOREGROUND_DIM, Colors.FOREGROUND, m)
        val textW = UIRenderer.textWidth(label)
        val textX = x + (w - textW) / 2
        val textY = UIRenderer.textCenterY(y, h)
        UIRenderer.drawText(context, label, textX, textY, textColor)
        drawBadge(context, textX + textW, textY)
    }

    private fun renderDanger(context: GuiGraphicsExtractor) {
        val m = hover.multiplier()
        UIRenderer.fill(context, x, y, w, h, if (!enabled) Colors.BACKGROUND_CONTROL else Colors.lerp(Colors.DANGER, Colors.DANGER_HOVER, m))
        UIRenderer.drawBorder(context, x, y, w, h, if (enabled) Colors.lerp(Colors.DANGER, Colors.DANGER_HOVER, m) else Colors.DANGER)

        val textColor = if (enabled) Colors.FOREGROUND else Colors.FOREGROUND_DISABLED
        val textW = UIRenderer.textWidth(label)
        val textX = x + (w - textW) / 2
        val textY = UIRenderer.textCenterY(y, h)
        UIRenderer.drawText(context, label, textX, textY, textColor)
        drawBadge(context, textX + textW, textY)
    }

    private fun drawBadge(context: GuiGraphicsExtractor, afterTextX: Int, textY: Int = UIRenderer.textCenterY(y, h)) {
        badge?.let {
            it.render(context, afterTextX + BADGE_GAP, textY + (UIRenderer.textHeight() - it.height()) / 2)
        }
    }

    fun mouseClick(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (!enabled || button != 0) return false
        val mx = mouseX.toInt()
        val my = mouseY.toInt()
        if (mx >= x && mx < x + w && my >= y && my < y + h) {
            pressed = true
            SoundUtil.playClick()
            onClick()
            return true
        }
        return false
    }

    fun mouseRelease() {
        pressed = false
    }
}
