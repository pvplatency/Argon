package dev.qborder.argon.gui.render

import dev.qborder.argon.gui.options.Option
import dev.qborder.argon.gui.options.OptionPage
import dev.qborder.argon.gui.options.SupportStatus
import dev.qborder.argon.gui.widgets.Badge
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

object Tooltip {

    private const val PAD_X = 8
    private const val PAD_Y = 6
    private const val MAX_W = 260
    private const val MIN_W = 124
    private const val LINE_GAP = 2
    private const val SECTION_GAP = 5
    private const val SCREEN_MARGIN = 6
    private const val CURSOR_OFFSET_X = 12
    private const val CURSOR_OFFSET_Y = 12
    private const val MIN_TEXT_ALPHA = 12

    private const val BG_ALPHA = 0.94f
    private const val LABEL_COLOR = 0xFF888888.toInt()
    private const val ARROW_COLOR = 0xFF666666.toInt()
    private const val SHADOW_ALPHA = 0.35f

    private const val DEBOUNCE_SEC = 0.28f
    private const val GRACE_SEC = 0.18f
    private const val FADE_IN_SPEED = 16f
    private const val FADE_OUT_SPEED = 20f
    private const val MOVE_SPEED = 20f
    private const val ENTER_SLIDE_PX = 3f

    private const val CHANGES_MAX_VISIBLE = 8
    private const val CHANGES_ARROW = " → "

    private var optLastNanos = 0L
    private var changesLastNanos = 0L

    private var optActive: Option<*>? = null
    private var optRendered: Option<*>? = null
    private var optHoverElapsed = 0f
    private var optLastHideAt = -1f
    private var optAlpha = 0f
    private var optSlide = 0f
    private var optCurX = 0f
    private var optCurY = 0f
    private var optTargetX = 0f
    private var optTargetY = 0f
    private var optInitializedPos = false

    private var changesAlpha = 0f
    private var changesCurX = 0f
    private var changesCurY = 0f
    private var changesLastCard: Card? = null
    private var changesPosInit = false

    fun renderForOption(
        context: GuiGraphicsExtractor,
        option: Option<*>?,
        mouseX: Int,
        mouseY: Int,
        screenW: Int,
        screenH: Int
    ) {
        val dt = stepDt(isChanges = false)

        if (option != optActive) {
            if (optActive != null && option == null) {
                optLastHideAt = nowSec()
            }
            val withinGrace = optAlpha > 0.08f || (optLastHideAt >= 0f && nowSec() - optLastHideAt <= GRACE_SEC)
            optActive = option
            if (option != null) {
                optHoverElapsed = if (withinGrace) DEBOUNCE_SEC else 0f
                if (option.tooltip != null || !option.supportStatus.isSupported || option.hasChanged) {
                    optRendered = option
                }
            }
        }

        val showingTarget = if (optActive != null) {
            optHoverElapsed += dt
            val ready = optHoverElapsed >= DEBOUNCE_SEC
            if (ready) optActive else null
        } else {
            null
        }

        val targetAlpha = if (showingTarget != null && hasOptionContent(showingTarget)) 1f else 0f
        val speed = if (targetAlpha > optAlpha) FADE_IN_SPEED else FADE_OUT_SPEED
        optAlpha = smooth(optAlpha, targetAlpha, dt, speed)
        optSlide = smooth(optSlide, if (targetAlpha > 0f) 1f else 0f, dt, FADE_IN_SPEED)

        if (optAlpha <= 0.02f) {
            if (optActive == null) {
                optRendered = null
                optInitializedPos = false
            }
            return
        }

        val cardOption = showingTarget ?: optRendered ?: return
        val card = buildOptionCard(cardOption) ?: return

        val (tx, ty) = placeNearCursor(mouseX, mouseY, card.w, card.h, screenW, screenH)
        optTargetX = tx
        optTargetY = ty

        if (!optInitializedPos) {
            optCurX = tx
            optCurY = ty
            optInitializedPos = true
        } else {
            optCurX = smooth(optCurX, optTargetX, dt, MOVE_SPEED)
            optCurY = smooth(optCurY, optTargetY, dt, MOVE_SPEED)
        }

        val slideOffset = ((1f - easeOutCubic(optSlide)) * ENTER_SLIDE_PX)
        drawCard(context, card, optCurX.toInt(), (optCurY + slideOffset).toInt(), optAlpha)
    }

