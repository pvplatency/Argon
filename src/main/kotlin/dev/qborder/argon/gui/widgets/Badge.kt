package dev.qborder.argon.gui.widgets

import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.UIRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor

class Badge(
    val text: String,
    val bgColor: Int,
    val textColor: Int = bgColor
) {
    fun width(): Int = UIRenderer.textWidth(text) + H_PADDING * 2 + 2
    fun height(): Int = HEIGHT

    fun render(context: GuiGraphicsExtractor, x: Int, y: Int, alpha: Float = 1f) {
        val a = alpha.coerceIn(0f, 1f)
        if (a <= 0.02f) return
        val w = width()
        val fill = Colors.withAlpha(bgColor, BG_ALPHA * a)
        val border = Colors.withAlpha(bgColor, BORDER_ALPHA * a)
        val baseLabel = if ((textColor ushr 24) == 0) Colors.withAlpha(bgColor, 1f) else textColor
        val labelAlpha = (a * 255f).toInt().coerceIn(0, 255)

        UIRenderer.fill(context, x + 1, y, w - 2, HEIGHT, fill)
        UIRenderer.fill(context, x, y + 1, 1, HEIGHT - 2, fill)
        UIRenderer.fill(context, x + w - 1, y + 1, 1, HEIGHT - 2, fill)

        UIRenderer.fill(context, x + 1, y, w - 2, 1, border)
        UIRenderer.fill(context, x + 1, y + HEIGHT - 1, w - 2, 1, border)
        UIRenderer.fill(context, x, y + 1, 1, HEIGHT - 2, border)
        UIRenderer.fill(context, x + w - 1, y + 1, 1, HEIGHT - 2, border)

        if (labelAlpha >= 12) {
            val textX = x + (w - UIRenderer.textWidth(text)) / 2
            val textY = y + (HEIGHT - UIRenderer.textHeight()) / 2 + 1
            UIRenderer.drawText(context, text, textX, textY, Colors.withAlpha(baseLabel, labelAlpha))
        }
    }

    companion object {
        private const val HEIGHT = 11
        private const val H_PADDING = 4
        private const val BG_ALPHA = 0.16f
        private const val BORDER_ALPHA = 0.45f

        fun of(text: String, accentColor: Int, textColor: Int = accentColor) =
            Badge(text, accentColor, textColor)

        fun dev() = Badge("DEV", 0xFFE5A93C.toInt(), 0xFFF2C97D.toInt())
        fun beta() = Badge("BETA", Colors.THEME, Colors.THEME_LIGHT)
        fun newFeature() = Badge("NEW", 0xFF39C66D.toInt(), 0xFF7BE3A1.toInt())
        fun exp() = Badge("EXP", 0xFFA678FF.toInt(), 0xFFCBB0FF.toInt())
        fun error() = Badge("ERR", 0xFFE55353.toInt(), 0xFFFF8F8F.toInt())
    }
}
