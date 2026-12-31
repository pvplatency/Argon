package dev.qborder.argon.gui.screens

object EntryAnimation {

    private const val FADE_MS = 120f
    private const val STAGGER_MS = 20f
    private const val MAX_STAGGER_ROWS = 80

    private var played = false
    private var startMs = 0L
    private var maxRows = 1

    fun onScreenOpen() {
        if (played) return
        played = true
        startMs = System.currentTimeMillis()
        maxRows = 1
    }

    fun updateRowCount(count: Int) {
        val clamped = count.coerceIn(1, MAX_STAGGER_ROWS)
        if (clamped > maxRows) maxRows = clamped
    }

    fun isActive(): Boolean {
        if (startMs == 0L) return false
        val elapsed = System.currentTimeMillis() - startMs
        return elapsed < (FADE_MS + STAGGER_MS * maxRows).toLong()
    }

    fun rowAlpha(rowIndex: Int): Float {
        if (startMs == 0L) return 1f
        val elapsed = (System.currentTimeMillis() - startMs).toFloat()
        val staggeredElapsed = elapsed - rowIndex * STAGGER_MS
        return (staggeredElapsed / FADE_MS).coerceIn(0f, 1f)
    }

    fun reset() {
        played = false
        startMs = 0L
        maxRows = 1
    }
}
