package com.ryanbond.tuner212.dsp

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

internal object Autocorrelation {
    fun normalized(samples: DoubleArray, tau: Int): Double {
        if (tau <= 0 || tau >= samples.size) return 0.0
        val n = samples.size - tau
        var num = 0.0
        var a = 0.0
        var b = 0.0
        for (i in 0 until n) {
            val x = samples[i]
            val y = samples[i + tau]
            num += x * y
            a += x * x
            b += y * y
        }
        val denom = sqrt(a * b)
        return if (denom > 1e-12) num / denom else 0.0
    }

    fun scoreAtHz(samples: DoubleArray, sampleRate: Double, hz: Double): Double {
        if (hz <= 0.0) return 0.0
        val tau = sampleRate / hz
        val t0 = tau.toInt()
        val frac = tau - t0
        val c0 = normalized(samples, t0)
        val c1 = normalized(samples, min(samples.size - 1, t0 + 1))
        return (c0 * (1.0 - frac) + c1 * frac).coerceIn(-1.0, 1.0)
    }

    fun bestPeakHz(
        samples: DoubleArray,
        sampleRate: Double,
        minHz: Double,
        maxHz: Double,
    ): Pair<Double, Double>? {
        val tauMin = max(2, (sampleRate / maxHz).toInt())
        val tauMax = min(samples.size / 2 - 1, (sampleRate / minHz).toInt() + 1)
        if (tauMax <= tauMin) return null
        var bestTau = tauMin
        var best = -1.0
        val corr = DoubleArray(tauMax + 1)
        for (tau in tauMin..tauMax) {
            corr[tau] = normalized(samples, tau)
            if (corr[tau] > best) {
                best = corr[tau]
                bestTau = tau
            }
        }
        if (best < 0.15) return null
        val refined = if (bestTau in (tauMin + 1) until tauMax) {
            val s0 = corr[bestTau - 1]
            val s1 = corr[bestTau]
            val s2 = corr[bestTau + 1]
            val denom = 2.0 * (2.0 * s1 - s2 - s0)
            if (denom != 0.0) bestTau + ((s2 - s0) / denom).coerceIn(-1.0, 1.0) else bestTau.toDouble()
        } else {
            bestTau.toDouble()
        }
        return (sampleRate / refined) to best
    }
}
