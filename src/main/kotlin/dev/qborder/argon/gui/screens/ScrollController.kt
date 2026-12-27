package dev.qborder.argon.gui.screens

import dev.qborder.argon.gui.input.InputPoller
import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

class ScrollController(
    private val pageView: () -> PageView
) {
    companion object {
        const val LERP_SPEED = 0.35f
        const val IMPULSE = 8f
        const val FRICTION = 0.86f
        const val VELOCITY_THRESHOLD = 0.5f

        const val OVERSCROLL_SPRING = 0.45f
        const val OVERSCROLL_RESISTANCE = 0.05f
        const val OVERSCROLL_SNAP = 1.0f
        const val MAX_OVERSCROLL = 80f
        const val REFERENCE_FPS = 60.0
        const val MAX_DT_SECONDS = 0.05
        private val LOG_FRICTION = ln(FRICTION.toDouble())

        const val HIT_PADDING = 3
    }

    var scrollOffset: Float
        get() = pageView().scrollOffset
        set(value) { pageView().scrollOffset = value }

    var targetScroll: Float
        get() = pageView().targetScroll
        set(value) { pageView().targetScroll = value }

    var maxScroll: Float = 0f
    private var velocity: Float = 0f

    private var dragging = false
    private var grabOffsetInThumb = 0
    private var lastFrameNanos = 0L

    val isDragging: Boolean get() = dragging

    fun tick() {
        val now = System.nanoTime()
        val dtSec = if (lastFrameNanos == 0L) {
            1.0 / REFERENCE_FPS
        } else {
            ((now - lastFrameNanos) * 1e-9).coerceIn(0.0, MAX_DT_SECONDS)
        }
        lastFrameNanos = now

        val ticks = dtSec * REFERENCE_FPS
        if (ticks <= 0.0) return

        val frictionFactor = FRICTION.toDouble().pow(ticks)
        val springFactor = (1.0 - (1.0 - OVERSCROLL_SPRING).pow(ticks)).toFloat()
        val lerpFactor = (1.0 - (1.0 - LERP_SPEED).pow(ticks)).toFloat()

        val safeMax = maxScroll.coerceAtLeast(0f)
        val spring = when {
            targetScroll < 0f -> -targetScroll * springFactor
            targetScroll > safeMax -> (safeMax - targetScroll) * springFactor
            else -> 0f
        }

        val resistance = overscrollResistanceFactor(targetScroll, safeMax)
        val displacement = (velocity.toDouble() * (frictionFactor - 1.0) / LOG_FRICTION).toFloat()

        targetScroll += displacement * resistance + spring
        velocity = (velocity * frictionFactor).toFloat()

        if (velocity > 0f && targetScroll > safeMax + MAX_OVERSCROLL) {
            targetScroll = safeMax + MAX_OVERSCROLL
            velocity = 0f
        } else if (velocity < 0f && targetScroll < -MAX_OVERSCROLL) {
            targetScroll = -MAX_OVERSCROLL
            velocity = 0f
        }

        if (targetScroll < 0f && targetScroll > -OVERSCROLL_SNAP) targetScroll = 0f
        if (targetScroll > safeMax && targetScroll < safeMax + OVERSCROLL_SNAP) {
            targetScroll = safeMax
        }

        val inRange = targetScroll >= 0f && targetScroll <= safeMax
        if (abs(velocity) < VELOCITY_THRESHOLD && inRange) velocity = 0f

        val diff = targetScroll - scrollOffset
        if (diff * diff < 0.25f) scrollOffset = targetScroll
        else scrollOffset += diff * lerpFactor
    }

    fun applyWheelImpulse(verticalAmount: Float) {
        val resistance = overscrollResistanceFactor(targetScroll, maxScroll)
        velocity -= verticalAmount * IMPULSE * resistance
    }

    fun killVelocity() {
        velocity = 0f
        targetScroll = targetScroll.coerceIn(0f, maxScroll.coerceAtLeast(0f))
    }

    fun reset() {
        scrollOffset = 0f
        targetScroll = 0f
        velocity = 0f
        dragging = false
        grabOffsetInThumb = 0
        lastFrameNanos = 0L
    }

    fun layoutFor(contentX: Int, contentY: Int, contentW: Int, contentH: Int): OptionRenderer.ScrollbarLayout? =
        OptionRenderer.scrollbarLayout(contentX, contentY, contentW, contentH, scrollOffset, maxScroll)

    fun renderScrollbar(graphics: GuiGraphicsExtractor, contentX: Int, contentY: Int, contentW: Int, contentH: Int) {
        val displayOffset = scrollOffset.coerceIn(0f, maxScroll)
        OptionRenderer.renderScrollbar(graphics, contentX, contentY, contentW, contentH, displayOffset, maxScroll)
    }

    fun onMouseDown(contentX: Int, contentY: Int, contentW: Int, contentH: Int, imx: Int, imy: Int): Boolean {
        val layout = layoutFor(contentX, contentY, contentW, contentH) ?: return false

        val hitLeft = layout.trackX - HIT_PADDING
        val hitRight = layout.trackX + layout.trackW + HIT_PADDING
        if (imx < hitLeft || imx >= hitRight) return false
        if (imy < layout.trackY || imy >= layout.trackY + layout.trackH) return false

        val onThumb = imy >= layout.thumbY && imy < layout.thumbY + layout.thumbH
        if (onThumb) {
            grabOffsetInThumb = imy - layout.thumbY
        } else {
            val desiredThumbTop = imy - layout.thumbH / 2
            val snap = layout.scrollFromThumbTop(desiredThumbTop)
            snapTo(snap)
            grabOffsetInThumb = layout.thumbH / 2
        }

        dragging = true
        velocity = 0f
        InputPoller.isDragging = true
        return true
    }

    fun onMouseDrag(my: Int, contentX: Int, contentY: Int, contentW: Int, contentH: Int): Boolean {
        if (!dragging) return false
        val layout = layoutFor(contentX, contentY, contentW, contentH)
        if (layout == null) {
            endDrag()
            return true
        }
        val newThumbTop = my - grabOffsetInThumb
        snapTo(layout.scrollFromThumbTop(newThumbTop))
        return true
    }

    fun onMouseRelease() {
        if (dragging) endDrag()
    }

    private fun snapTo(value: Float) {
        targetScroll = value
        scrollOffset = value
        velocity = 0f
    }

    private fun endDrag() {
        dragging = false
        grabOffsetInThumb = 0
    }

    private fun overscrollResistanceFactor(target: Float, max: Float): Float {
        val dist = when {
            target < 0f -> -target
            target > max -> target - max
            else -> 0f
        }
        return 1f / (1f + dist * OVERSCROLL_RESISTANCE)
    }
}
