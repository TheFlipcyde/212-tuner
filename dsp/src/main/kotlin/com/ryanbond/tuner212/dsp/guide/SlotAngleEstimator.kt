package com.ryanbond.tuner212.dsp.guide

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

data class SlotAngleEstimate(
    /** Slot orientation in degrees, 0–180. A slot looks the same after a half turn. */
    val degrees: Float,
    val confidence: Float,
)

data class MeasuredTurn(
    val clockwiseEighths: Double,
    val deltaDegrees: Float,
    val confidence: Float,
)

/**
 * Estimates a slotted screw head's orientation from the tracked luminance patch.
 * The dark slot is treated as a 180-degree feature, so frame-to-frame deltas
 * unwrap inside ±90°. 45° is one eighth-turn.
 */
object SlotAngleEstimator {
    fun estimate(image: GrayImage, cx: Int, cy: Int, radius: Int = 10): SlotAngleEstimate {
        val r = radius.coerceAtLeast(4)
        if (image.width < r * 2 + 1 || image.height < r * 2 + 1) {
            return SlotAngleEstimate(0f, 0f)
        }
        val x0 = cx.coerceIn(r, image.width - 1 - r)
        val y0 = cy.coerceIn(r, image.height - 1 - r)

        var bestAngle = 0.0
        var bestScore = Double.NEGATIVE_INFINITY
        var scoreSum = 0.0
        var count = 0
        val scores = DoubleArray(36)
        for (i in 0 until 36) {
            val theta = i * PI / 36.0
            val score = slotScore(image, x0, y0, r, theta)
            scores[i] = score
            scoreSum += score
            count++
            if (score > bestScore) {
                bestScore = score
                bestAngle = theta
            }
        }
        val mean = scoreSum / count
        var varSum = 0.0
        for (s in scores) {
            val d = s - mean
            varSum += d * d
        }
        val std = kotlin.math.sqrt(varSum / count).coerceAtLeast(1e-3)
        val peakiness = ((bestScore - mean) / std).toFloat()
        val confidence = ((peakiness - 0.6f) / 2.2f).coerceIn(0f, 1f)
        val degrees = ((bestAngle * 180.0 / PI) % 180.0).toFloat()
        return SlotAngleEstimate(degrees, confidence)
    }

    fun unwrapDelta(previousDeg: Float, nextDeg: Float): Float {
        var delta = nextDeg - previousDeg
        while (delta > 90f) delta -= 180f
        while (delta < -90f) delta += 180f
        return delta
    }

    fun eighthsFromDegrees(deltaDegrees: Float): Double = deltaDegrees / 45.0

    private fun slotScore(image: GrayImage, cx: Int, cy: Int, radius: Int, theta: Double): Double {
        val dx = cos(theta)
        val dy = sin(theta)
        val px = -dy
        val py = dx
        var along = 0.0
        var beside = 0.0
        var nAlong = 0
        var nBeside = 0
        for (t in -radius..radius) {
            val x = (cx + dx * t).toInt()
            val y = (cy + dy * t).toInt()
            along += image.luminance(x, y)
            nAlong++
            if (abs(t) > 1) {
                beside += image.luminance((cx + px * 2 + dx * t).toInt(), (cy + py * 2 + dy * t).toInt())
                beside += image.luminance((cx - px * 2 + dx * t).toInt(), (cy - py * 2 + dy * t).toInt())
                nBeside += 2
            }
        }
        val meanAlong = along / nAlong
        val meanBeside = if (nBeside == 0) meanAlong else beside / nBeside
        // Dark slot: beside is brighter than along the slot.
        return meanBeside - meanAlong
    }
}

class TurnAccumulator(
    private val minConfidence: Float = 0.38f,
    private val emitDegrees: Float = 32f,
) {
    private var lastDegrees: Float? = null
    private var accumulated = 0f
    private var lastConfidence = 0f

    fun reset() {
        lastDegrees = null
        accumulated = 0f
        lastConfidence = 0f
    }

    fun push(estimate: SlotAngleEstimate): MeasuredTurn? {
        lastConfidence = estimate.confidence
        if (estimate.confidence < minConfidence) return null
        val previous = lastDegrees
        lastDegrees = estimate.degrees
        if (previous == null) return null
        val delta = SlotAngleEstimator.unwrapDelta(previous, estimate.degrees)
        if (abs(delta) < 1.2f) return null
        accumulated += delta
        if (abs(accumulated) < emitDegrees) return null
        val eighths = SlotAngleEstimator.eighthsFromDegrees(accumulated)
        val reported = MeasuredTurn(
            clockwiseEighths = eighths,
            deltaDegrees = accumulated,
            confidence = estimate.confidence,
        )
        accumulated = 0f
        return reported
    }

    fun pendingDegrees(): Float = accumulated
    fun confidence(): Float = lastConfidence
}

fun GrayImage.drawSlotScrew(
    cx: Int,
    cy: Int,
    radius: Int,
    slotDegrees: Float,
    head: Int = 190,
    slot: Int = 35,
    background: Int = 70,
): GrayImage {
    val out = pixels.copyOf()
    val theta = slotDegrees * PI.toFloat() / 180f
    val dx = cos(theta)
    val dy = sin(theta)
    for (y in 0 until height) {
        for (x in 0 until width) {
            val dist = hypot((x - cx).toFloat(), (y - cy).toFloat())
            val idx = y * width + x
            out[idx] = when {
                dist > radius + 1 -> background.toByte()
                dist > radius - 1 -> (head - 40).coerceAtLeast(0).toByte()
                else -> {
                    val vx = (x - cx).toFloat()
                    val vy = (y - cy).toFloat()
                    val along = abs(vx * dy - vy * dx)
                    if (along <= 1.3f && dist <= radius - 1) slot.toByte() else head.toByte()
                }
            }
        }
    }
    return GrayImage(width, height, out)
}
