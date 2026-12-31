package com.ryanbond.tuner212.dsp

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

internal data class HpsResult(
    val frequencyHz: Double,
    val confidence: Double,
)

/**
 * Harmonic-product spectrum on the firing envelope. Multiplying downsampled
 * copies of the magnitude spectrum reinforces a fundamental that has energy
 * at integer harmonics, which exhaust pulses usually do.
 */
internal object HarmonicProductSpectrum {
    fun estimate(
        envelope: DoubleArray,
        sampleRate: Double,
        minHz: Double,
        maxHz: Double,
        harmonics: Int = 4,
    ): HpsResult? {
        if (envelope.size < 64) return null
        val windowed = EnvelopeExtractor.applyHann(envelope)
        val n = EnvelopeExtractor.nextPowerOfTwo(windowed.size.coerceAtLeast(128))
        val padded = DoubleArray(n)
        for (i in windowed.indices) padded[i] = windowed[i]
        val mag = Fft.magnitudeSpectrum(padded)
        if (mag.size < 8) return null

        val hpsLen = mag.size / harmonics
        val hps = DoubleArray(hpsLen)
        for (i in 1 until hpsLen) {
            var product = 1.0
            for (h in 1..harmonics) {
                val idx = i * h
                val value = if (idx < mag.size) mag[idx] else 0.0
                product *= max(value, 1e-12)
            }
            hps[i] = product
        }

        val binHz = sampleRate / n
        val minBin = max(1, (minHz / binHz).toInt())
        val maxBin = min(hpsLen - 2, (maxHz / binHz).toInt() + 1)
        if (maxBin <= minBin) return null

        var best = minBin
        for (i in minBin..maxBin) {
            if (hps[i] > hps[best]) best = i
        }

        val refinedBin = parabolicBin(hps, best)
        val hz = refinedBin * binHz
        if (hz < minHz * 0.85 || hz > maxHz * 1.15) return null

        var mean = 0.0
        var count = 0
        for (i in minBin..maxBin) {
            mean += ln(hps[i] + 1e-18)
            count++
        }
        mean /= count.coerceAtLeast(1)
        val peak = ln(hps[best] + 1e-18)
        val conf = ((peak - mean) / 8.0).coerceIn(0.0, 1.0)
        return HpsResult(hz, conf)
    }

    private fun parabolicBin(values: DoubleArray, bin: Int): Double {
        if (bin <= 0 || bin >= values.size - 1) return bin.toDouble()
        val s0 = values[bin - 1]
        val s1 = values[bin]
        val s2 = values[bin + 1]
        val denom = 2.0 * (2.0 * s1 - s2 - s0)
        if (denom == 0.0) return bin.toDouble()
        return bin + ((s2 - s0) / denom).coerceIn(-1.0, 1.0)
    }
}
