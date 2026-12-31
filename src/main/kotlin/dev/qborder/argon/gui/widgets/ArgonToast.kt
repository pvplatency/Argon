package dev.qborder.argon.gui.widgets

import dev.qborder.argon.cfg.UiConfig
import dev.qborder.argon.gui.render.Colors
import dev.qborder.argon.gui.render.TextUtil
import dev.qborder.argon.gui.render.UIRenderer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.toasts.Toast
import net.minecraft.client.gui.components.toasts.ToastManager
import net.minecraft.network.chat.Component
import kotlin.math.sqrt

class ArgonToast private constructor(
    private val title: Component,
    private val message: Component?,
    private val tone: Tone,
    private val durationMs: Long,
    private val token: Any
) : Toast {

    enum class Tone {
        INFO,
        WARNING,
        ERROR;

        fun color(): Int = when (this) {
            INFO -> Colors.THEME
            WARNING -> Colors.WARNING
            ERROR -> Colors.ERROR
        }
    }

    private var titleText: String = title.string
    private var messageLines: List<String> = emptyList()
    private var toastWidth: Int = FIXED_WIDTH
    private var toastHeight: Int = FIXED_HEIGHT
    private var wantedVisibility: Toast.Visibility = Toast.Visibility.SHOW
    private var startVisibleMs: Long = -1L
    private var lastVisiblePortion: Float = 0f
    private var forceHide: Boolean = false

    init {
        layout()
    }

    private fun layout() {
        val font = Minecraft.getInstance().font
        val textMaxW = FIXED_WIDTH - PAD_LEFT - ICON_SIZE - ICON_GAP - PAD_RIGHT
        titleText = UIRenderer.ellipsize(title.string, textMaxW, font)
        messageLines = if (message != null && message.string.isNotBlank()) {
            val wrapped = TextUtil.wrap(message.string, textMaxW)
            if (wrapped.size > MAX_BODY_LINES) {
                val kept = wrapped.take(MAX_BODY_LINES - 1).toMutableList()
                val rest = wrapped.drop(MAX_BODY_LINES - 1).joinToString(" ")
                kept.add(UIRenderer.ellipsize(rest, textMaxW, font))
                kept
            } else {
                wrapped
            }
        } else {
            emptyList()
        }
        toastWidth = FIXED_WIDTH
        toastHeight = FIXED_HEIGHT
    }

    fun forceHide() {
        forceHide = true
    }

    override fun getToken(): Any = token

    override fun width(): Int = toastWidth

    override fun height(): Int = toastHeight

    override fun occcupiedSlotCount(): Int = 1

    override fun getWantedVisibility(): Toast.Visibility = wantedVisibility

    override fun xPos(screenWidth: Int, visiblePortion: Float): Float {
        lastVisiblePortion = visiblePortion.coerceIn(0f, 1f)
        val eased = easeOutCubic(sqrt(lastVisiblePortion))
        val targetX = (screenWidth - toastWidth - RIGHT_MARGIN).toFloat()
        val offscreenX = (screenWidth + OFF_PAD).toFloat()
        return offscreenX + (targetX - offscreenX) * eased
    }

    override fun yPos(firstSlotIndex: Int): Float =
        (TOP_MARGIN + firstSlotIndex * (FIXED_HEIGHT + SLOT_GAP)).toFloat()

    override fun update(manager: ToastManager, fullyVisibleForMs: Long) {
        if (startVisibleMs < 0L) startVisibleMs = fullyVisibleForMs
        val effectiveDuration = (durationMs * manager.notificationDisplayTimeMultiplier).toLong().coerceAtLeast(500L)
        val elapsed = fullyVisibleForMs - startVisibleMs
        wantedVisibility = if (!forceHide && elapsed < effectiveDuration) {
            Toast.Visibility.SHOW
        } else {
            Toast.Visibility.HIDE
        }
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, font: Font, fullyVisibleForMs: Long) {
        val alpha = easeOutCubic(sqrt(lastVisiblePortion.coerceIn(0f, 1f))).coerceIn(0.02f, 1f)
        val accent = tone.color()
        val blurMode = UiConfig.blurMode
        val bgAlpha = when (blurMode) {
            "liquid_glass" -> 0.42f
            "gaussian" -> 0.78f
            else -> 0.90f
        }
        val bg = Colors.withAlpha(Colors.BACKGROUND_PANEL, bgAlpha * alpha)
        val border = Colors.withAlpha(Colors.BORDER_LIGHT, 0.95f * alpha)

        UIRenderer.fill(graphics, 2, 2, toastWidth, toastHeight, Colors.withAlpha(0x000000, 0.35f * alpha))
        UIRenderer.fill(graphics, 0, 0, toastWidth, toastHeight, bg)
        UIRenderer.drawBorder(graphics, 0, 0, toastWidth, toastHeight, border)

        val iconY = (toastHeight - PROGRESS_H - ICON_SIZE) / 2
        UIRenderer.drawTexture(graphics, UIRenderer.ICON_TEXTURE, PAD_LEFT, iconY, ICON_SIZE, ICON_SIZE)

        val textX = PAD_LEFT + ICON_SIZE + ICON_GAP
        val textAlpha = (alpha * 255f).toInt().coerceIn(0, 255)
        if (textAlpha >= 12) {
            val totalTextH = UIRenderer.textHeight() + if (messageLines.isNotEmpty()) messageLines.size * LINE_HEIGHT + 2 else 0
            var curY = ((toastHeight - PROGRESS_H - totalTextH) / 2).coerceAtLeast(PAD_Y)
            UIRenderer.drawText(graphics, titleText, textX, curY, Colors.withAlpha(accent, textAlpha))
            curY += UIRenderer.textHeight() + 2
            val muted = Colors.withAlpha(Colors.FOREGROUND_DIM, textAlpha)
            for (line in messageLines) {
                UIRenderer.drawText(graphics, line, textX, curY, muted)
                curY += LINE_HEIGHT
            }
        }

        val elapsed = if (startVisibleMs >= 0L) (fullyVisibleForMs - startVisibleMs).coerceAtLeast(0L) else 0L
        val mult = Minecraft.getInstance().gui.toastManager().notificationDisplayTimeMultiplier
        val effectiveDuration = (durationMs * mult).coerceAtLeast(500.0)
        val remaining = (1.0 - elapsed / effectiveDuration).toFloat().coerceIn(0f, 1f)
        val barTrackW = toastWidth - 2
        val barW = (barTrackW * remaining).toInt()
        val barY = toastHeight - PROGRESS_H - 1
        UIRenderer.fill(graphics, 1, barY, barTrackW, PROGRESS_H, Colors.withAlpha(Colors.BORDER, 0.65f * alpha))
        if (barW > 0) {
            UIRenderer.fill(graphics, 1, barY, barW, PROGRESS_H, Colors.withAlpha(accent, 0.90f * alpha))
        }
    }

    private fun easeOutCubic(t: Float): Float {
        val inv = 1f - t.coerceIn(0f, 1f)
        return 1f - inv * inv * inv
    }

    companion object {
        private const val FIXED_WIDTH = 224
        private const val FIXED_HEIGHT = 42
        private const val MAX_BODY_LINES = 2
        private const val PAD_LEFT = 8
        private const val PAD_RIGHT = 10
        private const val PAD_Y = 5
        private const val ICON_SIZE = 14
        private const val ICON_GAP = 8
        private const val LINE_HEIGHT = 10
        private const val PROGRESS_H = 2
        private const val RIGHT_MARGIN = 6
        private const val TOP_MARGIN = 6
        private const val SLOT_GAP = 4
        private const val OFF_PAD = 12
        const val DEFAULT_DURATION_MS = 4500L

        val RESTART_TOKEN = Any()

        fun show(
            title: Component,
            message: Component? = null,
            tone: Tone = Tone.INFO,
            durationMs: Long = DEFAULT_DURATION_MS,
            token: Any = Toast.NO_TOKEN
        ) {
            val mc = Minecraft.getInstance()
            val toast = ArgonToast(title, message, tone, durationMs, token)
            mc.gui.toastManager().addToast(toast)
        }

        fun info(title: Component, message: Component? = null, token: Any = Toast.NO_TOKEN) =
            show(title, message, Tone.INFO, DEFAULT_DURATION_MS, token)

        fun warning(title: Component, message: Component? = null, token: Any = Toast.NO_TOKEN) =
            show(title, message, Tone.WARNING, DEFAULT_DURATION_MS, token)

        fun error(title: Component, message: Component? = null, token: Any = Toast.NO_TOKEN) =
            show(title, message, Tone.ERROR, DEFAULT_DURATION_MS, token)
    }
}
