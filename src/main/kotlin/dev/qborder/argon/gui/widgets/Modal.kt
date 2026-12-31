package dev.qborder.argon.gui.widgets

import dev.qborder.argon.cfg.UiConfig
import dev.qborder.argon.gui.input.KeyCodes
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.TextUtil
import dev.qborder.argon.gui.render.UIRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import kotlin.math.max

class Modal private constructor(
    private val title: Component,
    private val titleBadge: Badge?,
    private val description: Component?,
    private val entries: List<ChangelogEntry>,
    private val titleColor: Int,
    private val descColor: Int,
    private val actions: List<Action>,
    private val dismissOnOutsideClick: Boolean,
    private val onDismiss: (() -> Unit)?,
    private val modalWidth: Int
) {
    private var dismissed = false
    private var closing = false
    private var closeProgress = 0f
    private var closeStartMs = 0L
    private val buttons = mutableListOf<Button>()
    private var layoutDirty = true

    private var modalX = 0
    private var modalY = 0
    private var effectiveW = 0
    private var modalH = 0
    private var wrappedLines: List<String> = emptyList()
    private var laidOutEntries: List<LaidOutEntry> = emptyList()
    private var tagColW = 0
    private var entriesTopY = 0
    private var entriesViewportH = 0
    private var entriesContentH = 0
    private var scrollOffset = 0f
    private var maxScroll = 0
    private var lastScreenW = 0
    private var lastScreenH = 0

    fun isDismissed(): Boolean = dismissed

    fun bounds(screenW: Int, screenH: Int): IntArray {
        layout(screenW, screenH)
        return intArrayOf(modalX, modalY, effectiveW, modalH)
    }

    fun dismiss() {
        if (dismissed || closing) return
        closing = true
        closeProgress = 0f
        closeStartMs = System.currentTimeMillis()
        onDismiss?.invoke()
    }

    private fun layout(screenW: Int, screenH: Int) {
        if (!layoutDirty && screenW == lastScreenW && screenH == lastScreenH) return
        lastScreenW = screenW
        lastScreenH = screenH
        layoutDirty = false

        effectiveW = modalWidth.coerceAtMost((screenW - SCREEN_MARGIN * 2).coerceAtLeast(180))
        val contentW = (effectiveW - PADDING * 2).coerceAtLeast(60)

        wrappedLines = if (description != null && description.string.isNotBlank()) {
            TextUtil.wrap(description.string, contentW)
        } else emptyList()

        val descH = if (wrappedLines.isNotEmpty()) wrappedLines.size * LINE_HEIGHT + DESC_PADDING * 2 else 0
        val hasFooter = actions.isNotEmpty()
        val footerH = if (hasFooter) FOOTER_HEIGHT else PADDING

        if (entries.isNotEmpty()) {
            val maxTagTextW = ChangeKind.entries.maxOf { UIRenderer.textWidth(it.symbol) }
            tagColW = maxTagTextW + TAG_PAD_X * 2
            val reserveForScrollbar = 8
            val textAreaW = (contentW - tagColW - ENTRY_GAP - reserveForScrollbar).coerceAtLeast(60)
            var totalH = ENTRY_LIST_PAD_Y * 2
            val built = ArrayList<LaidOutEntry>(entries.size)
            for ((index, entry) in entries.withIndex()) {
                val descLines = if (entry.description != null && entry.description.string.isNotBlank()) {
                    TextUtil.wrap(entry.description.string, textAreaW)
                } else emptyList()
                val titleRowH = max(TAG_HEIGHT, max(UIRenderer.textHeight(), entry.badge?.height() ?: 0))
                val descBlockH = if (descLines.isNotEmpty()) descLines.size * LINE_HEIGHT + 2 else 0
                val rowH = titleRowH + descBlockH + ENTRY_PAD_Y * 2
                built.add(LaidOutEntry(entry, descLines, titleRowH, rowH))
                totalH += rowH
                if (index < entries.lastIndex) {
                    totalH += ENTRY_DIVIDER_GAP
                }
            }
            laidOutEntries = built
            entriesContentH = totalH
            val maxBodyH = (screenH - SCREEN_MARGIN * 2 - TITLE_HEIGHT - descH - footerH).coerceIn(64, CHANGELOG_MAX_BODY_H)
            entriesViewportH = entriesContentH.coerceAtMost(maxBodyH)
            maxScroll = (entriesContentH - entriesViewportH).coerceAtLeast(0)
            scrollOffset = scrollOffset.coerceIn(0f, maxScroll.toFloat())
        } else {
            laidOutEntries = emptyList()
            entriesContentH = 0
            entriesViewportH = 0
            maxScroll = 0
            scrollOffset = 0f
        }

        modalH = TITLE_HEIGHT + descH + entriesViewportH + footerH
        modalX = (screenW - effectiveW) / 2
        modalY = (screenH - modalH) / 2
        entriesTopY = modalY + TITLE_HEIGHT + descH

        buttons.clear()
        if (hasFooter) {
            var btnX = modalX + effectiveW - PADDING
            val btnY = modalY + modalH - FOOTER_HEIGHT + (FOOTER_HEIGHT - BTN_HEIGHT) / 2
            for (action in actions.reversed()) {
                val btnW = UIRenderer.textWidth(action.label) + BTN_PADDING * 2
                btnX -= btnW
                val act = action
                buttons.add(
                    Button(
                        x = btnX, y = btnY, w = btnW, h = BTN_HEIGHT,
                        label = act.label, enabled = true,
                        variant = act.variant
                    ) { act.onClick(); if (act.dismisses) dismiss() }
                )
                btnX -= BTN_GAP
            }
        }
    }

    fun render(context: GuiGraphicsExtractor, screenW: Int, screenH: Int, mouseX: Int, mouseY: Int) {
        if (dismissed) return
        layout(screenW, screenH)

        if (closing) {
            val elapsed = System.currentTimeMillis() - closeStartMs
            closeProgress = (elapsed.toFloat() / CLOSE_DURATION_MS).coerceIn(0f, 1f)
            if (closeProgress >= 1f) { dismissed = true; return }
        }

        val alpha = if (closing) 1f - closeProgress else 1f
        val blurMode = UiConfig.blurMode
        val overlayAlpha = (alpha * 0.26f * 255).toInt().coerceIn(0, 255)
        UIRenderer.fill(context, 0, 0, screenW, screenH, overlayAlpha shl 24)

        val scale = if (closing) 1f - closeProgress * CLOSE_SCALE_AMOUNT else 1f
        val cx = modalX + effectiveW / 2f
        val cy = modalY + modalH / 2f

        context.pose().pushMatrix()
        context.pose().translate(cx, cy)
        context.pose().scale(scale, scale)
        context.pose().translate(-cx, -cy)

        val bgAlpha = when (blurMode) {
            "liquid_glass" -> 0.42f
            "gaussian" -> 0.78f
            else -> 0.94f
        }
        val bgColor = Colors.withAlpha(Colors.BACKGROUND_PANEL, bgAlpha * alpha)
        val borderColor = Colors.withAlpha(Colors.BORDER_LIGHT, alpha)

        UIRenderer.fill(context, modalX + 2, modalY + 2, effectiveW, modalH, Colors.withAlpha(0x000000, 0.35f * alpha))
        UIRenderer.fill(context, modalX, modalY, effectiveW, modalH, bgColor)
        UIRenderer.drawBorder(context, modalX, modalY, effectiveW, modalH, borderColor)

        val titleY = UIRenderer.textCenterY(modalY, TITLE_HEIGHT)
        val titleX = modalX + PADDING
        UIRenderer.drawText(context, title, titleX, titleY, Colors.withAlpha(titleColor, alpha))
        titleBadge?.let { badge ->
            val bx = modalX + effectiveW - PADDING - badge.width()
            val by = modalY + (TITLE_HEIGHT - badge.height()) / 2
            badge.render(context, bx, by, alpha)
        }
        UIRenderer.drawHLine(context, modalX + PADDING, modalX + effectiveW - PADDING, modalY + TITLE_HEIGHT - 1, Colors.withAlpha(Colors.BORDER, alpha))

        if (wrappedLines.isNotEmpty() || laidOutEntries.isNotEmpty()) {
            var lineY = modalY + TITLE_HEIGHT + DESC_PADDING
            for (line in wrappedLines) {
                UIRenderer.drawText(context, line, modalX + PADDING, lineY, Colors.withAlpha(descColor, alpha))
                lineY += LINE_HEIGHT
            }
            if (laidOutEntries.isNotEmpty()) {
                val added = entries.count { it.kind == ChangeKind.ADDED }
                val modified = entries.count { it.kind == ChangeKind.MODIFIED }
                val removed = entries.count { it.kind == ChangeKind.REMOVED }
                if (wrappedLines.isNotEmpty()) {
                    var cxStat = modalX + effectiveW - PADDING
                    val statY = modalY + TITLE_HEIGHT + DESC_PADDING
                    val stats = listOf(
                        Triple(removed, "-$removed", ChangeKind.REMOVED.color),
                        Triple(modified, "~$modified", ChangeKind.MODIFIED.color),
                        Triple(added, "+$added", ChangeKind.ADDED.color)
                    )
                    for ((count, label, color) in stats) {
                        if (count <= 0) continue
                        val tw = UIRenderer.textWidth(label)
                        cxStat -= tw
                        UIRenderer.drawText(context, label, cxStat, statY, Colors.withAlpha(color, alpha))
                        cxStat -= 8
                    }
                }
                UIRenderer.drawHLine(context, modalX + PADDING, modalX + effectiveW - PADDING, entriesTopY - 1, Colors.withAlpha(Colors.BORDER, alpha))
            }
        }

        if (laidOutEntries.isNotEmpty()) {
            renderEntries(context, alpha)
        }

        if (actions.isNotEmpty()) {
            UIRenderer.drawHLine(context, modalX + PADDING, modalX + effectiveW - PADDING, modalY + modalH - FOOTER_HEIGHT, Colors.withAlpha(Colors.BORDER, alpha))
            for (btn in buttons) btn.render(context, mouseX, mouseY)
        }

        context.pose().popMatrix()
    }

    private fun renderEntries(context: GuiGraphicsExtractor, alpha: Float) {
        val clipLeft = modalX + 1
        val clipRight = modalX + effectiveW - 1
        val clipBottom = entriesTopY + entriesViewportH
        val baseX = modalX + PADDING
        val textX = baseX + tagColW + ENTRY_GAP

        UIRenderer.withScissor(context, clipLeft, entriesTopY, clipRight, clipBottom) {
            var curY = entriesTopY + ENTRY_LIST_PAD_Y - scrollOffset.toInt()
            for ((index, laid) in laidOutEntries.withIndex()) {
                val rowTop = curY
                val rowBottom = rowTop + laid.rowHeight
                if (rowBottom >= entriesTopY && rowTop <= clipBottom) {
                    val entry = laid.entry
                    val tagColor = entry.kind.color
                    val tagY = rowTop + ENTRY_PAD_Y + (laid.titleRowHeight - TAG_HEIGHT) / 2
                    val tagFill = Colors.withAlpha(tagColor, 0.14f * alpha)
                    val tagBorder = Colors.withAlpha(tagColor, 0.45f * alpha)
                    UIRenderer.fill(context, baseX + 1, tagY, tagColW - 2, TAG_HEIGHT, tagFill)
                    UIRenderer.fill(context, baseX, tagY + 1, 1, TAG_HEIGHT - 2, tagFill)
                    UIRenderer.fill(context, baseX + tagColW - 1, tagY + 1, 1, TAG_HEIGHT - 2, tagFill)
                    UIRenderer.fill(context, baseX + 1, tagY, tagColW - 2, 1, tagBorder)
                    UIRenderer.fill(context, baseX + 1, tagY + TAG_HEIGHT - 1, tagColW - 2, 1, tagBorder)
                    UIRenderer.fill(context, baseX, tagY + 1, 1, TAG_HEIGHT - 2, tagBorder)
                    UIRenderer.fill(context, baseX + tagColW - 1, tagY + 1, 1, TAG_HEIGHT - 2, tagBorder)

                    val sym = entry.kind.symbol
                    val symX = baseX + (tagColW - UIRenderer.textWidth(sym)) / 2
                    val symY = tagY + (TAG_HEIGHT - UIRenderer.textHeight()) / 2 + 1
                    UIRenderer.drawText(context, sym, symX, symY, Colors.withAlpha(tagColor, alpha))

                    val titleY = rowTop + ENTRY_PAD_Y + (laid.titleRowHeight - UIRenderer.textHeight()) / 2
                    UIRenderer.drawText(context, entry.title, textX, titleY, Colors.withAlpha(Colors.FOREGROUND, alpha))
                    entry.badge?.let { badge ->
                        val bx = textX + UIRenderer.textWidth(entry.title) + BADGE_GAP
                        val by = rowTop + ENTRY_PAD_Y + (laid.titleRowHeight - badge.height()) / 2
                        badge.render(context, bx, by, alpha)
                    }

                    if (laid.descLines.isNotEmpty()) {
                        var descY = rowTop + ENTRY_PAD_Y + laid.titleRowHeight + 2
                        val muted = Colors.withAlpha(Colors.FOREGROUND_DIM, alpha)
                        for (line in laid.descLines) {
                            UIRenderer.drawText(context, line, textX, descY, muted)
                            descY += LINE_HEIGHT
                        }
                    }

                    if (index < laidOutEntries.lastIndex) {
                        UIRenderer.drawHLine(
                            context,
                            baseX,
                            modalX + effectiveW - PADDING - if (maxScroll > 0) 8 else 0,
                            rowBottom,
                            Colors.withAlpha(Colors.DIVIDER, alpha)
                        )
                    }
                }
                curY += laid.rowHeight
                if (index < laidOutEntries.lastIndex) {
                    curY += ENTRY_DIVIDER_GAP
                }
            }
        }

        if (maxScroll > 0) {
            val trackX = modalX + effectiveW - 7
            val trackY = entriesTopY + 4
            val trackH = (entriesViewportH - 8).coerceAtLeast(16)
            val thumbH = ((trackH.toFloat() * entriesViewportH / entriesContentH).toInt()).coerceIn(16, trackH)
            val travel = (trackH - thumbH).coerceAtLeast(0)
            val thumbY = trackY + ((scrollOffset / maxScroll.toFloat()) * travel).toInt()
            UIRenderer.fill(context, trackX, trackY, 3, trackH, Colors.withAlpha(Colors.SCROLLBAR_TRACK, alpha))
            UIRenderer.fill(context, trackX, thumbY, 3, thumbH, Colors.withAlpha(Colors.SCROLLBAR_THUMB, alpha))
        }
    }

    fun mouseScrolled(mx: Double, my: Double, verticalAmount: Double): Boolean {
        if (dismissed || maxScroll <= 0) return false
        val imx = mx.toInt()
        val imy = my.toInt()
        if (imx in modalX until (modalX + effectiveW) && imy in entriesTopY until (entriesTopY + entriesViewportH)) {
            scrollOffset = (scrollOffset - (verticalAmount.toFloat() * SCROLL_STEP)).coerceIn(0f, maxScroll.toFloat())
            return true
        }
        return true
    }

    fun mouseClick(mx: Double, my: Double, button: Int): Boolean {
        if (dismissed) return false

        for (btn in buttons) {
            if (btn.mouseClick(mx, my, button)) return true
        }

        val imx = mx.toInt()
        val imy = my.toInt()
        val inside = imx >= modalX && imx < modalX + effectiveW && imy >= modalY && imy < modalY + modalH

        if (!inside && dismissOnOutsideClick) {
            dismiss()
            return true
        }

        return true
    }

    fun mouseRelease() {
        for (btn in buttons) btn.mouseRelease()
    }

    fun keyPress(keyCode: Int): Boolean {
        if (dismissed) return false
        if (keyCode == KeyCodes.ESCAPE) {
            dismiss()
            return true
        }
        return true
    }

    enum class ChangeKind(val symbol: String, val color: Int) {
        ADDED("[+]", 0xFF3FD678.toInt()),
        MODIFIED("[~]", 0xFFFFB84D.toInt()),
        REMOVED("[-]", 0xFFFF5C5C.toInt())
    }

    data class ChangelogEntry(
        val kind: ChangeKind,
        val title: Component,
        val description: Component? = null,
        val badge: Badge? = null
    )

    private data class LaidOutEntry(
        val entry: ChangelogEntry,
        val descLines: List<String>,
        val titleRowHeight: Int,
        val rowHeight: Int
    )

    data class Action(
        val label: Component,
        val variant: ButtonVariant = ButtonVariant.DEFAULT,
        val dismisses: Boolean = true,
        val onClick: () -> Unit
    )

    class Builder {
        private var title: Component = Component.empty()
        private var titleBadge: Badge? = null
        private var description: Component? = null
        private val entries = mutableListOf<ChangelogEntry>()
        private var titleColor: Int = Colors.FOREGROUND
        private var descColor: Int = Colors.FOREGROUND_DIM
        private val actions = mutableListOf<Action>()
        private var dismissOnOutsideClick = true
        private var onDismiss: (() -> Unit)? = null
        private var width: Int = DEFAULT_WIDTH

        fun title(title: Component) = apply { this.title = title }
        fun titleBadge(badge: Badge?) = apply { this.titleBadge = badge }
        fun description(desc: Component?) = apply { this.description = desc }
        fun entry(entry: ChangelogEntry) = apply { this.entries.add(entry) }
        fun entries(items: List<ChangelogEntry>) = apply { this.entries.addAll(items) }
        fun titleColor(color: Int) = apply { this.titleColor = color }
        fun descColor(color: Int) = apply { this.descColor = color }
        fun width(w: Int) = apply { this.width = w }
        fun dismissOnOutsideClick(dismiss: Boolean) = apply { this.dismissOnOutsideClick = dismiss }
        fun onDismiss(callback: () -> Unit) = apply { this.onDismiss = callback }

        fun action(label: Component, variant: ButtonVariant = ButtonVariant.DEFAULT, dismisses: Boolean = true, onClick: () -> Unit) = apply {
            actions.add(Action(label, variant, dismisses, onClick))
        }

        fun build(): Modal = Modal(title, titleBadge, description, entries.toList(), titleColor, descColor, actions, dismissOnOutsideClick, onDismiss, width)
    }

    companion object {
        private const val PADDING = 10
        private const val SCREEN_MARGIN = 16
        private const val TITLE_HEIGHT = 26
        private const val FOOTER_HEIGHT = 32
        private const val LINE_HEIGHT = 10
        private const val DESC_PADDING = 6
        private const val BTN_HEIGHT = 18
        private const val BTN_PADDING = 10
        private const val BTN_GAP = 6
        private const val DEFAULT_WIDTH = 264
        private const val CHANGELOG_WIDTH = 344
        private const val CHANGELOG_MAX_BODY_H = 210
        private const val CLOSE_DURATION_MS = 150L
        private const val CLOSE_SCALE_AMOUNT = 0.05f
        private const val TAG_PAD_X = 4
        private const val TAG_HEIGHT = 12
        private const val ENTRY_GAP = 7
        private const val ENTRY_PAD_Y = 5
        private const val ENTRY_DIVIDER_GAP = 1
        private const val ENTRY_LIST_PAD_Y = 3
        private const val BADGE_GAP = 5
        private const val SCROLL_STEP = 20f

        fun builder(): Builder = Builder()

        fun confirm(title: Component, description: Component, onConfirm: () -> Unit): Modal {
            return builder()
                .title(title)
                .titleColor(Colors.WARNING)
                .description(description)
                .action(Component.translatable("argon.modal.cancel"), ButtonVariant.GHOST) { }
                .action(Component.translatable("argon.modal.confirm"), ButtonVariant.DEFAULT) { onConfirm() }
                .build()
        }

        fun danger(title: Component, description: Component, onConfirm: () -> Unit): Modal {
            return builder()
                .title(title)
                .titleColor(Colors.ERROR)
                .description(description)
                .dismissOnOutsideClick(false)
                .action(Component.translatable("argon.modal.cancel"), ButtonVariant.GHOST) { }
                .action(Component.translatable("argon.modal.confirm"), ButtonVariant.DANGER) { onConfirm() }
                .build()
        }

        fun info(title: Component, description: Component): Modal {
            return builder()
                .title(title)
                .titleColor(Colors.THEME)
                .description(description)
                .action(Component.translatable("argon.modal.ok"), ButtonVariant.DEFAULT) { }
                .build()
        }

        fun changelog(
            version: String,
            entries: List<ChangelogEntry>,
            subtitle: Component? = Component.translatable("argon.modal.changelog.subtitle"),
            onDismiss: (() -> Unit)? = null
        ): Modal {
            val builder = builder()
                .title(Component.translatable("argon.modal.changelog.title"))
                .titleBadge(Badge.of("v$version", Colors.THEME, Colors.THEME_LIGHT))
                .titleColor(Colors.THEME)
                .descColor(Colors.FOREGROUND_DIM)
                .description(if (entries.isEmpty()) Component.translatable("argon.modal.changelog.empty") else subtitle)
                .entries(entries)
                .width(CHANGELOG_WIDTH)
                .dismissOnOutsideClick(true)
                .action(Component.translatable("argon.modal.ok"), ButtonVariant.DEFAULT) { }
            if (onDismiss != null) {
                builder.onDismiss(onDismiss)
            }
            return builder.build()
        }
    }
}
