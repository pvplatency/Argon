package dev.qborder.argon.gui.screens

import dev.qborder.argon.cfg.ApplyEffect
import dev.qborder.argon.cfg.UiConfig
import dev.qborder.argon.gui.options.Collapsible
import dev.qborder.argon.gui.options.Control
import dev.qborder.argon.gui.options.Option
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.HoverState
import dev.qborder.argon.gui.render.UIRenderer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import kotlin.math.max

object OptionRenderer {

    const val OPTION_HEIGHT_COMPACT = 28
    const val OPTION_HEIGHT_DESC = 38
    const val OPTION_HEIGHT = 28
    const val GROUP_HEADER_HEIGHT = 24
    const val GROUP_SPACING = 8
    const val COLLAPSIBLE_CHILD_TINT = 0x20000000
    const val INDENT = 12
    const val CONTROL_WIDTH = 100
    const val CONTROL_BTN_HEIGHT = 18
    const val CONTROL_PADDING = 8
    const val NAME_PADDING = 8
    const val SCROLLBAR_WIDTH = 4
    const val SCROLLBAR_MARGIN = 6
    const val MIN_THUMB_HEIGHT = 20
    const val BADGE_GAP = 4

    fun optionHeight(): Int = if (UiConfig.showInlineDesc) OPTION_HEIGHT_DESC else OPTION_HEIGHT_COMPACT

    private const val APPLY_EFFECT_COLOR_RESTART = 0xFFFF6B6B.toInt()
    private const val APPLY_EFFECT_COLOR_RELOAD = 0xFFFFB347.toInt()

    private const val APPLY_EFFECT_STYLE = 1

    val optionHover = mutableMapOf<Option<*>, HoverState>()
    val collapsibleHover = mutableMapOf<Collapsible, HoverState>()

    data class RowRenderContext(
        val focusedOption: Option<*>?,
        val pendingRestart: Boolean,
        val searchQuery: String
    )

    fun clearHover() {
        optionHover.clear()
        collapsibleHover.clear()
    }

    fun renderRow(
        context: GuiGraphicsExtractor, option: Option<*>, ctx: RowRenderContext,
        x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int
    ) {
        if (option.isSubSection) {
            renderSubSectionRow(context, option, x, y, w, h, mouseX, mouseY)
            return
        }
        val unsupported = !option.supportStatus.isSupported
        val hovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h
        val focused = ctx.focusedOption == option

        if (unsupported) {
            UIRenderer.fill(context, x, y, w, h, 0x38000000)
        } else {
            val hover = optionHover.getOrPut(option) { HoverState() }
            hover.update(hovered || focused)
            val m = hover.multiplier()
            if (m > 0f) UIRenderer.renderHover(context, x, y, w, h, m)
        }

        if (option.hasChanged && !unsupported) {
            UIRenderer.fill(context, x, y + 4, 2, h - 8, Colors.CHANGED)
        }

        val textY = UIRenderer.textCenterY(y, h)
        if (unsupported) {
            renderUnsupportedName(context, option, x, textY)
            @Suppress("UNCHECKED_CAST")
            val control = option.control as Control<Any>
            control.render(context, x, y, w, h, -1, -1, false)
            val controlW = max(CONTROL_WIDTH, control.renderedWidth())
            val controlRight = x + w - CONTROL_PADDING
            val dimLeft = (controlRight - controlW - if (option.expandable != null) 22 else 4).coerceAtLeast(x)
            UIRenderer.fill(context, dimLeft, y, (x + w) - dimLeft, h, 0x80101418.toInt())
            option.expandable?.let { exp ->
                val chevronX = controlRight - control.renderedWidth() - 16
                UIRenderer.drawRotatedChevron(context, chevronX, textY, exp.state.animationProgress, Colors.FOREGROUND_DISABLED)
            }
        } else {
            val exp = option.expandable
            renderOptionName(context, option, x, y, w, h, ctx.searchQuery)

            @Suppress("UNCHECKED_CAST")
            val control = option.control as Control<Any>
            control.render(context, x, y, w, h, mouseX, mouseY, focused)

            val controlRight = x + w - CONTROL_PADDING
            if (exp != null) {
                val chevronX = controlRight - control.renderedWidth() - 16
                UIRenderer.drawRotatedChevron(context, chevronX, textY, exp.state.animationProgress, Colors.FOREGROUND_DIM)
            }

            if (option.isModifiedFromDefault) {
                val bounds = resetButtonBounds(option, x, y, w, h)
                val rHovered = mouseX in bounds[0] until (bounds[0] + bounds[2]) && mouseY in bounds[1] until (bounds[1] + bounds[3])
                val rColor = if (rHovered) Colors.FOREGROUND else Colors.FOREGROUND_DISABLED
                UIRenderer.drawText(context, resetLabel(), bounds[0], UIRenderer.textCenterY(y, h), rColor)
            }

            renderApplyEffectIndicator(context, option, x, y, w, h, textY, ctx.pendingRestart)
        }
    }

