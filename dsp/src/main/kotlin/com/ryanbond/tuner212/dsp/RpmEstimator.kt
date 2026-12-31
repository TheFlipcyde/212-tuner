package com.ryanbond.tuner212.dsp

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Estimates small-engine RPM from microphone audio.
 *
 * A healthy single-cylinder 4-stroke is a nearly even train of exhaust pulses
 * at firingHz = RPM/120. Consecutive cycles can differ slightly in loudness,
 * which makes the two-cycle period look strong in autocorrelation. The
 * estimator therefore:
 * 1. Builds a loudness envelope of the raw waveform.
 * 2. Collects YIN, harmonic-product-spectrum, and autocorrelation seeds.
 * 3. Promotes a candidate to 2× frequency when the half-period is still a
 *    real firing period (octave-down / every-other-pulse lock).
 * 4. Converts firing Hz to RPM with the selected stroke mode and clamps to
 *    the expected RPM window.
 */
class RpmEstimator(
    private val config: RpmConfig = RpmConfig.stock212(),
) {
    private var previousHz: Double? = null

    fun reset() {
        previousHz = null
    }

    fun estimate(pcm: FloatArray, sampleRate: Int): RpmEstimate {
        val rms = EnvelopeExtractor.rms(pcm)
        if (pcm.size < sampleRate / 2 || rms < 0.008) {
            return RpmEstimate.silent(rms)
        }

        val envelope = EnvelopeExtractor.extract(pcm, sampleRate)
        if (envelope.samples.size < 64) return RpmEstimate.silent(rms)

        val minHz = config.minFiringHz * 0.85
        val maxHz = config.maxFiringHz * 1.15

        val yin = Yin.estimate(
            samples = envelope.samples,
            sampleRate = envelope.sampleRate,
            minHz = minHz * 0.5,
            maxHz = maxHz,
            threshold = config.yinThreshold,
        )
        val hps = HarmonicProductSpectrum.estimate(
            envelope = envelope.samples,
            sampleRate = envelope.sampleRate,
            minHz = minHz * 0.5,
            maxHz = maxHz,
        )
        val ac = Autocorrelation.bestPeakHz(
            samples = envelope.samples,
            sampleRate = envelope.sampleRate,
            minHz = minHz * 0.5,
            maxHz = maxHz,
        )

        val peaks = PeakInterval.estimate(
            envelope = envelope.samples,
            sampleRate = envelope.sampleRate,
            minHz = config.minFiringHz,
            maxHz = config.maxFiringHz,
        )

        val seeds = mutableListOf<CandidateSeed>()
        if (peaks != null) seeds += CandidateSeed(peaks.frequencyHz, peaks.confidence, "peaks")
        if (yin != null) seeds += CandidateSeed(yin.frequencyHz, yin.confidence, "yin")
        if (hps != null) seeds += CandidateSeed(hps.frequencyHz, hps.confidence, "hps")
        if (ac != null) seeds += CandidateSeed(ac.first, ac.second.coerceIn(0.0, 1.0), "acf")

        val yinHz = yin?.frequencyHz
        val hpsHz = hps?.frequencyHz
        val acHz = ac?.first
        fun agrees(a: Double?, b: Double): Boolean {
            if (a == null || a <= 0.0) return false
            val rel = abs(a - b) / b
            val rel2 = abs(a * 2.0 - b) / b
            val relHalf = abs(a / 2.0 - b) / b
            return rel < 0.10 || rel2 < 0.10 || relHalf < 0.10
        }
        fun agreesFundamental(a: Double?, b: Double): Boolean {
            if (a == null || a <= 0.0) return false
            return abs(a - b) / b < 0.10
        }
        val peaksAc = peaks?.let {
            Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, it.frequencyHz)
        } ?: -1.0
        if (peaks != null &&
            peaks.confidence >= 0.70 &&
            peaks.frequencyHz in (config.minFiringHz * 0.85)..config.maxFiringHz &&
            peaksAc >= 0.36 &&
            (
                agreesFundamental(yinHz, peaks.frequencyHz) ||
                    agreesFundamental(hpsHz, peaks.frequencyHz) ||
                    agreesFundamental(acHz, peaks.frequencyHz) ||
                    agrees(yinHz, peaks.frequencyHz) ||
                    agrees(hpsHz, peaks.frequencyHz) ||
                    agrees(acHz, peaks.frequencyHz)
                )
        ) {
            val chosen = preferFundamental(envelope, peaks.frequencyHz)
            val chosenAc = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, chosen)
            if (chosenAc >= 0.32) {
                val hz = refineHz(envelope, chosen)
                previousHz = hz
                val rpm = config.engineMode.rpmFromHz(hz)
                return RpmEstimate(
                    rpm = rpm,
                    firingHz = hz,
                    confidence = peaks.confidence,
                    signalRms = rms,
                    method = "peaks",
                    locked = true,
                )
            }
        }

        if (seeds.isEmpty()) {
            return RpmEstimate(
                rpm = null,
                firingHz = null,
                confidence = 0.0,
                signalRms = rms,
                method = "no-lock",
                locked = false,
            )
        }

        val candidates = linkedMapOf<Int, ScoredCandidate>()
        for (seed in seeds) {
            if (seed.method == "peaks") {
                val seedAc = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, seed.hz)
                if (seedAc < 0.28) continue
            }
            val promoted = promoteIfSubharmonic(envelope, seed.hz)
            for (hz in listOf(seed.hz, promoted, seed.hz * 2.0)) {
                if (hz < config.minFiringHz * 0.85 || hz > config.maxFiringHz * 1.08) continue
                val key = (hz * 10.0).toInt()
                val scored = scoreCandidate(envelope, hz, seed)
                val existing = candidates[key]
                if (existing == null || scored.score > existing.score) {
                    candidates[key] = scored
                }
            }
        }

        if (candidates.isEmpty()) {
            val fallback = seeds.maxBy { it.weight }
            val promoted = promoteIfSubharmonic(envelope, fallback.hz)
            val inWindow = promoted in (config.minFiringHz * 0.85)..(config.maxFiringHz * 1.08)
            val ac = if (inWindow) {
                Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, promoted)
            } else {
                -1.0
            }
            if (!inWindow || ac < 0.42) {
                return RpmEstimate(
                    rpm = null,
                    firingHz = null,
                    confidence = 0.0,
                    signalRms = rms,
                    method = "no-lock",
                    locked = false,
                )
            }
            val hz = refineHz(envelope, promoted)
            previousHz = hz
            val rpm = config.engineMode.rpmFromHz(hz)
            return RpmEstimate(rpm, hz, fallback.weight * 0.4, rms, fallback.method, true)
        }

        val ranked = candidates.values.sortedByDescending { it.score }
        var best = ranked.first()

        previousHz?.let { prev ->
            val close = ranked.firstOrNull { abs(it.hz - prev) / prev < 0.12 }
            if (close != null && close.score >= best.score * 0.82) {
                best = close
            }
            val jumped = best.hz > prev * 1.55 || best.hz < prev * 0.62
            if (jumped) {
                val prevAc = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, prev)
                val bestAc = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, best.hz)
                val held = ranked.firstOrNull { abs(it.hz - prev) / prev < 0.18 }
                if (held != null && prevAc >= 0.34 && prevAc >= bestAc) {
                    best = held
                }
            }
        }

        // Final octave-up check against the expected window.
        val doubled = best.hz * 2.0
        if (doubled in config.minFiringHz..config.maxFiringHz) {
            val ac1 = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, best.hz)
            val ac2 = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, doubled)
            if (ac2 > 0.38 && ac2 >= ac1 * 0.72) {
                best = best.copy(
                    hz = doubled,
                    method = best.method + "↑2",
                    confidence = min(1.0, best.confidence + 0.05),
                )
            }
        }

        val fundamental = preferFundamental(envelope, best.hz)
        val refinedHz = refineHz(envelope, fundamental)
        best = best.copy(hz = refinedHz)
        val finalAc = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, best.hz)
        previousHz = best.hz
        val rpm = config.engineMode.rpmFromHz(best.hz)
        val locked = best.score >= 0.22 && best.confidence >= 0.22 && finalAc >= 0.42
        return RpmEstimate(
            rpm = rpm,
            firingHz = best.hz,
            confidence = best.confidence,
            signalRms = rms,
            method = best.method,
            locked = locked,
        )
    }

    /**
     * If [hz] looks like every other firing pulse, return 2×hz when that
     * faster rate still autocorrelates. Alternating 4-stroke loudness makes
     * the two-cycle lag strong even on a healthy engine.
     */
    private fun promoteIfSubharmonic(envelope: EnvelopeSignal, hz: Double): Double {
        val doubled = hz * 2.0
        if (doubled > config.maxFiringHz * 1.08) return hz
        val ac1 = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, hz)
        val ac2 = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, doubled)
        return if (ac2 > 0.35 && ac2 >= ac1 * 0.70) doubled else hz
    }

    /**
     * Field audio from a clone 212 can put extra envelope peaks between
     * exhaust barks (ticks, filter hiss, double hits). Peak spacing then
     * reports about twice the firing rate, which still sits inside a stock
     * RPM window. If that faster rate barely autocorrelates and half of it
     * does, keep the firing rate.
     */
    private fun preferFundamental(envelope: EnvelopeSignal, hz: Double): Double {
        val half = hz / 2.0
        if (half < config.minFiringHz * 0.85 || half > config.maxFiringHz) return hz
        val ac = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, hz)
        val acHalf = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, half)
        // Demote only when the faster rate is a weak repeat. Alternating pulse
        // loudness can make the half-rate lag stronger even at a true 3600 RPM.
        return if (ac < 0.30 && acHalf > 0.38 && acHalf > ac + 0.15) half else hz
    }

    private fun refineHz(envelope: EnvelopeSignal, hz: Double): Double {
        if (hz <= 0.0) return hz
        val centerTau = envelope.sampleRate / hz
        val span = (centerTau * 0.08).coerceAtLeast(1.5)
        var bestTau = centerTau
        var best = -1.0
        var tau = centerTau - span
        while (tau <= centerTau + span) {
            val score = Autocorrelation.scoreAtHz(
                envelope.samples,
                envelope.sampleRate,
                envelope.sampleRate / tau,
            )
            if (score > best) {
                best = score
                bestTau = tau
            }
            tau += 0.05
        }
        val refined = envelope.sampleRate / bestTau
        return if (refined in config.minFiringHz * 0.85..config.maxFiringHz * 1.08) refined else hz
    }

    private fun scoreCandidate(
        envelope: EnvelopeSignal,
        hz: Double,
        seed: CandidateSeed,
    ): ScoredCandidate {
        val ac = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, hz).coerceAtLeast(0.0)
        val acDouble = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, hz * 2.0).coerceAtLeast(0.0)
        val acHalf = Autocorrelation.scoreAtHz(envelope.samples, envelope.sampleRate, hz / 2.0).coerceAtLeast(0.0)

        // Subharmonic penalty: if the half-period (2× Hz) is also periodic,
        // this candidate is probably every other pulse.
        val subharmonicPenalty = if (acDouble > 0.38 && acDouble >= ac * 0.72 &&
            hz * 2.0 <= config.maxFiringHz * 1.08
        ) {
            0.45
        } else {
            1.0
        }

        // Mild support if the two-cycle lag is also present (normal for 4-strokes).
        val twoCycleSupport = 0.92 + 0.08 * acHalf

        var continuity = 1.0
        previousHz?.let { prev ->
            val rel = abs(hz - prev) / prev
            continuity = when {
                rel < 0.08 -> 1.18
                rel < 0.18 -> 1.05
                rel > 0.45 -> 0.72
                else -> 0.92
            }
        }

        val inRange = hz in config.minFiringHz..config.maxFiringHz
        val rangeBoost = if (inRange) 1.0 else 0.7
        val seedAgree = 1.0 - min(0.35, abs(hz - seed.hz) / max(seed.hz, 1.0))

        val peakBoost = if (seed.method == "peaks") 1.22 else 1.0
        val score = (0.62 * ac + 0.23 * seed.weight + 0.15 * seedAgree) *
            subharmonicPenalty * twoCycleSupport * continuity * rangeBoost * peakBoost
        val confidence = min(1.0, 0.50 * seed.weight + 0.50 * ac)
        return ScoredCandidate(hz, score, confidence, seed.method)
    }

    private data class CandidateSeed(val hz: Double, val weight: Double, val method: String)
    private data class ScoredCandidate(
        val hz: Double,
        val score: Double,
        val confidence: Double,
        val method: String,
    )
}

