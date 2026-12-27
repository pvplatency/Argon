package dev.qborder.argon.gui.render.blur

import com.mojang.blaze3d.buffers.Std140Builder
import java.nio.ByteBuffer
import kotlin.math.exp
import kotlin.math.max

object BlurUniforms {
    const val BLUR_UBO_SIZE = 128
    const val EFFECT_UBO_SIZE = 48
    const val GLASS_UBO_SIZE = 96

    private var cachedRadius = -1f
    private var centerWeight = 1f
    private var pairCount = 0
    private var tailOffset = 0f
    private var tailWeight = 0f
    private val pairOffsets = FloatArray(12)
    private val pairWeights = FloatArray(12)

    private fun gaussian(offset: Float, sigma: Float): Float {
        return exp((-(offset * offset) / (2.0 * sigma * sigma))).toFloat()
    }

    private fun rebuildTaps(radius: Float) {
        val clamped = radius.coerceIn(0f, 24f)
        if (kotlin.math.abs(clamped - cachedRadius) < 0.001f) return
        cachedRadius = clamped
        val maxTap = clamped.toInt()
        val sigma = max(clamped * 0.5f, 0.001f)

        centerWeight = gaussian(0f, sigma)
        pairCount = 0
        tailOffset = 0f
        tailWeight = 0f
        pairOffsets.fill(0f)
        pairWeights.fill(0f)

        var k = 1
        while (k + 1 <= maxTap && pairCount < 12) {
            val w1 = gaussian(k.toFloat(), sigma)
            val w2 = gaussian((k + 1).toFloat(), sigma)
            val wSum = w1 + w2
            pairOffsets[pairCount] = if (wSum > 0f) (k * w1 + (k + 1) * w2) / wSum else k.toFloat()
            pairWeights[pairCount] = wSum
            pairCount++
            k += 2
        }

        if (k <= maxTap) {
            tailOffset = k.toFloat()
            tailWeight = gaussian(tailOffset, sigma)
        }
    }

    fun writeBlurUbo(
        buf: ByteBuffer,
        dirX: Float,
        dirY: Float,
        texelW: Float,
        texelH: Float,
        radius: Float
    ) {
        rebuildTaps(radius)
        val b = Std140Builder.intoBuffer(buf)
        b.putVec4(dirX, dirY, texelW, texelH)
        b.putVec4(centerWeight, pairCount.toFloat(), tailOffset, tailWeight)
        for (v in 0 until 3) {
            val base = v * 4
            b.putVec4(pairOffsets[base], pairOffsets[base + 1], pairOffsets[base + 2], pairOffsets[base + 3])
        }
        for (v in 0 until 3) {
            val base = v * 4
            b.putVec4(pairWeights[base], pairWeights[base + 1], pairWeights[base + 2], pairWeights[base + 3])
        }
    }

    fun writeEffectUbo(
        buf: ByteBuffer,
        screenW: Float,
        screenH: Float,
        boxX: Float,
        boxY: Float,
        boxW: Float,
        boxH: Float,
        cornerRadius: Float,
        opacity: Float,
        dimAlpha: Float,
        panelOnly: Boolean
    ) {
        val b = Std140Builder.intoBuffer(buf)
        b.putVec4(screenW, screenH, 0f, 0f)
        b.putVec4(boxX, boxY, boxW, boxH)
        b.putVec4(cornerRadius, opacity, dimAlpha, if (panelOnly) 1f else 0f)
    }

    fun writeGlassUbo(
        buf: ByteBuffer,
        screenW: Float,
        screenH: Float,
        boxX: Float,
        boxY: Float,
        boxW: Float,
        boxH: Float,
        cornerRadius: Float,
        bevelZRadius: Float,
        refraction: Float,
        chroma: Float,
        edgeHighlight: Float,
        specular: Float,
        fresnel: Float,
        noise: Float,
        opacity: Float,
        saturation: Float,
        tint: Float,
        brightness: Float,
        shadowOpacity: Float,
        shadowSpread: Float,
        shadowOffsetY: Float,
        dimAlpha: Float
    ) {
        val b = Std140Builder.intoBuffer(buf)
        b.putVec4(screenW, screenH, 0f, 0f)
        b.putVec4(boxX, boxY, boxW, boxH)
        b.putVec4(cornerRadius, bevelZRadius, refraction, chroma)
        b.putVec4(edgeHighlight, specular, fresnel, noise)
        b.putVec4(opacity, saturation, tint, brightness)
        b.putVec4(shadowOpacity, shadowSpread, shadowOffsetY, dimAlpha)
    }
}
