package dev.qborder.argon.gui.options

import kotlin.math.abs
import kotlin.math.roundToInt

class ExpandState(val defaultExpanded: Boolean = false) {
    private companion object {
        const val EXPAND_DURATION_SEC = 0.21f
        const val COLLAPSE_DURATION_SEC = 0.17f
        const val MIN_DURATION_SCALE = 0.15f
        const val MAX_DT_SEC = 0.05f
    }

    var expanded: Boolean = defaultExpanded
        private set

    var animationProgress: Float = if (defaultExpanded) 1f else 0f
        private set

    private var startProgress: Float = animationProgress
    private var targetProgress: Float = animationProgress
    private var elapsedSec: Float = 0f
    private var durationSec: Float = EXPAND_DURATION_SEC
    private var lastFrameNanos: Long = 0L

    val isAnimating: Boolean
        get() = abs(animationProgress - targetProgress) > 0.0005f

    val shouldRenderChildren: Boolean
        get() = animationProgress > 0.001f

    fun toggle() {
        setExpanded(!expanded)
    }

    fun setExpanded(value: Boolean) {
        if (expanded == value && targetProgress == (if (value) 1f else 0f)) return
        expanded = value
        startProgress = animationProgress
        targetProgress = if (value) 1f else 0f
        val dist = abs(targetProgress - startProgress)
        if (dist <= 0.0005f) {
            animationProgress = targetProgress
            elapsedSec = 0f
            lastFrameNanos = 0L
            return
        }
        val baseDuration = if (value) EXPAND_DURATION_SEC else COLLAPSE_DURATION_SEC
        durationSec = baseDuration * dist.coerceAtLeast(MIN_DURATION_SCALE)
        elapsedSec = 0f
        lastFrameNanos = System.nanoTime()
    }

    fun reset() {
        expanded = defaultExpanded
        val initial = if (defaultExpanded) 1f else 0f
        animationProgress = initial
        startProgress = initial
        targetProgress = initial
        elapsedSec = 0f
        lastFrameNanos = 0L
    }

    fun forceProgress(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        animationProgress = clamped
        startProgress = clamped
        targetProgress = if (expanded) 1f else 0f
        elapsedSec = 0f
        lastFrameNanos = 0L
    }

    fun tick() {
        if (animationProgress == targetProgress) {
            lastFrameNanos = 0L
            return
        }
        val now = System.nanoTime()
        val dtSec = if (lastFrameNanos == 0L) {
            1f / 60f
        } else {
            ((now - lastFrameNanos) * 1e-9).toFloat().coerceIn(0f, MAX_DT_SEC)
        }
        lastFrameNanos = now
        elapsedSec += dtSec
        val t = (elapsedSec / durationSec).coerceIn(0f, 1f)
        if (t >= 1f) {
            animationProgress = targetProgress
            lastFrameNanos = 0L
            return
        }
        val inv = 1f - t
        val eased = 1f - inv * inv * inv
        animationProgress = startProgress + (targetProgress - startProgress) * eased
    }

    fun childrenHeight(count: Int, optionH: Int, gap: Int): Int =
        (count * (optionH + gap) * animationProgress).roundToInt()
}
