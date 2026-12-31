package dev.qborder.argon.gui.render

import dev.qborder.argon.cfg.UiConfig
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
//? if >=26.4 {
import net.minecraft.client.gui.GuiPipeline
//?} else {
/*import net.minecraft.client.renderer.RenderPipelines
*///?}
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier

object UIRenderer {
    val ICON_TEXTURE: Identifier = Identifier.fromNamespaceAndPath("argon", "textures/icon-only.png")
    val SETTINGS_ICON: Identifier = Identifier.fromNamespaceAndPath("argon", "textures/icons/settings.png")
    val SEARCH_ICON: Identifier = Identifier.fromNamespaceAndPath("argon", "textures/icons/search.png")
    val BADGE_NEW_SPRITE: Identifier = Identifier.fromNamespaceAndPath("argon", "icon/badge_new")
    val BADGE_RESTART_SPRITE: Identifier = Identifier.fromNamespaceAndPath("argon", "icon/badge_restart")

    private fun guiTextured() =
        //? if >=26.4 {
        GuiPipeline.TEXTURED
        //?} else {
        /*RenderPipelines.GUI_TEXTURED
        *///?}

    fun fill(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, color: Int) {
        context.fill(x, y, x + w, y + h, color)
    }

    fun drawBorder(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, color: Int) {
        context.fill(x, y, x + w, y + 1, color)
        context.fill(x, y + h - 1, x + w, y + h, color)
        context.fill(x, y, x + 1, y + h, color)
        context.fill(x + w - 1, y, x + w, y + h, color)
    }

    fun fillCutRect(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, color: Int) {
        if (w <= 2 || h <= 2) {
            fill(context, x, y, w, h, color)
            return
        }
        context.fill(x + 1, y, x + w - 1, y + 1, color)
        context.fill(x, y + 1, x + w, y + h - 1, color)
        context.fill(x + 1, y + h - 1, x + w - 1, y + h, color)
    }

