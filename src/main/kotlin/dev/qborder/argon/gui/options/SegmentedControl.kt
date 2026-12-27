package dev.qborder.argon.gui.options

import dev.qborder.argon.gui.SoundUtil
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.UIRenderer
import dev.qborder.argon.gui.screens.OptionRenderer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component

class SegmentedControl(
    defaultValue: String,
    private val items: List<String>,
    private val onSelect: (String) -> Unit = {}
) : AbstractControl<String>(defaultValue) {

    private fun segmentWidths(): IntArray {
        val font = Minecraft.getInstance().font
        return IntArray(items.size) { i -> font.width(items[i]) + PAD_X * 2 }
    }

    override fun renderedWidth(): Int {
        val widths = segmentWidths()
        return widths.sum() + (items.size - 1).coerceAtLeast(0) * GAP + 2
    }

    override fun render(
        context: GuiGraphicsExtractor,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        mouseX: Int,
        mouseY: Int,
        focused: Boolean
    ) {
        val font = Minecraft.getInstance().font
        val widths = segmentWidths()
        val totalW = widths.sum() + (items.size - 1).coerceAtLeast(0) * GAP + 2
        val btnH = OptionRenderer.CONTROL_BTN_HEIGHT
        val startX = x + w - OptionRenderer.CONTROL_PADDING - totalW
        val barY = y + (h - btnH) / 2

        UIRenderer.fill(context, startX, barY, totalW, btnH, 0xFF1E1E1E.toInt())
        UIRenderer.drawBorder(context, startX, barY, totalW, btnH, Colors.BORDER)

        var sx = startX + 1
        val innerH = btnH - 2
        val sy = barY + 1
        for (i in items.indices) {
            val label = items[i]
            val sw = widths[i]
            val selected = label == value
            val hovered = mouseX in sx until (sx + sw) && mouseY in sy until (sy + innerH)

            if (selected) {
                UIRenderer.fill(context, sx, sy, sw, innerH, 0xFF2A2A2A.toInt())
                UIRenderer.fill(context, sx, sy + innerH - 2, sw, 2, Colors.ACCENT)
            } else if (hovered) {
                UIRenderer.fill(context, sx, sy, sw, innerH, 0xFF252525.toInt())
            }

            if (i > 0) {
                UIRenderer.fill(context, sx - 1, sy + 2, 1, innerH - 4, Colors.BORDER)
            }

            val textCol = when {
                selected -> Colors.FOREGROUND
                hovered -> Colors.FOREGROUND
                else -> Colors.FOREGROUND_DIM
            }
            val textX = sx + (sw - font.width(label)) / 2
            val textY = UIRenderer.textCenterY(barY, btnH)
            UIRenderer.drawText(context, label, textX, textY, textCol)
            sx += sw + GAP
        }
    }

    override fun mouseClick(
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        mouseX: Int,
        mouseY: Int,
        button: Int
    ): Boolean {
        if (button != 0) return false
        val widths = segmentWidths()
        val totalW = widths.sum() + (items.size - 1).coerceAtLeast(0) * GAP + 2
        val btnH = OptionRenderer.CONTROL_BTN_HEIGHT
        val startX = x + w - OptionRenderer.CONTROL_PADDING - totalW
        val barY = y + (h - btnH) / 2
        if (mouseY !in barY until (barY + btnH)) return false

        var sx = startX + 1
        for (i in items.indices) {
            val sw = widths[i]
            if (mouseX in sx until (sx + sw)) {
                val chosen = items[i]
                value = chosen
                SoundUtil.playClick()
                notifyChange()
                onSelect(chosen)
                return true
            }
            sx += sw + GAP
        }
        return false
    }

    override fun getDisplayValue(): Component = Component.literal(value)
    override fun formatValue(value: String): Component = Component.literal(value)

    companion object {
        private const val PAD_X = 6
        private const val GAP = 1

        fun of(defaultValue: String, vararg items: String, onSelect: (String) -> Unit = {}): SegmentedControl =
            SegmentedControl(defaultValue, items.toList(), onSelect)
    }
}
