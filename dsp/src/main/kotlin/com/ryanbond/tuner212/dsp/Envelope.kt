package com.ryanbond.tuner212.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

internal data class EnvelopeSignal(
    val samples: DoubleArray,
    val sampleRate: Double,
)

/**
 * Turns a raw microphone buffer into a low-rate amplitude envelope that
 * follows exhaust firing pulses rather than the broadband roar.
 */
internal object EnvelopeExtractor {
    private const val TARGET_RATE = 1000.0

    fun extract(pcm: FloatArray, sampleRate: Int): EnvelopeSignal {
        require(sampleRate > 0)
        if (pcm.isEmpty()) return EnvelopeSignal(DoubleArray(0), TARGET_RATE)

        val hop = max(1, (sampleRate / TARGET_RATE).toInt())
        val win = max(hop, (sampleRate * 0.006).toInt())
        val count = max(0, (pcm.size - win) / hop + 1)
        val env = DoubleArray(count)
        var idx = 0
        var start = 0
        while (idx < count) {
            var sumSq = 0.0
            var peak = 0.0
            val end = min(pcm.size, start + win)
            for (i in start until end) {
                val v = pcm[i].toDouble()
                sumSq += v * v
                peak = max(peak, abs(v))
            }
            val n = (end - start).coerceAtLeast(1)
            val rms = sqrt(sumSq / n)
            // Blend RMS with peak so sharp exhaust pulses stay visible.
            env[idx] = 0.65 * rms + 0.35 * peak
            idx++
            start += hop
        }

        val envRate = sampleRate.toDouble() / hop
        highPassInPlace(env, envRate, cutoffHz = 6.0)
        lowPassInPlace(env, envRate, cutoffHz = 90.0)
        removeMean(env)
        return EnvelopeSignal(env, envRate)
    }

    fun rms(pcm: FloatArray): Double {
        if (pcm.isEmpty()) return 0.0
        var sum = 0.0
        for (v in pcm) sum += v * v
        return sqrt(sum / pcm.size)
    }

    private fun removeMean(x: DoubleArray) {
        if (x.isEmpty()) return
        var mean = 0.0
        for (v in x) mean += v
        mean /= x.size
        for (i in x.indices) x[i] -= mean
    }

    private fun lowPassInPlace(x: DoubleArray, sampleRate: Double, cutoffHz: Double) {
        if (x.isEmpty()) return
        val rc = 1.0 / (2.0 * PI * cutoffHz)
        val dt = 1.0 / sampleRate
        val alpha = dt / (rc + dt)
        var y = x[0]
        for (i in x.indices) {
            y += alpha * (x[i] - y)
            x[i] = y
        }
    }

    private fun highPassInPlace(x: DoubleArray, sampleRate: Double, cutoffHz: Double) {
        if (x.isEmpty()) return
        val rc = 1.0 / (2.0 * PI * cutoffHz)
        val dt = 1.0 / sampleRate
        val alpha = rc / (rc + dt)
        var prevX = x[0]
        var prevY = 0.0
        x[0] = 0.0
        for (i in 1 until x.size) {
            val y = alpha * (prevY + x[i] - prevX)
            prevX = x[i]
            prevY = y
            x[i] = y
        }
    }

    /** Hann window used before spectral analysis. */
    fun applyHann(x: DoubleArray): DoubleArray {
        val n = x.size
        if (n <= 1) return x.copyOf()
        val out = DoubleArray(n)
        for (i in 0 until n) {
            val w = 0.5 * (1.0 - cos(2.0 * PI * i / (n - 1)))
            out[i] = x[i] * w
        }
        return out
    }

    fun nextPowerOfTwo(n: Int): Int {
        var p = 1
        while (p < n) p = p shl 1
        return p
    }

    @Suppress("unused")
    private fun expDecay(x: Double) = exp(-x)
}
