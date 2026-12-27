package dev.qborder.argon.gui.render

object Colors {
    const val THEME = 0xFF22A7F0.toInt()
    const val THEME_LIGHT = 0xFF6CCBFF.toInt()
    const val THEME_DARK = 0xFF1477B0.toInt()
    const val ACCENT = THEME
    const val ACCENT_DIM = 0xFF1A7BB3.toInt()

    const val FOREGROUND = 0xFFFFFFFF.toInt()
    const val FOREGROUND_DIM = 0xFFAAAAAA.toInt()
    const val FOREGROUND_DISABLED = 0xFF666666.toInt()

    const val BACKGROUND_OVERLAY = 0x90000000.toInt()
    const val BACKGROUND_PANEL = 0xC0101010.toInt()
    const val BACKGROUND_SIDEBAR = 0xC0080808.toInt()
    const val BACKGROUND_SELECTED = 0x20FFFFFF
    const val BACKGROUND_CONTROL = 0x90000000.toInt()

    const val BORDER = 0xFF2A2A2A.toInt()
    const val BORDER_LIGHT = 0xFF3A3A3A.toInt()
    const val DIVIDER = 0xFF1A1A1A.toInt()
    const val TOPBAR_DIVIDER = 0x1EFFFFFF
    const val PANEL_HIGHLIGHT = 0x10FFFFFF
    const val PANEL_SHADOW_OUTER = 0x14000000
    const val PANEL_SHADOW_MID = 0x22000000
    const val PANEL_SHADOW_INNER = 0x34000000

    const val SCROLLBAR_TRACK = 0xFF1A1A1A.toInt()
    const val SCROLLBAR_THUMB = 0xFF4A4A4A.toInt()

    const val CHANGED = THEME
    const val WARNING = 0xFFFFAA00.toInt()
    const val ERROR = 0xFFFF5555.toInt()

    const val DANGER = 0xFF8B2020.toInt()
    const val DANGER_HOVER = 0xFFAA3030.toInt()

    const val UI_ANIMATION_SPEED = 0.18f

    fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or (alpha shl 24)

    fun withAlpha(color: Int, alpha: Float): Int =
        withAlpha(color, (alpha * 255).toInt().coerceIn(0, 255))

    fun lerp(from: Int, to: Int, t: Float): Int {
        val clamped = t.coerceIn(0f, 1f)
        val fa = (from ushr 24 and 0xFF).toFloat()
        val fr = (from ushr 16 and 0xFF).toFloat()
        val fg = (from ushr 8 and 0xFF).toFloat()
        val fb = (from and 0xFF).toFloat()
        val ta = (to ushr 24 and 0xFF).toFloat()
        val tr = (to ushr 16 and 0xFF).toFloat()
        val tg = (to ushr 8 and 0xFF).toFloat()
        val tb = (to and 0xFF).toFloat()
        return ((fa + (ta - fa) * clamped).toInt().coerceIn(0, 255) shl 24) or
            ((fr + (tr - fr) * clamped).toInt().coerceIn(0, 255) shl 16) or
            ((fg + (tg - fg) * clamped).toInt().coerceIn(0, 255) shl 8) or
            (fb + (tb - fb) * clamped).toInt().coerceIn(0, 255)
    }
}
