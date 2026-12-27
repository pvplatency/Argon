package dev.qborder.argon.util

import kotlin.math.max
import kotlin.math.min

object FuzzyMatcher {
    private const val SCORE_EXACT = 100
    private const val SCORE_STARTS_WITH = 80
    private const val SCORE_CONTAINS = 60
    private const val SCORE_FUZZY_BASE = 40
    private const val BONUS_CONSECUTIVE = 8
    private const val BONUS_WORD_BOUNDARY = 10
    private const val PENALTY_GAP = 3
    private const val MIN_SCORE_THRESHOLD = 20

    fun matches(text: String, query: String): Boolean = score(text, query) >= MIN_SCORE_THRESHOLD

    fun score(text: String, query: String): Int {
        if (query.isEmpty()) return SCORE_EXACT
        if (text.isEmpty()) return 0

        val lowerText = text.lowercase()
        val lowerQuery = query.lowercase()

        if (lowerText == lowerQuery) return SCORE_EXACT
        if (lowerText.startsWith(lowerQuery)) return SCORE_STARTS_WITH
        if (lowerText.contains(lowerQuery)) return SCORE_CONTAINS

        return fuzzyScore(lowerText, lowerQuery)
    }

    private fun fuzzyScore(text: String, query: String): Int {
        var textIdx = 0
        var queryIdx = 0
        var score = SCORE_FUZZY_BASE
        var consecutive = 0
        var matched = 0
        var lastMatchIdx = -2

        while (textIdx < text.length && queryIdx < query.length) {
            if (text[textIdx] == query[queryIdx]) {
                matched++
                if (textIdx == lastMatchIdx + 1) {
                    consecutive++
                    score += BONUS_CONSECUTIVE * min(consecutive, 4)
                } else {
                    consecutive = 0
                    val gap = textIdx - (lastMatchIdx + 1)
                    score -= PENALTY_GAP * min(gap, 5)
                }
                if (textIdx == 0 || !text[textIdx - 1].isLetterOrDigit()) {
                    score += BONUS_WORD_BOUNDARY
                }
                lastMatchIdx = textIdx
                queryIdx++
            }
            textIdx++
        }

        if (queryIdx < query.length) return 0
        val coverage = matched.toFloat() / query.length
        return max(0, (score * coverage).toInt())
    }
}