    const val SUB_SECTION_HEIGHT = 18
    private fun resetLabel(): String = Component.translatable("argon.option.ui.reset_defaults.btn").string

    fun resetButtonBounds(option: Option<*>, x: Int, y: Int, w: Int, h: Int): IntArray {
        val font = Minecraft.getInstance().font
        val controlRight = x + w - CONTROL_PADDING
        val extra = if (option.expandable != null) 24 else 8
        val btnW = font.width(resetLabel())
        val btnH = font.lineHeight + 4
        val bx = controlRight - option.control.renderedWidth() - extra - btnW
        val by = y + (h - btnH) / 2
        return intArrayOf(bx, by, btnW, btnH)
    }

    private fun renderSubSectionRow(
        context: GuiGraphicsExtractor,
        option: Option<*>,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        mouseX: Int,
        mouseY: Int
    ) {
        val exp = option.expandable ?: return
        val locked = !option.supportStatus.isSupported
        val hovered = !locked && mouseX in x until (x + w) && mouseY in y until (y + h)
        if (hovered) {
            UIRenderer.fill(context, x, y, w, h, 0x12FFFFFF)
        }
        val font = Minecraft.getInstance().font
        val textY = UIRenderer.textCenterY(y, h)
        val label = option.name.string
        val labelCol = if (locked) Colors.FOREGROUND_DISABLED else if (hovered) Colors.FOREGROUND else Colors.FOREGROUND_DIM
        UIRenderer.drawText(context, label, x + 6, textY, labelCol)

        val chevronX = x + w - 16
        UIRenderer.drawRotatedChevron(context, chevronX, textY, exp.state.animationProgress, labelCol)

        val lineStart = x + 6 + font.width(label) + 8
        val lineEnd = chevronX - 8
        if (lineEnd > lineStart) {
            UIRenderer.fill(context, lineStart, textY + font.lineHeight / 2, lineEnd - lineStart, 1, Colors.BORDER)
        }
    }

