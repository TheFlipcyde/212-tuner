package com.ryanbond.tuner212.dsp

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

internal data class PeakIntervalResult(
    val frequencyHz: Double,
    val confidence: Double,
    val peakCount: Int,
)

/**
 * Counts exhaust-pulse peaks on the loudness envelope.
 *
 * Alternating 4-stroke loudness can make autocorrelation prefer every other
 * pulse. Peak spacing still follows every combustion event, which is the
 * firing rate we want. Weak pulses are recovered by looking halfway between
 * long gaps. A peak train is kept only when the envelope actually repeats at
 * that spacing; a stumble or a handful of ticks otherwise looks like a fast
 * regular pulse train.
 */
internal object PeakInterval {
    fun estimate(
        envelope: DoubleArray,
        sampleRate: Double,
        minHz: Double,
        maxHz: Double,
    ): PeakIntervalResult? {
        if (envelope.size < 32 || sampleRate <= 0.0) return null

        var mean = 0.0
        for (v in envelope) mean += v
        mean /= envelope.size
        var varSum = 0.0
        for (v in envelope) {
            val d = v - mean
            varSum += d * d
        }
        val std = sqrt(varSum / envelope.size)
        if (std < 1e-6) return null

        // Keep peaks at least about 0.72 of the shortest allowed firing period
        // apart so a tick between exhaust barks is not counted as another firing.
        val minDist = max(2, (sampleRate / maxHz * 0.72).toInt())
        val strong = findPeaks(envelope, mean + 0.18 * std, minDist)
        if (strong.size < 4) return null

        val strongIntervals = intervals(strong)
        val medianStrong = median(strongIntervals)
        // If every other pulse was missed, every gap is ~2 periods and none
        // looks "long" relative to the median. Look for a quieter peak near
        // each midpoint; if most gaps have one, the true period is half.
        val recovered = strong.toMutableList()
        val weakThreshold = mean - 0.10 * std
        var midpointHits = 0
        for (i in 0 until strong.size - 1) {
            val gap = strong[i + 1] - strong[i]
            val mid = (strong[i] + strong[i + 1]) / 2
            val search = (gap * 0.28).toInt().coerceAtLeast(2)
            var best = -1
            var bestV = weakThreshold
            val from = (mid - search).coerceAtLeast(strong[i] + minDist)
            val to = (mid + search).coerceAtMost(strong[i + 1] - minDist)
            if (from <= to) {
                for (j in from..to) {
                    if (j <= 0 || j >= envelope.size - 1) continue
                    val v = envelope[j]
                    if (v >= envelope[j - 1] && v >= envelope[j + 1] && v > bestV) {
                        bestV = v
                        best = j
                    }
                }
            }
            if (best > 0) {
                recovered += best
                midpointHits++
            }
        }
        val midpointFraction = midpointHits.toDouble() / (strong.size - 1).coerceAtLeast(1)
        if (midpointFraction < 0.45) {
            recovered.clear()
            recovered.addAll(strong)
        }
        recovered.sort()
        val peaks = recovered.distinct()
        if (peaks.size < 6) return null

        val kept = intervals(peaks).filter { it < median(intervals(peaks)) * 1.55 && it > median(intervals(peaks)) * 0.55 }
        if (kept.size < 4) return null
        val refined = median(kept)
        if (refined <= 1.0) return null
        var hz = sampleRate / refined
        if (hz < minHz * 0.85 || hz > maxHz * 1.1) return null

        val ac = Autocorrelation.scoreAtHz(envelope, sampleRate, hz)
        val half = hz / 2.0
        val acHalf = if (half >= minHz * 0.85) Autocorrelation.scoreAtHz(envelope, sampleRate, half) else -1.0
        // Double-counted peaks: the fast spacing barely repeats, while half
        // that rate does. A real 3600 RPM train still correlates at the fast rate
        // even when every other pulse is louder.
        if (ac < 0.30 && acHalf > 0.38 && acHalf > ac + 0.15) {
            hz = half
        }
        val supported = Autocorrelation.scoreAtHz(envelope, sampleRate, hz)
        if (supported < 0.42) return null

        var mad = 0.0
        for (v in kept) mad += abs(v - refined)
        mad /= kept.size
        val regularity = (1.0 - (mad / refined).coerceIn(0.0, 1.0))
        val coverage = (kept.size / 12.0).coerceIn(0.35, 1.0)
        val confidence = (0.40 * regularity + 0.25 * coverage + 0.35 * supported.coerceIn(0.0, 1.0)).coerceIn(0.0, 1.0)
        return PeakIntervalResult(hz, confidence, peaks.size)
    }

    private fun findPeaks(envelope: DoubleArray, threshold: Double, minDist: Int): List<Int> {
        val peaks = mutableListOf<Int>()
        var i = 1
        while (i < envelope.size - 1) {
            val v = envelope[i]
            val wideMax = (i - 2..i + 2).all { j -> j == i || j !in envelope.indices || envelope[j] <= v }
            if (v >= threshold && wideMax && v >= envelope[i - 1] && v >= envelope[i + 1]) {
                if (peaks.isEmpty() || i - peaks.last() >= minDist) {
                    peaks += i
                    i += minDist
                    continue
                } else if (v > envelope[peaks.last()]) {
                    peaks[peaks.lastIndex] = i
                }
            }
            i++
        }
        return peaks
    }

    private fun intervals(peaks: List<Int>): List<Double> {
        if (peaks.size < 2) return emptyList()
        return List(peaks.size - 1) { (peaks[it + 1] - peaks[it]).toDouble() }
    }

    private fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }
}