    fun drawCutBorder(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, color: Int) {
        if (w <= 2 || h <= 2) {
            drawBorder(context, x, y, w, h, color)
            return
        }
        context.fill(x + 1, y, x + w - 1, y + 1, color)
        context.fill(x + 1, y + h - 1, x + w - 1, y + h, color)
        context.fill(x, y + 1, x + 1, y + h - 1, color)
        context.fill(x + w - 1, y + 1, x + w, y + h - 1, color)
        context.fill(x + 1, y + 1, x + 2, y + 2, color)
        context.fill(x + w - 2, y + 1, x + w - 1, y + 2, color)
        context.fill(x + 1, y + h - 2, x + 2, y + h - 1, color)
        context.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, color)
    }

    fun drawPanelShadow(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int) {
        fillCutRect(context, x - 3, y - 2, w + 6, h + 6, Colors.PANEL_SHADOW_OUTER)
        fillCutRect(context, x - 2, y - 1, w + 4, h + 4, Colors.PANEL_SHADOW_MID)
        fillCutRect(context, x - 1, y, w + 2, h + 2, Colors.PANEL_SHADOW_INNER)
    }

    fun drawVLine(context: GuiGraphicsExtractor, x: Int, y1: Int, y2: Int, color: Int) {
        context.fill(x, y1, x + 1, y2, color)
    }

    fun drawHLine(context: GuiGraphicsExtractor, x1: Int, x2: Int, y: Int, color: Int) {
        context.fill(x1, y, x2, y + 1, color)
    }

    fun drawTexture(context: GuiGraphicsExtractor, texture: Identifier, x: Int, y: Int, w: Int, h: Int) {
        context.blit(guiTextured(), texture, x, y, 0f, 0f, w, h, w, h)
    }

    fun drawSprite(context: GuiGraphicsExtractor, sprite: Identifier, x: Int, y: Int, w: Int, h: Int) {
        context.blitSprite(guiTextured(), sprite, x, y, w, h)
    }

    fun drawTexture(context: GuiGraphicsExtractor, texture: Identifier, x: Int, y: Int, w: Int, h: Int, texW: Int, texH: Int) {
        context.blit(guiTextured(), texture, x, y, 0f, 0f, w, h, texW, texH)
    }

    fun drawTintedTexture(context: GuiGraphicsExtractor, texture: Identifier, x: Int, y: Int, w: Int, h: Int, color: Int) {
        context.blit(guiTextured(), texture, x, y, 0f, 0f, w, h, w, h, color)
    }

    fun drawText(context: GuiGraphicsExtractor, text: String, x: Int, y: Int, color: Int) {
        context.text(Minecraft.getInstance().font, text, x, y, color, false)
    }

    fun drawText(context: GuiGraphicsExtractor, text: Component, x: Int, y: Int, color: Int, shadow: Boolean = false) {
        context.text(Minecraft.getInstance().font, text, x, y, color, shadow)
    }

    fun drawCenteredText(context: GuiGraphicsExtractor, text: String, x: Int, y: Int, color: Int, shadow: Boolean = false) {
        val font = Minecraft.getInstance().font
        context.text(font, text, x - font.width(text) / 2, y, color, shadow)
    }

    fun drawCenteredText(context: GuiGraphicsExtractor, text: Component, x: Int, y: Int, color: Int, shadow: Boolean = false) {
        val font = Minecraft.getInstance().font
        context.text(font, text, x - font.width(text) / 2, y, color, shadow)
    }

    fun textWidth(text: String): Int = Minecraft.getInstance().font.width(text)
    fun textWidth(text: Component): Int = Minecraft.getInstance().font.width(text)
    fun textHeight(): Int = Minecraft.getInstance().font.lineHeight
    fun textCenterY(y: Int, h: Int): Int = y + (h - textHeight()) / 2 + 1

    fun ellipsize(text: String, maxW: Int, font: net.minecraft.client.gui.Font = Minecraft.getInstance().font): String {
        if (font.width(text) <= maxW) return text
        val ellipsis = "..."
        val ellipsisW = font.width(ellipsis)
        if (maxW <= ellipsisW) return ellipsis
        var end = text.length
        while (end > 0 && font.width(text.substring(0, end)) + ellipsisW > maxW) {
            end--
        }
        return text.substring(0, end).trimEnd() + ellipsis
    }

    fun drawIcon(context: GuiGraphicsExtractor, icon: Icon, x: Int, y: Int, size: Int, color: Int = icon.defaultColor) {
        when (icon) {
            is Icon.Glyph -> {
                val font = Minecraft.getInstance().font
                context.text(font, icon.char, x, y + (size - font.lineHeight) / 2, color, false)
            }
            is Icon.Texture -> drawTintedTexture(context, icon.location, x, y, size, size, color)
        }
    }

    fun drawRotatedChevron(context: GuiGraphicsExtractor, x: Int, y: Int, progress: Float, color: Int) {
        val font = Minecraft.getInstance().font
        val text = "▶"
        val cx = x + font.width(text) / 2f
        val cy = y + font.lineHeight / 2f
        val angle = progress * (Math.PI.toFloat() / 2f)

        context.pose().pushMatrix()
        context.pose().translate(cx, cy)
        context.pose().rotate(angle)
        context.pose().translate(-cx, -cy)
        context.text(font, text, x, y, color, false)
        context.pose().popMatrix()
    }

    fun drawScrollEdgeFade(
        context: GuiGraphicsExtractor,
        x: Int, y: Int, w: Int, h: Int,
        scrollOffset: Float, maxScroll: Float,
        fadeHeight: Int = 12,
        bgColor: Int = Colors.BACKGROUND_PANEL
    ) {
        if (maxScroll <= 0f) return
        val maxAlpha = when (UiConfig.blurMode) {
            "liquid_glass" -> 0.22f
            "gaussian" -> 0.60f
            else -> 0.95f
        }
        val baseRgb = bgColor and 0x00FFFFFF

        if (scrollOffset > 0.5f) {
            val topAlpha = (scrollOffset / 20f).coerceAtMost(1f)
            for (i in 0 until fadeHeight) {
                val alpha = ((1f - i.toFloat() / fadeHeight) * topAlpha * maxAlpha * 255).toInt().coerceIn(0, 255)
                context.fill(x, y + i, x + w, y + i + 1, baseRgb or (alpha shl 24))
            }
        }

        if (scrollOffset < maxScroll - 0.5f) {
            val bottomAlpha = ((maxScroll - scrollOffset) / 20f).coerceAtMost(1f)
            for (i in 0 until fadeHeight) {
                val alpha = ((1f - i.toFloat() / fadeHeight) * bottomAlpha * maxAlpha * 255).toInt().coerceIn(0, 255)
                context.fill(x, y + h - i - 1, x + w, y + h - i, baseRgb or (alpha shl 24))
            }
        }
    }

    fun renderHover(context: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, m: Float) {
        if (m <= 0f) return
        fill(context, x, y, w, h, Colors.withAlpha(Colors.THEME, m * 0.12f))
        drawBorder(context, x, y, w, h, Colors.withAlpha(Colors.THEME, m * 0.5f))
    }

    inline fun withScissor(
        context: GuiGraphicsExtractor,
        x1: Int, y1: Int, x2: Int, y2: Int,
        block: () -> Unit
    ) {
        context.enableScissor(x1, y1, x2, y2)
        try {
            block()
        } finally {
            context.disableScissor()
        }
    }
}
