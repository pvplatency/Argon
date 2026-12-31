package dev.qborder.argon.gui.options

import dev.qborder.argon.gui.SoundUtil
import dev.qborder.argon.gui.input.KeyCodes
import dev.qborder.argon.gui.render.AccentPreset
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.UIRenderer
import dev.qborder.argon.gui.screens.OptionRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component

class AccentSwatchControl(
    initial: String,
    private val presets: List<AccentPreset> = AccentPreset.entries,
    private val onPreview: (String) -> Unit = {}
) : AbstractControl<String>(initial) {
    private var hoveredPreset: AccentPreset? = null

    private fun swatchesWidth(): Int =
        presets.size * SWATCH_SIZE + (presets.size - 1).coerceAtLeast(0) * SWATCH_GAP

    private fun selectedPreset(): AccentPreset = AccentPreset.fromId(value)

    override fun renderedWidth(): Int {
        val active = hoveredPreset ?: selectedPreset()
        val labelW = UIRenderer.textWidth(Component.translatable(active.langKey))
        return labelW + LABEL_GAP + swatchesWidth()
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
        val totalW = swatchesWidth()
        val startX = x + w - OptionRenderer.CONTROL_PADDING - totalW
        val swatchY = y + (h - SWATCH_SIZE) / 2
        val selected = selectedPreset()
        hoveredPreset = null

        var sx = startX
        for (preset in presets) {
            val isHovered = mouseX in sx until (sx + SWATCH_SIZE) && mouseY in swatchY until (swatchY + SWATCH_SIZE)
            if (isHovered) hoveredPreset = preset
            val isSelected = preset == selected

            if (isSelected) {
                UIRenderer.drawCutBorder(context, sx - 2, swatchY - 2, SWATCH_SIZE + 4, SWATCH_SIZE + 4, Colors.FOREGROUND)
            } else if (isHovered) {
                UIRenderer.drawCutBorder(context, sx - 1, swatchY - 1, SWATCH_SIZE + 2, SWATCH_SIZE + 2, Colors.withAlpha(preset.themeLight, 0.85f))
            }

            UIRenderer.fillCutRect(context, sx, swatchY, SWATCH_SIZE, SWATCH_SIZE, preset.theme)
            UIRenderer.fill(context, sx + 2, swatchY + 2, SWATCH_SIZE - 4, 2, Colors.withAlpha(preset.themeLight, 0.55f))
            UIRenderer.fill(context, sx + 2, swatchY + SWATCH_SIZE - 3, SWATCH_SIZE - 4, 1, Colors.withAlpha(preset.themeDark, 0.85f))
            sx += SWATCH_SIZE + SWATCH_GAP
        }

        val labelPreset = hoveredPreset ?: selected
        val label = Component.translatable(labelPreset.langKey)
        val labelX = startX - LABEL_GAP - UIRenderer.textWidth(label)
        val labelY = UIRenderer.textCenterY(y, h)
        val labelColor = if (hoveredPreset != null || focused) labelPreset.themeLight else Colors.FOREGROUND_DIM
        UIRenderer.drawText(context, label, labelX, labelY, labelColor)
    }

    override fun mouseClick(x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, button: Int): Boolean {
        if (button != 0) return false
        val totalW = swatchesWidth()
        val startX = x + w - OptionRenderer.CONTROL_PADDING - totalW
        val swatchY = y + (h - SWATCH_SIZE) / 2
        if (mouseY !in (swatchY - 2)..(swatchY + SWATCH_SIZE + 2)) return false

        var sx = startX
        for (preset in presets) {
            if (mouseX in (sx - 2)..(sx + SWATCH_SIZE + 2)) {
                if (value != preset.id) {
                    value = preset.id
                    SoundUtil.playClick()
                    onPreview(preset.id)
                    notifyChange()
                }
                return true
            }
            sx += SWATCH_SIZE + SWATCH_GAP
        }
        return false
    }

    override fun keyPress(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        val idx = presets.indexOfFirst { it.id == value }.coerceAtLeast(0)
        val nextIdx = when (keyCode) {
            KeyCodes.RIGHT -> (idx + 1) % presets.size
            KeyCodes.LEFT -> (idx - 1 + presets.size) % presets.size
            else -> return false
        }
        val next = presets[nextIdx]
        value = next.id
        SoundUtil.playClick()
        onPreview(next.id)
        notifyChange()
        return true
    }

    override fun syncValue(newValue: String) {
        super.syncValue(newValue)
        onPreview(newValue)
    }

    override fun getDisplayValue(): Component = Component.translatable(selectedPreset().langKey)
    override fun formatValue(value: String): Component = Component.translatable(AccentPreset.fromId(value).langKey)

    companion object {
        private const val SWATCH_SIZE = 12
        private const val SWATCH_GAP = 6
        private const val LABEL_GAP = 10

        fun of(initial: String, onPreview: (String) -> Unit = {}): AccentSwatchControl =
            AccentSwatchControl(initial, AccentPreset.entries, onPreview)
    }
}
