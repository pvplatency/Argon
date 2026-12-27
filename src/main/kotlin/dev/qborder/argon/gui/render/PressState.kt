package dev.qborder.argon.gui.render

class PressState(private val durationMs: Float = 80f) {
    private var pressed = false
    private var pressTime = -1L
    private var releaseTime = -1L

    fun update(isPressed: Boolean) {
        val now = System.currentTimeMillis()
        if (isPressed && !pressed) pressTime = now
        else if (!isPressed && pressed) releaseTime = now
        pressed = isPressed
    }

    fun multiplier(): Float {
        if (pressed) {
            if (pressTime < 0) return 0f
            return ((System.currentTimeMillis() - pressTime) / durationMs).coerceIn(0f, 1f)
        }
        if (releaseTime < 0) return 0f
        return (1f - (System.currentTimeMillis() - releaseTime) / durationMs).coerceIn(0f, 1f)
    }
}
