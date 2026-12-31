package com.ryanbond.tuner212.dsp

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Synthetic single-cylinder exhaust audio for unit tests and in-app demo mode.
 *
 * Each combustion event is a short decaying bark plus optional harmonic tones
 * at the firing frequency. Alternating pulse amplitude mimics a 4-stroke's
 * slightly different consecutive cycles.
 */
object SyntheticEngineAudio {
    fun generate(
        rpm: Double,
        mode: EngineMode = EngineMode.FOUR_STROKE,
        durationSec: Double = 2.0,
        sampleRate: Int = 16_000,
        noiseAmplitude: Double = 0.18,
        harmonicStrength: Double = 0.35,
        alternatePulseDepth: Double = 0.12,
        rpmJitter: Double = 0.0,
        seed: Long = 1L,
    ): FloatArray {
        val n = (durationSec * sampleRate).toInt().coerceAtLeast(sampleRate)
        val out = FloatArray(n)
        val rng = Random(seed)
        val firingHz = mode.hzFromRpm(rpm)
        val period = sampleRate / firingHz
        val barkHz = 95.0
        val decay = sampleRate * 0.012

        var tPulse = 0.0
        var pulseIndex = 0
        while (tPulse < n) {
            val jitter = if (rpmJitter > 0.0) (rng.nextDouble() - 0.5) * 2.0 * rpmJitter * period else 0.0
            val center = (tPulse + jitter).toInt()
            val amp = 1.0 + if (pulseIndex % 2 == 0) alternatePulseDepth else -alternatePulseDepth
            val length = (sampleRate * 0.028).toInt()
            for (k in 0 until length) {
                val i = center + k
                if (i !in 0 until n) continue
                val env = exp(-k / decay)
                val bark = sin(2.0 * PI * barkHz * k / sampleRate)
                val click = if (k < 6) 1.0 - k / 6.0 else 0.0
                out[i] = (out[i] + (amp * env * (0.75 * bark + 0.45 * click))).toFloat()
            }
            tPulse += period
            pulseIndex++
        }

        if (harmonicStrength > 0.0) {
            for (i in 0 until n) {
                val t = i.toDouble() / sampleRate
                val fund = sin(2.0 * PI * firingHz * t)
                val h2 = sin(2.0 * PI * 2.0 * firingHz * t)
                val h3 = sin(2.0 * PI * 3.0 * firingHz * t)
                out[i] = (out[i] + harmonicStrength * (0.55 * fund + 0.30 * h2 + 0.15 * h3)).toFloat()
            }
        }

        if (noiseAmplitude > 0.0) {
            for (i in 0 until n) {
                val noise = (rng.nextDouble() * 2.0 - 1.0) * noiseAmplitude
                // Mild high-frequency bias, like exhaust hiss.
                val hiss = (rng.nextDouble() * 2.0 - 1.0) * noiseAmplitude * 0.6
                out[i] = (out[i] + noise + hiss).toFloat()
            }
        }

        // Soft clip
        for (i in 0 until n) {
            val v = out[i]
            out[i] = (v / (1.0f + kotlin.math.abs(v) * 0.35f))
        }
        return out
    }
}
