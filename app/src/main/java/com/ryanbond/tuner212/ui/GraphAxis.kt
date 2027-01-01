package com.ryanbond.tuner212.ui

import kotlin.math.ceil
import kotlin.math.roundToInt

/** Tick choices for the Live RPM graph. */
object GraphAxis {
    const val HOP_SEC = 0.20f
    const val EMPTY_SPAN_SEC = 30f

    fun rpmTicks(minRpm: Float, maxRpm: Float): List<Int> {
        val lo = minRpm
        val hi = maxRpm.coerceAtLeast(lo + 100f)
        val span = hi - lo
        val step = when {
            span <= 800f -> 200
            span <= 2000f -> 500
            span <= 5000f -> 1000
            else -> 2000
        }
        val ticks = mutableListOf<Int>()
        var value = (ceil(lo / step.toFloat()) * step).toInt()
        if (value < lo) value += step
        while (value <= hi + 0.01f) {
            ticks += value
            value += step
        }
        val loInt = lo.roundToInt()
        val hiInt = hi.roundToInt()
        val gap = span * 0.12f
        if (ticks.none { kotlin.math.abs(it - loInt) < gap }) ticks.add(0, loInt)
        if (ticks.none { kotlin.math.abs(it - hiInt) < gap }) ticks.add(hiInt)
        return ticks.distinct().sorted()
    }

    fun agesOrHop(sampleCount: Int, agesSec: List<Float>): List<Float> {
        if (agesSec.size == sampleCount) return agesSec
        if (sampleCount <= 0) return emptyList()
        return List(sampleCount) { index -> (sampleCount - 1 - index) * HOP_SEC }
    }

    fun timeSpanSec(sampleCount: Int, agesSec: List<Float>): Float {
        val oldest = agesSec.maxOrNull()
        if (oldest != null && oldest > 0.05f) return oldest.coerceAtLeast(2f)
        if (sampleCount >= 2) return ((sampleCount - 1) * HOP_SEC).coerceAtLeast(2f)
        return EMPTY_SPAN_SEC
    }

    fun timeTicks(spanSec: Float): List<Int> {
        val span = spanSec.coerceAtLeast(2f)
        val step = when {
            span <= 6f -> 2
            span <= 16f -> 5
            span <= 45f -> 10
            else -> 15
        }
        val ticks = mutableListOf(0)
        var age = step
        while (age < span - step * 0.4f) {
            ticks += age
            age += step
        }
        val end = span.roundToInt().coerceAtLeast(1)
        // Keep the oldest label only when it will not collide with the previous tick.
        if (end - ticks.last() >= step * 0.55f) ticks += end
        return ticks
    }
}