    private fun renderApplyEffectIndicator(
        context: GuiGraphicsExtractor, option: Option<*>,
        x: Int, y: Int, w: Int, h: Int, textY: Int,
        pendingRestart: Boolean
    ) {
        val effect = option.applyEffect ?: return
        if (effect == ApplyEffect.INSTANT) return
        val effectColor = if (effect == ApplyEffect.RESTART_GAME) APPLY_EFFECT_COLOR_RESTART else APPLY_EFFECT_COLOR_RELOAD

        when (APPLY_EFFECT_STYLE) {
            1 -> {
                val showBadge = option.hasChanged || (pendingRestart && effect == ApplyEffect.RESTART_GAME)
                if (!showBadge) return
                val effectText = if (effect == ApplyEffect.RESTART_GAME) "RESTART" else "RELOAD"
                val font = Minecraft.getInstance().font
                val nameW = font.width(option.name)
                val badgeX = x + NAME_PADDING + nameW + BADGE_GAP + (option.badge?.let { it.width() + BADGE_GAP } ?: 0)
                val badgeW = font.width(effectText) + 8
                val badgeH = 11
                val inlineLine = option.summary ?: option.tooltip
                val badgeY = if (UiConfig.showInlineDesc && inlineLine != null && inlineLine.string.isNotBlank()) {
                    y + 6
                } else {
                    y + (h - badgeH) / 2
                }
                val fill = Colors.withAlpha(effectColor, 0.16f)
                val border = Colors.withAlpha(effectColor, 0.45f)
                UIRenderer.fill(context, badgeX + 1, badgeY, badgeW - 2, badgeH, fill)
                UIRenderer.fill(context, badgeX, badgeY + 1, 1, badgeH - 2, fill)
                UIRenderer.fill(context, badgeX + badgeW - 1, badgeY + 1, 1, badgeH - 2, fill)
                UIRenderer.fill(context, badgeX + 1, badgeY, badgeW - 2, 1, border)
                UIRenderer.fill(context, badgeX + 1, badgeY + badgeH - 1, badgeW - 2, 1, border)
                UIRenderer.fill(context, badgeX, badgeY + 1, 1, badgeH - 2, border)
                UIRenderer.fill(context, badgeX + badgeW - 1, badgeY + 1, 1, badgeH - 2, border)
                UIRenderer.drawText(context, effectText, badgeX + 4, badgeY + (badgeH - font.lineHeight) / 2 + 1, effectColor)
            }
            2 -> {
                if (!option.hasChanged) return
                val effectText = if (effect == ApplyEffect.RESTART_GAME) "[ restart ]" else "[ reload ]"
                val font = Minecraft.getInstance().font
                val textW = font.width(effectText)
                val labelX = x + w - CONTROL_WIDTH - textW - 10
                UIRenderer.drawText(context, effectText, labelX, textY, Colors.withAlpha(effectColor, 0.70f))
            }
            3 -> {
                val lineH = h - 8
                val lineY = y + 4
                UIRenderer.fill(context, x + w - 4, lineY, 3, lineH, Colors.withAlpha(effectColor, 0.60f))
            }
        }
    }

    fun renderCollapsible(
        context: GuiGraphicsExtractor, col: Collapsible,
        x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int,
        summary: String? = null
    ) {
        renderCollapsibleHeader(context, col, x, y, w, h, mouseX, mouseY, summary)
    }

    data class ScrollbarLayout(
        val trackX: Int, val trackY: Int, val trackW: Int, val trackH: Int,
        val thumbX: Int, val thumbY: Int, val thumbW: Int, val thumbH: Int,
        val maxScroll: Float
    ) {
        val thumbTravel: Int get() = (trackH - thumbH).coerceAtLeast(0)

        fun scrollFromThumbTop(thumbTopY: Int): Float {
            if (thumbTravel <= 0) return 0f
            val clamped = thumbTopY.coerceIn(trackY, trackY + thumbTravel)
            return (clamped - trackY).toFloat() / thumbTravel * maxScroll
        }
    }

    fun scrollbarLayout(
        contentX: Int, contentY: Int, contentW: Int, contentH: Int,
        scrollOffset: Float, maxScroll: Float
    ): ScrollbarLayout? {
        if (maxScroll <= 0f) return null
        val trackX = contentX + contentW - SCROLLBAR_MARGIN
        val thumbH = max(MIN_THUMB_HEIGHT, (contentH * contentH / (contentH + maxScroll)).toInt())
        val travel = (contentH - thumbH).coerceAtLeast(0)
        val clampedScroll = scrollOffset.coerceIn(0f, maxScroll)
        val thumbY = contentY + if (maxScroll > 0f) ((clampedScroll / maxScroll) * travel).toInt() else 0
        return ScrollbarLayout(
            trackX = trackX, trackY = contentY, trackW = SCROLLBAR_WIDTH, trackH = contentH,
            thumbX = trackX, thumbY = thumbY, thumbW = SCROLLBAR_WIDTH, thumbH = thumbH,
            maxScroll = maxScroll
        )
    }

    fun renderScrollbar(context: GuiGraphicsExtractor, contentX: Int, contentY: Int, contentW: Int, contentH: Int, scrollOffset: Float, maxScroll: Float) {
        val layout = scrollbarLayout(contentX, contentY, contentW, contentH, scrollOffset, maxScroll) ?: return
        UIRenderer.fill(context, layout.trackX, layout.trackY, layout.trackW, layout.trackH, Colors.SCROLLBAR_TRACK)
        UIRenderer.fill(context, layout.thumbX, layout.thumbY, layout.thumbW, layout.thumbH, Colors.SCROLLBAR_THUMB)
    }

