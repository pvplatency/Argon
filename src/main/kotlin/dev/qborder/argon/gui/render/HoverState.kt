package dev.qborder.argon.gui.render

class HoverState(private val durationMs: Float = 200f) {
    private var hovered = false
    private var startTime = -1L
    private var stopTime = -1L

    fun update(isHovered: Boolean) {
        val now = System.currentTimeMillis()
        if (isHovered && !hovered) startTime = now
        else if (!isHovered && hovered) stopTime = now
        hovered = isHovered
    }

    fun multiplier(): Float {
        if (hovered) {
            if (startTime < 0) return 0f
            return ((System.currentTimeMillis() - startTime) / durationMs).coerceIn(0f, 1f)
        }
        if (stopTime < 0) return 0f
        return (1f - (System.currentTimeMillis() - stopTime) / durationMs).coerceIn(0f, 1f)
    }
}