    fun renderChanges(
        context: GuiGraphicsExtractor,
        pages: List<OptionPage>,
        btnX: Int,
        btnY: Int,
        btnW: Int,
        btnH: Int,
        mouseX: Int,
        mouseY: Int,
        screenW: Int,
        screenH: Int
    ) {
        val dt = stepDt(isChanges = true)
        val hovered = mouseX >= btnX && mouseX < btnX + btnW && mouseY >= btnY && mouseY < btnY + btnH
        val changed = if (hovered || changesAlpha > 0.02f) collectChanges(pages) else emptyList()

        val active = hovered && changed.isNotEmpty()
        val speed = if (active) FADE_IN_SPEED else FADE_OUT_SPEED
        changesAlpha = smooth(changesAlpha, if (active) 1f else 0f, dt, speed)

        if (changesAlpha <= 0.02f) {
            changesLastCard = null
            changesPosInit = false
            return
        }

        val card = if (active) buildChangesCard(changed).also { changesLastCard = it } else changesLastCard ?: return

        var bx = (btnX + btnW / 2 - card.w / 2).toFloat()
        var by = (btnY - card.h - 6).toFloat()
        if (by < SCREEN_MARGIN) {
            by = (btnY + btnH + 6).toFloat()
        }
        bx = bx.coerceIn(SCREEN_MARGIN.toFloat(), max(SCREEN_MARGIN, screenW - card.w - SCREEN_MARGIN).toFloat())
        by = by.coerceIn(SCREEN_MARGIN.toFloat(), max(SCREEN_MARGIN, screenH - card.h - SCREEN_MARGIN).toFloat())

        if (!changesPosInit) {
            changesCurX = bx
            changesCurY = by
            changesPosInit = true
        } else {
            changesCurX = smooth(changesCurX, bx, dt, MOVE_SPEED)
            changesCurY = smooth(changesCurY, by, dt, MOVE_SPEED)
        }

        drawCard(context, card, changesCurX.toInt(), changesCurY.toInt(), changesAlpha)
    }

    fun hasActiveChangesTooltip(): Boolean = changesAlpha > 0.02f

    fun reset() {
        optLastNanos = 0L
        changesLastNanos = 0L
        optActive = null
        optRendered = null
        optHoverElapsed = 0f
        optLastHideAt = -1f
        optAlpha = 0f
        optSlide = 0f
        optInitializedPos = false
        changesAlpha = 0f
        changesLastCard = null
        changesPosInit = false
    }

    private fun hasOptionContent(option: Option<*>): Boolean {
        val hasDesc = option.tooltip != null && option.tooltip.string.isNotBlank()
        return hasDesc || !option.supportStatus.isSupported || option.hasChanged || option.impact != null || option.applyEffect != null || option.conflictsWith.isNotEmpty() || option.turnsOffWith.isNotEmpty()
    }

