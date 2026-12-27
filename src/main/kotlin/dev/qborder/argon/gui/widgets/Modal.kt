package dev.qborder.argon.gui.widgets

import dev.qborder.argon.gui.input.KeyCodes
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.TextUtil
import dev.qborder.argon.gui.render.UIRenderer
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component

class Modal private constructor(
    private val title: Component,
    private val description: Component?,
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
    private var modalH = 0
    private var wrappedLines: List<String> = emptyList()
    private var lastScreenW = 0
    private var lastScreenH = 0

    fun isDismissed(): Boolean = dismissed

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

        val contentW = modalWidth - PADDING * 2

        wrappedLines = if (description != null) {
            TextUtil.wrap(description.string, contentW)
        } else emptyList()

        val descH = if (wrappedLines.isNotEmpty()) wrappedLines.size * LINE_HEIGHT + DESC_PADDING * 2 else 0
        val hasFooter = actions.isNotEmpty()

        modalH = TITLE_HEIGHT + descH + if (hasFooter) FOOTER_HEIGHT else PADDING
        modalX = (screenW - modalWidth) / 2
        modalY = (screenH - modalH) / 2

        buttons.clear()
        if (hasFooter) {
            var btnX = modalX + modalWidth - PADDING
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
        val overlayAlpha = (alpha * 0.56f * 255).toInt().coerceIn(0, 255)
        UIRenderer.fill(context, 0, 0, screenW, screenH, overlayAlpha shl 24)

        val scale = if (closing) 1f - closeProgress * CLOSE_SCALE_AMOUNT else 1f
        val cx = modalX + modalWidth / 2f
        val cy = modalY + modalH / 2f

        context.pose().pushMatrix()
        context.pose().translate(cx, cy)
        context.pose().scale(scale, scale)
        context.pose().translate(-cx, -cy)

        val bgColor = (Colors.BACKGROUND_SIDEBAR and 0x00FFFFFF) or (((Colors.BACKGROUND_SIDEBAR ushr 24) * alpha).toInt().coerceIn(0, 255) shl 24)
        val borderAlpha = Colors.withAlpha(Colors.BORDER, alpha)

        UIRenderer.fill(context, modalX, modalY, modalWidth, modalH, bgColor)
        UIRenderer.drawBorder(context, modalX, modalY, modalWidth, modalH, borderAlpha)

        val titleY = UIRenderer.textCenterY(modalY, TITLE_HEIGHT)
        UIRenderer.drawText(context, title, modalX + PADDING, titleY, Colors.withAlpha(titleColor, alpha))
        UIRenderer.drawHLine(context, modalX, modalX + modalWidth, modalY + TITLE_HEIGHT - 1, Colors.withAlpha(Colors.DIVIDER, alpha))

        if (wrappedLines.isNotEmpty()) {
            var lineY = modalY + TITLE_HEIGHT + DESC_PADDING
            for (line in wrappedLines) {
                UIRenderer.drawText(context, line, modalX + PADDING, lineY, Colors.withAlpha(descColor, alpha))
                lineY += LINE_HEIGHT
            }
        }

        if (actions.isNotEmpty()) {
            UIRenderer.drawHLine(context, modalX, modalX + modalWidth, modalY + modalH - FOOTER_HEIGHT, Colors.withAlpha(Colors.DIVIDER, alpha))
            for (btn in buttons) btn.render(context, mouseX, mouseY)
        }

        context.pose().popMatrix()
    }

    fun mouseClick(mx: Double, my: Double, button: Int): Boolean {
        if (dismissed) return false

        for (btn in buttons) {
            if (btn.mouseClick(mx, my, button)) return true
        }

        val imx = mx.toInt()
        val imy = my.toInt()
        val inside = imx >= modalX && imx < modalX + modalWidth && imy >= modalY && imy < modalY + modalH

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

    data class Action(
        val label: Component,
        val variant: ButtonVariant = ButtonVariant.DEFAULT,
        val dismisses: Boolean = true,
        val onClick: () -> Unit
    )

    class Builder {
        private var title: Component = Component.empty()
        private var description: Component? = null
        private var titleColor: Int = Colors.FOREGROUND
        private var descColor: Int = Colors.FOREGROUND_DIM
        private val actions = mutableListOf<Action>()
        private var dismissOnOutsideClick = true
        private var onDismiss: (() -> Unit)? = null
        private var width: Int = DEFAULT_WIDTH

        fun title(title: Component) = apply { this.title = title }
        fun description(desc: Component?) = apply { this.description = desc }
        fun titleColor(color: Int) = apply { this.titleColor = color }
        fun descColor(color: Int) = apply { this.descColor = color }
        fun width(w: Int) = apply { this.width = w }
        fun dismissOnOutsideClick(dismiss: Boolean) = apply { this.dismissOnOutsideClick = dismiss }
        fun onDismiss(callback: () -> Unit) = apply { this.onDismiss = callback }

        fun action(label: Component, variant: ButtonVariant = ButtonVariant.DEFAULT, dismisses: Boolean = true, onClick: () -> Unit) = apply {
            actions.add(Action(label, variant, dismisses, onClick))
        }

        fun build(): Modal = Modal(title, description, titleColor, descColor, actions, dismissOnOutsideClick, onDismiss, width)
    }

    companion object {
        private const val PADDING = 12
        private const val TITLE_HEIGHT = 28
        private const val FOOTER_HEIGHT = 36
        private const val LINE_HEIGHT = 11
        private const val DESC_PADDING = 8
        private const val BTN_HEIGHT = 20
        private const val BTN_PADDING = 12
        private const val BTN_GAP = 6
        private const val DEFAULT_WIDTH = 280
        private const val CLOSE_DURATION_MS = 150L
        private const val CLOSE_SCALE_AMOUNT = 0.05f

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
    }
}
