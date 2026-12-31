package dev.qborder.argon.gui.widgets

import dev.qborder.argon.gui.SoundUtil
import dev.qborder.argon.gui.input.KeyCodes
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.HoverState
import dev.qborder.argon.gui.render.UIRenderer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import kotlin.math.max

class SearchWidget(
    var x: Int,
    var y: Int,
    var w: Int,
    var h: Int,
    private val onQuery: (String) -> Unit
) {
    private companion object {
        const val ICON_SIZE = 10
        const val ICON_LEFT_PAD = 6
        const val ICON_TEXT_GAP = 5
        const val RIGHT_PAD = 6
        const val CURSOR_BLINK_PERIOD = 1000L
        const val CURSOR_VISIBLE_DURATION = 500L
        const val MAX_TEXT_LENGTH = 100
        const val BG_IDLE = 0xB80C0C0C.toInt()
        const val BG_FOCUSED = 0xE0141414.toInt()
    }

    private var clearBtn: Button? = null
    private var text = StringBuilder()
    private var focused = false
    private var cursorPos = 0
    private var selectionStart = -1
    private var cursorBlink = 0L
    private var scrollX = 0
    private val hover = HoverState()
    private val focusState = HoverState()

    private val textLeftX: Int get() = x + ICON_LEFT_PAD + ICON_SIZE + ICON_TEXT_GAP

    fun init() {
        val btnSize = h
        clearBtn = Button(
            x = x + w - btnSize,
            y = y,
            w = btnSize,
            h = btnSize,
            label = Component.literal("×"),
            enabled = true,
            variant = ButtonVariant.FLAT
        ) { clear() }
    }

    fun render(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        val btn = clearBtn ?: return
        val font = Minecraft.getInstance().font

        val hovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h
        hover.update(hovered)
        focusState.update(focused)

        val hMul = hover.multiplier()
        val fMul = focusState.multiplier()

        val bg = Colors.lerp(BG_IDLE, BG_FOCUSED, max(fMul, hMul * 0.4f))
        val borderIdle = Colors.lerp(Colors.BORDER, Colors.BORDER_LIGHT, hMul)
        val borderFocus = Colors.lerp(Colors.BORDER_LIGHT, Colors.THEME, 0.75f)
        val border = Colors.lerp(borderIdle, borderFocus, fMul)

        UIRenderer.fillCutRect(context, x, y, w, h, bg)
        UIRenderer.drawCutBorder(context, x, y, w, h, border)

        val iconIdle = Colors.lerp(Colors.FOREGROUND_DISABLED, Colors.FOREGROUND_DIM, hMul)
        val iconColor = Colors.lerp(iconIdle, Colors.THEME_LIGHT, fMul)
        val iconX = x + ICON_LEFT_PAD
        val iconY = y + (h - ICON_SIZE) / 2
        UIRenderer.drawTintedTexture(context, UIRenderer.SEARCH_ICON, iconX, iconY, ICON_SIZE, ICON_SIZE, iconColor)

        val hasText = text.isNotEmpty()
        btn.x = x + w - h
        btn.y = y
        btn.w = h
        btn.h = h

        val textRightX = if (hasText) btn.x - 1 else x + w - RIGHT_PAD
        val clipW = max(0, textRightX - textLeftX)
        val textY = UIRenderer.textCenterY(y, h)

        ensureCursorVisible(font, clipW)

        UIRenderer.withScissor(context, textLeftX, y + 1, textRightX, y + h - 1) {
            val drawX = textLeftX - scrollX
            if (!hasText && !focused) {
                UIRenderer.drawText(context, Component.translatable("argon.search.hint"), drawX, textY, Colors.FOREGROUND_DISABLED)
            } else {
                if (hasSelection()) {
                    val selMin = minOf(selectionStart, cursorPos)
                    val selMax = maxOf(selectionStart, cursorPos)
                    val selStartX = drawX + font.width(text.substring(0, selMin))
                    val selEndX = drawX + font.width(text.substring(0, selMax))
                    UIRenderer.fill(context, selStartX, textY - 1, selEndX - selStartX, font.lineHeight + 1, Colors.withAlpha(Colors.THEME, 0.30f))
                }

                if (hasText) {
                    UIRenderer.drawText(context, text.toString(), drawX, textY, Colors.FOREGROUND)
                } else {
                    UIRenderer.drawText(context, Component.translatable("argon.search.hint"), drawX, textY, Colors.withAlpha(Colors.FOREGROUND_DISABLED, 0.7f))
                }

                if (focused && !hasSelection() && (System.currentTimeMillis() - cursorBlink) % CURSOR_BLINK_PERIOD < CURSOR_VISIBLE_DURATION) {
                    val cursorX = drawX + font.width(text.substring(0, cursorPos))
                    UIRenderer.fill(context, cursorX, textY - 1, 1, font.lineHeight, Colors.FOREGROUND)
                }
            }
        }

        if (hasText) {
            btn.render(context, mouseX, mouseY)
        }
    }

    private fun ensureCursorVisible(font: net.minecraft.client.gui.Font, clipW: Int) {
        if (clipW <= 0) {
            scrollX = 0
            return
        }
        val caretW = font.width(text.substring(0, cursorPos.coerceIn(0, text.length)))
        val totalW = font.width(text.toString())
        val maxScroll = max(0, totalW - clipW + 2)
        if (caretW - scrollX > clipW - 2) {
            scrollX = caretW - clipW + 2
        } else if (caretW - scrollX < 0) {
            scrollX = caretW
        }
        scrollX = scrollX.coerceIn(0, maxScroll)
    }

    fun mouseClick(mouseX: Double, mouseY: Double, button: Int): Boolean {
        val btn = clearBtn ?: return false

        btn.x = x + w - h
        btn.y = y
        btn.w = h
        btn.h = h

        if (text.isNotEmpty() && btn.mouseClick(mouseX, mouseY, button)) {
            return true
        }

        val mx = mouseX.toInt()
        val my = mouseY.toInt()
        if (mx >= x && mx < x + w && my >= y && my < y + h) {
            focused = true
            selectionStart = -1
            cursorBlink = System.currentTimeMillis()

            val font = Minecraft.getInstance().font
            val relX = mx - (textLeftX - scrollX)
            var clickPos = text.length
            var cumW = 0
            for (i in 0 until text.length) {
                val charW = font.width(text[i].toString())
                if (cumW + charW / 2 > relX) {
                    clickPos = i
                    break
                }
                cumW += charW
            }
            cursorPos = clickPos
            return true
        } else {
            focused = false
        }

        return false
    }

    fun keyPress(keyCode: Int, scanCode: Int, modifiers: Int, shiftHeld: Boolean = false): Boolean {
        if (!focused) return false

        when (keyCode) {
            KeyCodes.ESCAPE -> {
                if (text.isNotEmpty()) {
                    clear()
                }
                focused = false
                return true
            }
            KeyCodes.BACKSPACE -> {
                if (hasSelection()) {
                    deleteSelection()
                } else if (cursorPos > 0) {
                    text.deleteCharAt(cursorPos - 1)
                    cursorPos--
                    cursorBlink = System.currentTimeMillis()
                    onQuery(text.toString())
                }
                return true
            }
            KeyCodes.DELETE -> {
                if (hasSelection()) {
                    deleteSelection()
                } else if (cursorPos < text.length) {
                    text.deleteCharAt(cursorPos)
                    cursorBlink = System.currentTimeMillis()
                    onQuery(text.toString())
                }
                return true
            }
            KeyCodes.LEFT -> {
                if (shiftHeld) {
                    if (selectionStart < 0) selectionStart = cursorPos
                    if (cursorPos > 0) cursorPos--
                } else if (hasSelection()) {
                    cursorPos = minOf(selectionStart, cursorPos)
                    selectionStart = -1
                } else if (cursorPos > 0) {
                    cursorPos--
                }
                cursorBlink = System.currentTimeMillis()
                return true
            }
            KeyCodes.RIGHT -> {
                if (shiftHeld) {
                    if (selectionStart < 0) selectionStart = cursorPos
                    if (cursorPos < text.length) cursorPos++
                } else if (hasSelection()) {
                    cursorPos = maxOf(selectionStart, cursorPos)
                    selectionStart = -1
                } else if (cursorPos < text.length) {
                    cursorPos++
                }
                cursorBlink = System.currentTimeMillis()
                return true
            }
            KeyCodes.HOME -> {
                if (shiftHeld) {
                    if (selectionStart < 0) selectionStart = cursorPos
                } else {
                    selectionStart = -1
                }
                cursorPos = 0
                cursorBlink = System.currentTimeMillis()
                return true
            }
            KeyCodes.END -> {
                if (shiftHeld) {
                    if (selectionStart < 0) selectionStart = cursorPos
                } else {
                    selectionStart = -1
                }
                cursorPos = text.length
                cursorBlink = System.currentTimeMillis()
                return true
            }
        }
        return false
    }

    fun charTyped(chr: Char, modifiers: Int): Boolean {
        if (!focused) return false
        if (chr.code < 32) return false
        if (hasSelection()) deleteSelection()
        if (text.length >= MAX_TEXT_LENGTH) return false

        text.insert(cursorPos, chr)
        cursorPos++
        cursorBlink = System.currentTimeMillis()
        onQuery(text.toString())
        return true
    }

    fun clear() {
        if (text.isNotEmpty()) SoundUtil.playClickQuiet()
        text.clear()
        cursorPos = 0
        selectionStart = -1
        scrollX = 0
        onQuery("")
    }

    fun selectAll() {
        if (text.isEmpty()) return
        selectionStart = 0
        cursorPos = text.length
    }

    fun getSelectedText(): String {
        if (!hasSelection()) return ""
        val selMin = minOf(selectionStart, cursorPos)
        val selMax = maxOf(selectionStart, cursorPos)
        return text.substring(selMin, selMax)
    }

    fun cutSelection(): String {
        val selected = getSelectedText()
        if (selected.isNotEmpty()) deleteSelection()
        return selected
    }

    fun insertText(raw: String) {
        if (raw.isEmpty()) return
        val filtered = raw.filter { it.code >= 32 }
        if (filtered.isEmpty() && !hasSelection()) return
        if (hasSelection()) deleteSelection()
        val room = (MAX_TEXT_LENGTH - text.length).coerceAtLeast(0)
        val slice = if (filtered.length > room) filtered.substring(0, room) else filtered
        if (slice.isEmpty()) return
        text.insert(cursorPos, slice)
        cursorPos += slice.length
        cursorBlink = System.currentTimeMillis()
        onQuery(text.toString())
    }

    private fun hasSelection(): Boolean = selectionStart >= 0 && selectionStart != cursorPos

    private fun deleteSelection() {
        val selMin = minOf(selectionStart, cursorPos)
        val selMax = maxOf(selectionStart, cursorPos)
        text.delete(selMin, selMax)
        cursorPos = selMin
        selectionStart = -1
        onQuery(text.toString())
    }

    fun focus() {
        focused = true
        cursorBlink = System.currentTimeMillis()
    }

    fun isFocused(): Boolean = focused

    fun getQuery(): String = text.toString()
}