    private fun buildOptionCard(option: Option<*>): Card? {
        if (!hasOptionContent(option)) return null

        val innerMaxW = MAX_W - PAD_X * 2
        val blocks = mutableListOf<Block>()
        val lh = UIRenderer.textHeight()

        val titleText = option.name.string
        val badge = option.badge
        val titleW = UIRenderer.textWidth(titleText) + if (badge != null) badge.width() + 6 else 0
        blocks.add(Block.Header(titleText, badge, titleW, max(lh, badge?.height() ?: 0)))

        val status = option.supportStatus
        var isUnsupported = false
        if (!status.isSupported) {
            val reasonText = formatStatusReason(status)
            if (reasonText.isNotEmpty()) {
                isUnsupported = true
                val wrapped = TextUtil.wrap(reasonText, innerMaxW - 8)
                val maxLineW = wrapped.maxOfOrNull { UIRenderer.textWidth(it) } ?: 0
                val h = wrapped.size * (lh + LINE_GAP) - LINE_GAP + 6
                blocks.add(Block.Banner(wrapped, Colors.WARNING, maxLineW + 8, h))
            }
        }

        val descText = option.tooltip?.string
        if (!descText.isNullOrBlank()) {
            val wrapped = TextUtil.wrap(descText, innerMaxW)
            val maxLineW = wrapped.maxOfOrNull { UIRenderer.textWidth(it) } ?: 0
            val h = wrapped.size * (lh + LINE_GAP) - LINE_GAP
            blocks.add(Block.Lines(wrapped, Colors.FOREGROUND_DIM, maxLineW, h))
        }

        if (option.hasChanged) {
            @Suppress("UNCHECKED_CAST")
            val opt = option as Option<Any>
            val oldStr = opt.control.formatValue(opt.originalValue).string
            val newStr = opt.control.formatValue(opt.value).string
            val rowW = UIRenderer.textWidth(oldStr) + UIRenderer.textWidth(CHANGES_ARROW) + UIRenderer.textWidth(newStr)
            blocks.add(Block.DiffRow(null, oldStr, newStr, rowW, lh))
        }

        val metaItems = mutableListOf<MetaItem>()
        option.impact?.let { impact ->
            val label = Component.translatable("argon.impact.label.prefix").string
            val value = Component.translatable(impact.langKey()).string
            metaItems.add(MetaItem(label, value, impact.color()))
        }
        option.applyEffect?.let { effect ->
            val label = Component.translatable("argon.effect.label.prefix").string
            val value = Component.translatable(effect.langKey()).string
            metaItems.add(MetaItem(label, value, effect.color()))
        }

        val ruleRows = mutableListOf<MetaItem>()
        if (option.conflictsWith.isNotEmpty()) {
            val anyLoaded = option.conflictsWith.any { it.isLoaded }
            val label = Component.translatable("argon.status.conflicts_with.prefix").string
            val names = option.conflictsWith.joinToString(", ") { it.modName }
            val col = if (anyLoaded) Colors.FOREGROUND_DISABLED else Colors.WARNING
            ruleRows.add(MetaItem(label, names, col, strikethrough = anyLoaded))
        }
        if (option.turnsOffWith.isNotEmpty()) {
            val anyLoaded = option.turnsOffWith.any { it.isLoaded }
            val label = Component.translatable("argon.status.turns_off_with.prefix").string
            val names = option.turnsOffWith.joinToString(", ") { it.modName }
            val col = if (anyLoaded) Colors.FOREGROUND_DISABLED else Colors.THEME_LIGHT
            ruleRows.add(MetaItem(label, names, col, strikethrough = anyLoaded))
        }

        if (metaItems.isNotEmpty() || ruleRows.isNotEmpty()) {
            blocks.add(Block.Divider)
            if (metaItems.isNotEmpty()) {
                val singleLineW = metaItems.sumOf { measureMetaItem(it) } + (metaItems.size - 1) * 12
                if (singleLineW <= innerMaxW) {
                    blocks.add(Block.MetaRow(metaItems, singleLineW, lh))
                } else {
                    for (item in metaItems) {
                        blocks.add(Block.MetaRow(listOf(item), measureMetaItem(item), lh))
                    }
                }
            }
            for (rule in ruleRows) {
                blocks.add(Block.MetaRow(listOf(rule), measureMetaItem(rule), lh))
            }
        }

        val border = when {
            isUnsupported -> Colors.lerp(Colors.BORDER_LIGHT, Colors.WARNING, 0.35f)
            option.hasChanged -> Colors.lerp(Colors.BORDER_LIGHT, Colors.THEME, 0.25f)
            else -> Colors.BORDER_LIGHT
        }

        val contentW = blocks.maxOfOrNull { it.width } ?: 0
        val w = min(MAX_W, max(MIN_W, contentW + PAD_X * 2))
        val h = measureCardHeight(blocks)

        return Card(blocks, w, h, border)
    }