    private fun renderUnsupportedName(context: GuiGraphicsExtractor, option: Option<*>, x: Int, textY: Int) {
        val font = Minecraft.getInstance().font
        val nameX = x + NAME_PADDING
        val nameW = UIRenderer.textWidth(option.name)
        UIRenderer.drawText(context, option.name, nameX, textY, Colors.FOREGROUND_DISABLED)
        UIRenderer.fill(context, nameX, textY + font.lineHeight / 2, nameW, 1, Colors.FOREGROUND_DISABLED)
    }

    private fun renderOptionName(context: GuiGraphicsExtractor, option: Option<*>, x: Int, y: Int, w: Int, h: Int, query: String) {
        val inlineLine = option.summary ?: option.tooltip
        val showDesc = w >= 260 && UiConfig.showInlineDesc && inlineLine != null && inlineLine.string.isNotBlank()
        val font = Minecraft.getInstance().font
        val textY = if (showDesc) y + 7 else UIRenderer.textCenterY(y, h)
        val nameX = x + NAME_PADDING
        val baseColor = if (option.isEnabled) Colors.FOREGROUND else Colors.FOREGROUND_DISABLED
        val rawName = option.name.string

        if (query.isNotEmpty()) {
            val lowerName = rawName.lowercase()
            val lowerQuery = query.lowercase()
            val idx = lowerName.indexOf(lowerQuery)
            if (idx >= 0) {
                val prefix = rawName.substring(0, idx)
                val match = rawName.substring(idx, idx + query.length)
                val suffix = rawName.substring(idx + query.length)
                var cx = nameX
                if (prefix.isNotEmpty()) {
                    UIRenderer.drawText(context, prefix, cx, textY, Colors.withAlpha(baseColor, 0.5f))
                    cx += font.width(prefix)
                }
                UIRenderer.drawText(context, match, cx, textY, Colors.ACCENT)
                cx += font.width(match)
                if (suffix.isNotEmpty()) {
                    UIRenderer.drawText(context, suffix, cx, textY, baseColor)
                }
            } else {
                UIRenderer.drawText(context, rawName, nameX, textY, Colors.withAlpha(baseColor, 0.45f))
            }
        } else {
            UIRenderer.drawText(context, option.name, nameX, textY, baseColor)
        }

        option.badge?.let {
            val badgeX = nameX + UIRenderer.textWidth(option.name) + BADGE_GAP
            val badgeY = if (showDesc) textY - 1 else y + (h - it.height()) / 2
            it.render(context, badgeX, badgeY)
        }

        if (showDesc) {
            val controlW = max(CONTROL_WIDTH, option.control.renderedWidth())
            val maxW = (w - NAME_PADDING - controlW - CONTROL_PADDING * 2).coerceAtLeast(40)
            val desc = ellipsize(inlineLine.string, maxW, font)
            val descColor = if (option.isEnabled) Colors.FOREGROUND_DIM else Colors.FOREGROUND_DISABLED
            UIRenderer.drawText(context, desc, nameX, textY + font.lineHeight + 3, descColor)
        }
    }

    private fun ellipsize(text: String, maxW: Int, font: net.minecraft.client.gui.Font): String {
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

    private fun renderCollapsibleHeader(context: GuiGraphicsExtractor, col: Collapsible, x: Int, y: Int, w: Int, h: Int, mouseX: Int, mouseY: Int, summary: String? = null) {
        val hover = collapsibleHover.getOrPut(col) { HoverState() }
        val hovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h
        hover.update(hovered)
        val m = hover.multiplier()

        if (m > 0f) UIRenderer.renderHover(context, x, y, w, h, m)

        val textY = UIRenderer.textCenterY(y, h)
        UIRenderer.drawText(context, col.label, x + NAME_PADDING, textY, Colors.FOREGROUND)

        val chevronX = x + w - 24
        if (summary != null) {
            val sumW = UIRenderer.textWidth(summary)
            UIRenderer.drawText(context, summary, chevronX - sumW - 8, textY, Colors.FOREGROUND_DIM)
        }
        UIRenderer.drawRotatedChevron(context, chevronX, textY, col.state.animationProgress, Colors.FOREGROUND_DIM)
    }
}
