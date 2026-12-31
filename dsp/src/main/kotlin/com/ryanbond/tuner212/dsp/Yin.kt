package com.ryanbond.tuner212.dsp

import kotlin.math.max
import kotlin.math.min

internal data class YinResult(
    val tau: Double,
    val frequencyHz: Double,
    val confidence: Double,
)

/**
 * YIN pitch estimator (de Cheveigné & Kawahara) applied to the firing envelope.
 * Cumulative-mean normalization prefers the true period over stronger harmonics.
 */
internal object Yin {
    fun estimate(
        samples: DoubleArray,
        sampleRate: Double,
        minHz: Double,
        maxHz: Double,
        threshold: Double,
    ): YinResult? {
        if (samples.size < 32 || sampleRate <= 0.0) return null

        val tauMin = max(2, (sampleRate / maxHz).toInt())
        val tauMax = min(samples.size / 2 - 1, (sampleRate / minHz).toInt() + 2)
        if (tauMax <= tauMin + 2) return null

        val diff = DoubleArray(tauMax + 1)
        val limit = samples.size - tauMax
        if (limit < 16) return null

        for (tau in 1..tauMax) {
            var sum = 0.0
            for (i in 0 until limit) {
                val d = samples[i] - samples[i + tau]
                sum += d * d
            }
            diff[tau] = sum
        }

        val cmnd = DoubleArray(tauMax + 1)
        cmnd[0] = 1.0
        var running = 0.0
        for (tau in 1..tauMax) {
            running += diff[tau]
            cmnd[tau] = if (running > 0.0) diff[tau] * tau / running else 1.0
        }

        var tauEst = -1
        var tau = tauMin
        while (tau < tauMax) {
            if (cmnd[tau] < threshold) {
                while (tau + 1 <= tauMax && cmnd[tau + 1] < cmnd[tau]) tau++
                tauEst = tau
                break
            }
            tau++
        }

        if (tauEst < 0) {
            var best = tauMin
            for (t in tauMin..tauMax) {
                if (cmnd[t] < cmnd[best]) best = t
            }
            if (cmnd[best] > 0.55) return null
            tauEst = best
        }

        val refined = parabolicTau(cmnd, tauEst)
        if (refined <= 0.0) return null
        val hz = sampleRate / refined
        val conf = (1.0 - cmnd[tauEst].coerceIn(0.0, 1.0)).coerceIn(0.0, 1.0)
        return YinResult(refined, hz, conf)
    }

    private fun parabolicTau(cmnd: DoubleArray, tau: Int): Double {
        if (tau <= 0 || tau >= cmnd.size - 1) return tau.toDouble()
        val s0 = cmnd[tau - 1]
        val s1 = cmnd[tau]
        val s2 = cmnd[tau + 1]
        val denom = 2.0 * (2.0 * s1 - s2 - s0)
        if (denom == 0.0) return tau.toDouble()
        val delta = (s2 - s0) / denom
        return tau + delta.coerceIn(-1.0, 1.0)
    }
}