    private fun buildChangesCard(changed: List<ChangeEntry>): Card {
        val blocks = mutableListOf<Block>()
        val lh = UIRenderer.textHeight()
        val title = Component.translatable("argon.tooltip.changes_to_apply").string
        val countBadge = Badge.of("${changed.size}", Colors.THEME, Colors.THEME_LIGHT)
        val headerW = UIRenderer.textWidth(title) + countBadge.width() + 8
        blocks.add(Block.Header(title, countBadge, headerW, max(lh, countBadge.height())))
        blocks.add(Block.Divider)

        for ((idx, entry) in changed.withIndex()) {
            if (idx >= CHANGES_MAX_VISIBLE) {
                val remaining = changed.size - CHANGES_MAX_VISIBLE
                val moreText = Component.translatable("argon.tooltip.and_more", remaining).string
                blocks.add(Block.Lines(listOf(moreText), LABEL_COLOR, UIRenderer.textWidth(moreText), lh))
                break
            }
            val label = "${entry.name}: "
            val rowW = UIRenderer.textWidth(label) +
                UIRenderer.textWidth(entry.oldDisplay) +
                UIRenderer.textWidth(CHANGES_ARROW) +
                UIRenderer.textWidth(entry.newDisplay)
            blocks.add(Block.DiffRow(label, entry.oldDisplay, entry.newDisplay, rowW, lh))
        }

        val contentW = blocks.maxOfOrNull { it.width } ?: 0
        val w = min(MAX_W + 40, max(MIN_W, contentW + PAD_X * 2))
        val h = measureCardHeight(blocks)
        return Card(blocks, w, h, Colors.BORDER_LIGHT)
    }

    private fun measureCardHeight(blocks: List<Block>): Int {
        var h = PAD_Y * 2
        for (i in blocks.indices) {
            val b = blocks[i]
            h += b.height
            if (i < blocks.lastIndex) {
                val next = blocks[i + 1]
                h += if (b is Block.Divider || next is Block.Divider) SECTION_GAP else SECTION_GAP
            }
        }
        return h
    }

