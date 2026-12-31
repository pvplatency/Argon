package dev.qborder.argon.gui.render

import dev.qborder.argon.cfg.UiConfig

enum class AccentPreset(
    val id: String,
    val langKey: String,
    val theme: Int,
    val themeLight: Int,
    val themeDark: Int,
    val accentDim: Int
) {
    ARGON("argon", "argon.option.ui.accent.argon", 0xFF22A7F0.toInt(), 0xFF6CCBFF.toInt(), 0xFF1477B0.toInt(), 0xFF1A7BB3.toInt()),
    AMETHYST("amethyst", "argon.option.ui.accent.amethyst", 0xFF9B72F2.toInt(), 0xFFC4A8FF.toInt(), 0xFF6A46B8.toInt(), 0xFF7B54CC.toInt()),
    ROSE("rose", "argon.option.ui.accent.rose", 0xFFF05D7E.toInt(), 0xFFFF9AB0.toInt(), 0xFFB03A56.toInt(), 0xFFC44663.toInt()),
    EMERALD("emerald", "argon.option.ui.accent.emerald", 0xFF2FC98A.toInt(), 0xFF7BE8BC.toInt(), 0xFF1B8F60.toInt(), 0xFF22A36F.toInt()),
    AMBER("amber", "argon.option.ui.accent.amber", 0xFFF2A93B.toInt(), 0xFFFFD085.toInt(), 0xFFB3741B.toInt(), 0xFFC98727.toInt()),
    ICE("ice", "argon.option.ui.accent.ice", 0xFF56D6E8.toInt(), 0xFF9EEAF5.toInt(), 0xFF2E95A6.toInt(), 0xFF3DAAC0.toInt());

    companion object {
        fun fromId(id: String): AccentPreset = entries.firstOrNull { it.id == id } ?: ARGON
    }
}

object Colors {
    @JvmField var THEME: Int = AccentPreset.ARGON.theme
    @JvmField var THEME_LIGHT: Int = AccentPreset.ARGON.themeLight
    @JvmField var THEME_DARK: Int = AccentPreset.ARGON.themeDark
    @JvmField var ACCENT: Int = AccentPreset.ARGON.theme
    @JvmField var ACCENT_DIM: Int = AccentPreset.ARGON.accentDim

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

    @JvmField var CHANGED: Int = AccentPreset.ARGON.theme
    const val WARNING = 0xFFFFAA00.toInt()
    const val ERROR = 0xFFFF5555.toInt()

    const val DANGER = 0xFF8B2020.toInt()
    const val DANGER_HOVER = 0xFFAA3030.toInt()

    const val UI_ANIMATION_SPEED = 0.18f

    init {
        applyPreset(UiConfig.accentPreset)
    }

    fun applyPreset(id: String) {
        val preset = AccentPreset.fromId(id)
        THEME = preset.theme
        THEME_LIGHT = preset.themeLight
        THEME_DARK = preset.themeDark
        ACCENT = preset.theme
        ACCENT_DIM = preset.accentDim
        CHANGED = preset.theme
    }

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