/** Median + exponential smoother for the live readout. */
class RpmTracker(
    private val medianWindow: Int = 5,
    private val emaAlpha: Double = 0.35,
) {
    private val recent = ArrayDeque<Double>()
    private var ema: Double? = null

    fun reset() {
        recent.clear()
        ema = null
    }

    fun push(rpm: Double?): Double? {
        if (rpm == null || rpm.isNaN()) return ema
        recent.addLast(rpm)
        while (recent.size > medianWindow) recent.removeFirst()
        val sorted = recent.sorted()
        val median = sorted[sorted.size / 2]
        ema = ema?.let { it + emaAlpha * (median - it) } ?: median
        return ema
    }

    fun current(): Double? = ema
}

class StabilityAnalyzer(
    private val windowSize: Int = 24,
) {
    private val samples = ArrayDeque<Double>()

    fun reset() = samples.clear()

    fun push(rpm: Double?) {
        if (rpm == null) return
        // Drop a sudden double-rate or half-rate spike once a baseline exists.
        // A real idle sag stays inside this band; a 2× lock does not.
        if (samples.size >= 6) {
            val median = samples.sorted()[samples.size / 2]
            if (median > 1.0 && (rpm > median * 1.55 || rpm < median * 0.55)) return
        }
        samples.addLast(rpm)
        while (samples.size > windowSize) samples.removeFirst()
    }

    fun snapshot(): StabilitySnapshot {
        if (samples.size < 6) {
            return StabilitySnapshot(
                score = 0,
                meanRpm = samples.averageOrNull(),
                stdRpm = null,
                coefficientOfVariation = null,
                peakToPeak = null,
                hunting = false,
                label = "Collecting",
                hint = "Still collecting pulses. The score stays blank until a few seconds of RPM are in.",
            )
        }
        val values = samples.toList()
        val mean = values.average()
        var varSum = 0.0
        var minV = values[0]
        var maxV = values[0]
        for (v in values) {
            val d = v - mean
            varSum += d * d
            minV = min(minV, v)
            maxV = max(maxV, v)
        }
        val std = kotlin.math.sqrt(varSum / values.size)
        val cv = if (mean > 1.0) std / mean else 0.0
        val p2p = maxV - minV
        val hunting = detectHunting(values, mean)

        // Healthy warm 212 idle wanders by a few tens of RPM. Score reaches 0
        // only when variation is large, so a mild idle hunt is not scored as a stall.
        var score = ((1.0 - (cv / 0.12).coerceIn(0.0, 1.0)) * 100.0).toInt()
        if (hunting) score = (score * 0.80).toInt()
        score = score.coerceIn(0, 100)

        val label = when {
            hunting && cv > 0.030 -> "Hunting"
            cv < 0.015 && !hunting -> "Steady"
            cv < 0.030 -> "Slight wander"
            cv < 0.055 -> "Uneven"
            else -> "Unstable"
        }
        val hint = when (label) {
            "Steady" -> "Even pulse train. A healthy 212 idle is a steady putt-putt with little RPM wander."
            "Slight wander" -> "Minor variation. Fine-tune in 1/8-turn steps and re-check."
            "Hunting" -> "Periodic surge. Lean mixtures, vacuum leaks, or a sticky governor often hunt."
            "Uneven" -> "Uneven running. Lean can stumble; rich can lope, sputter, or four-stroke/burble."
            else -> "Large RPM swings. Stop and reassess mixture, idle speed, and load."
        }
        return StabilitySnapshot(score, mean, std, cv, p2p, hunting, label, hint)
    }

    private fun detectHunting(values: List<Double>, mean: Double): Boolean {
        if (values.size < 10) return false
        val centered = DoubleArray(values.size) { values[it] - mean }
        val maxLag = values.size / 2
        var bestLag = 0
        var best = 0.0
        val energy = centered.sumOf { it * it }.coerceAtLeast(1e-9)
        for (lag in 2..maxLag) {
            var num = 0.0
            for (i in 0 until values.size - lag) {
                num += centered[i] * centered[i + lag]
            }
            val corr = num / energy
            if (corr > best) {
                best = corr
                bestLag = lag
            }
        }
        val amplitude = (values.max() - values.min()) / mean.coerceAtLeast(1.0)
        // A 3% swing on a phone mic is ordinary idle wander. Hunting is a
        // repeating swing of roughly 6% or more.
        return best > 0.42 && bestLag in 3..maxLag && amplitude > 0.06
    }

    private fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()
}

data class StabilitySnapshot(
    val score: Int,
    val meanRpm: Double?,
    val stdRpm: Double?,
    val coefficientOfVariation: Double?,
    val peakToPeak: Double?,
    val hunting: Boolean,
    val label: String,
    val hint: String,
)