    private fun drawCard(context: GuiGraphicsExtractor, card: Card, x: Int, y: Int, alpha: Float) {
        val a = alpha.coerceIn(0f, 1f)
        if (a <= 0.02f) return
        val w = card.w
        val h = card.h

        val shadowCol = Colors.withAlpha(0x000000, SHADOW_ALPHA * a)
        UIRenderer.fill(context, x + 2, y + 2, w, h, shadowCol)

        val bg = Colors.withAlpha(Colors.BACKGROUND_PANEL, BG_ALPHA * a)
        UIRenderer.fill(context, x, y, w, h, bg)

        val border = Colors.withAlpha(card.borderColor, a)
        UIRenderer.drawBorder(context, x, y, w, h, border)

        val textAlpha = (a * 255f).toInt().coerceIn(0, 255)
        val innerX = x + PAD_X
        val innerW = w - PAD_X * 2
        var curY = y + PAD_Y
        val lh = UIRenderer.textHeight()

        for (block in card.blocks) {
            when (block) {
                is Block.Header -> {
                    if (textAlpha >= MIN_TEXT_ALPHA) {
                        val textY = curY + (block.height - lh) / 2
                        UIRenderer.drawText(context, block.title, innerX, textY, Colors.withAlpha(Colors.FOREGROUND, textAlpha))
                    }
                    block.badge?.let { badge ->
                        val bx = innerX + innerW - badge.width()
                        val by = curY + (block.height - badge.height()) / 2
                        badge.render(context, bx, by, a)
                    }
                }
                is Block.Banner -> {
                    val bannerFill = Colors.withAlpha(block.color, 0.12f * a)
                    UIRenderer.fill(context, innerX, curY, innerW, block.height, bannerFill)
                    if (textAlpha >= MIN_TEXT_ALPHA) {
                        var ly = curY + 3
                        val col = Colors.withAlpha(block.color, textAlpha)
                        for (line in block.lines) {
                            UIRenderer.drawText(context, line, innerX + 4, ly, col)
                            ly += lh + LINE_GAP
                        }
                    }
                }
                is Block.Lines -> {
                    if (textAlpha >= MIN_TEXT_ALPHA) {
                        var ly = curY
                        val col = Colors.withAlpha(block.color, textAlpha)
                        for (line in block.lines) {
                            UIRenderer.drawText(context, line, innerX, ly, col)
                            ly += lh + LINE_GAP
                        }
                    }
                }
                is Block.DiffRow -> {
                    if (textAlpha >= MIN_TEXT_ALPHA) {
                        var rx = innerX
                        block.label?.let { lbl ->
                            UIRenderer.drawText(context, lbl, rx, curY, Colors.withAlpha(Colors.FOREGROUND_DIM, textAlpha))
                            rx += UIRenderer.textWidth(lbl)
                        }
                        UIRenderer.drawText(context, block.oldValue, rx, curY, Colors.withAlpha(LABEL_COLOR, textAlpha))
                        rx += UIRenderer.textWidth(block.oldValue)
                        UIRenderer.drawText(context, CHANGES_ARROW, rx, curY, Colors.withAlpha(ARROW_COLOR, textAlpha))
                        rx += UIRenderer.textWidth(CHANGES_ARROW)
                        UIRenderer.drawText(context, block.newValue, rx, curY, Colors.withAlpha(Colors.THEME_LIGHT, textAlpha))
                    }
                }
                is Block.Divider -> {
                    UIRenderer.fill(context, innerX, curY, innerW, 1, Colors.withAlpha(Colors.BORDER, a))
                }
                is Block.MetaRow -> {
                    if (textAlpha >= MIN_TEXT_ALPHA) {
                        var mx = innerX
                        for (item in block.items) {
                            val startX = mx
                            val labelCol = if (item.strikethrough) Colors.withAlpha(Colors.FOREGROUND_DISABLED, textAlpha) else Colors.withAlpha(LABEL_COLOR, textAlpha)
                            UIRenderer.drawText(context, item.label, mx, curY, labelCol)
                            mx += UIRenderer.textWidth(item.label) + 3
                            UIRenderer.drawText(context, item.value, mx, curY, Colors.withAlpha(item.color, textAlpha))
                            val itemEnd = mx + UIRenderer.textWidth(item.value)
                            if (item.strikethrough) {
                                UIRenderer.fill(context, startX, curY + lh / 2, itemEnd - startX, 1, Colors.withAlpha(Colors.FOREGROUND_DISABLED, textAlpha))
                            }
                            mx = itemEnd + 12
                        }
                    }
                }
            }
            curY += block.height + SECTION_GAP
        }
    }

    private fun placeNearCursor(mouseX: Int, mouseY: Int, boxW: Int, boxH: Int, screenW: Int, screenH: Int): Pair<Float, Float> {
        var x = mouseX + CURSOR_OFFSET_X
        if (x + boxW > screenW - SCREEN_MARGIN) {
            x = mouseX - boxW - 10
        }
        var y = mouseY + CURSOR_OFFSET_Y
        if (y + boxH > screenH - SCREEN_MARGIN) {
            y = mouseY - boxH - 8
        }
        x = x.coerceIn(SCREEN_MARGIN, max(SCREEN_MARGIN, screenW - boxW - SCREEN_MARGIN))
        y = y.coerceIn(SCREEN_MARGIN, max(SCREEN_MARGIN, screenH - boxH - SCREEN_MARGIN))
        return Pair(x.toFloat(), y.toFloat())
    }

    private fun formatStatusReason(status: SupportStatus): String {
        val reasonKey = status.reason ?: "argon.status.unsupported"
        return when (status) {
            is SupportStatus.UnsupportedRenderer -> Component.translatable("argon.status.unsupported_renderer", Component.translatable(reasonKey)).string
            is SupportStatus.UnsupportedHardware -> Component.translatable("argon.status.unsupported_hardware", Component.translatable(reasonKey)).string
            is SupportStatus.HandledByMod -> Component.translatable("argon.status.handled_by_mod", status.modName).string
            is SupportStatus.ConflictsWithMod -> Component.translatable("argon.status.disabled_by", status.modName).string
            is SupportStatus.TurnsOffWithMod -> Component.translatable("argon.status.disabled_by", status.modName).string
            is SupportStatus.RequiresMod -> Component.translatable("argon.status.requires_mod", status.modName).string
            is SupportStatus.Deprecated -> Component.translatable("argon.status.deprecated", Component.translatable(status.reasonKey)).string
            else -> ""
        }
    }

    private fun collectChanges(pages: List<OptionPage>): List<ChangeEntry> {
        val result = mutableListOf<ChangeEntry>()
        for (page in pages) {
            for (option in page.getAllOptions()) {
                if (!option.hasChanged) continue
                @Suppress("UNCHECKED_CAST")
                val opt = option as Option<Any>
                val ctrl = opt.control
                result.add(
                    ChangeEntry(
                        name = opt.name.string,
                        oldDisplay = ctrl.formatValue(opt.originalValue).string,
                        newDisplay = ctrl.formatValue(opt.value).string
                    )
                )
            }
        }
        return result
    }

    private fun measureMetaItem(item: MetaItem): Int =
        UIRenderer.textWidth(item.label) + 3 + UIRenderer.textWidth(item.value)

    private fun stepDt(isChanges: Boolean): Float {
        val now = System.nanoTime()
        val prev = if (isChanges) changesLastNanos else optLastNanos
        if (isChanges) changesLastNanos = now else optLastNanos = now
        if (prev == 0L) return 0.016f
        val dt = ((now - prev) / 1_000_000_000.0).toFloat()
        return dt.coerceIn(0.001f, 0.05f)
    }

    private fun nowSec(): Float = (System.nanoTime() / 1_000_000_000.0).toFloat()

    private fun smooth(current: Float, target: Float, dt: Float, speed: Float): Float {
        val k = 1f - exp(-speed * dt)
        return current + (target - current) * k
    }

    private fun easeOutCubic(x: Float): Float {
        val inv = 1f - x.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    private data class MetaItem(val label: String, val value: String, val color: Int, val strikethrough: Boolean = false)

    private data class ChangeEntry(val name: String, val oldDisplay: String, val newDisplay: String)

    private data class Card(
        val blocks: List<Block>,
        val w: Int,
        val h: Int,
        val borderColor: Int
    )

    private sealed class Block(val width: Int, val height: Int) {
        class Header(val title: String, val badge: Badge?, width: Int, height: Int) : Block(width, height)
        class Banner(val lines: List<String>, val color: Int, width: Int, height: Int) : Block(width, height)
        class Lines(val lines: List<String>, val color: Int, width: Int, height: Int) : Block(width, height)
        class DiffRow(val label: String?, val oldValue: String, val newValue: String, width: Int, height: Int) : Block(width, height)
        data object Divider : Block(0, 1)
        class MetaRow(val items: List<MetaItem>, width: Int, height: Int) : Block(width, height)
    }
}
