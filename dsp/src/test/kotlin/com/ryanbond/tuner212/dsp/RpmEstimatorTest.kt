package com.ryanbond.tuner212.dsp

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RpmEstimatorTest {

    @Test
    fun fourStrokeIdle1600WithinTwoPercent() {
        assertRpm(1600.0, EngineMode.FOUR_STROKE, minRpm = 1200.0, maxRpm = 4200.0)
    }

    @Test
    fun fourStrokeIdle1800WithinTwoPercent() {
        assertRpm(1800.0, EngineMode.FOUR_STROKE, minRpm = 1200.0, maxRpm = 4200.0)
    }

    @Test
    fun fourStrokeGoverned3600WithinTwoPercent() {
        assertRpm(3600.0, EngineMode.FOUR_STROKE, minRpm = 1200.0, maxRpm = 4500.0)
    }

    @Test
    fun fourStrokeModified5200WithinTwoPercent() {
        assertRpm(5200.0, EngineMode.FOUR_STROKE, minRpm = 1400.0, maxRpm = 7000.0)
    }

    @Test
    fun fourStrokeHigh6000WithinTwoPercent() {
        assertRpm(6000.0, EngineMode.FOUR_STROKE, minRpm = 1400.0, maxRpm = 7000.0)
    }

    @Test
    fun twoStroke3000WithinTwoPercent() {
        assertRpm(3000.0, EngineMode.TWO_STROKE, minRpm = 1500.0, maxRpm = 8000.0)
    }

    @Test
    fun strongHarmonicsDoNotCauseOctaveErrorAt3600() {
        val audio = SyntheticEngineAudio.generate(
            rpm = 3600.0,
            mode = EngineMode.FOUR_STROKE,
            durationSec = 2.2,
            noiseAmplitude = 0.22,
            harmonicStrength = 0.85,
            alternatePulseDepth = 0.28,
            seed = 42L,
        )
        val estimate = estimateStable(audio, RpmConfig(EngineMode.FOUR_STROKE, 1200.0, 4500.0))
        assertNotNull(estimate.rpm)
        val rpm = estimate.rpm!!
        val err = abs(rpm - 3600.0) / 3600.0
        assertTrue("octave/harmonic error: got $rpm (method=${estimate.method})", err <= 0.02)
        assertTrue("should not lock near half RPM, got $rpm", rpm > 3000.0)
        assertTrue("should not lock near double RPM, got $rpm", rpm < 4200.0)
    }

    @Test
    fun expectedRangeRejectsHalfRpmInterpretation() {
        // Without a floor, a 4-stroke at 3600 could be misread as 1800 if the
        // detector locked onto every other pulse. The configured range plus
        // disambiguation should keep the reading near 3600.
        val audio = SyntheticEngineAudio.generate(
            rpm = 3600.0,
            alternatePulseDepth = 0.40,
            harmonicStrength = 0.5,
            noiseAmplitude = 0.16,
            seed = 7L,
        )
        val estimate = estimateStable(audio, RpmConfig(EngineMode.FOUR_STROKE, 2500.0, 4200.0))
        assertNotNull(estimate.rpm)
        val err = abs(estimate.rpm!! - 3600.0) / 3600.0
        assertTrue("range-constrained estimate ${estimate.rpm} err=$err", err <= 0.02)
    }

    @Test
    fun noisyExhaustStillTracksIdle() {
        val audio = SyntheticEngineAudio.generate(
            rpm = 1750.0,
            noiseAmplitude = 0.40,
            harmonicStrength = 0.45,
            seed = 99L,
        )
        val estimate = estimateStable(audio, RpmConfig.stock212())
        assertNotNull(estimate.rpm)
        val err = abs(estimate.rpm!! - 1750.0) / 1750.0
        assertTrue("noisy idle got ${estimate.rpm} err=$err method=${estimate.method}", err <= 0.02)
    }

    @Test
    fun silenceDoesNotInventRpm() {
        val silent = FloatArray(16_000) { 0.0001f }
        val estimate = RpmEstimator(RpmConfig.stock212()).estimate(silent, 16_000)
        assertTrue(estimate.rpm == null || !estimate.locked)
    }

    @Test
    fun alternatingPulseLoudnessDoesNotHalveRpm() {
        val audio = SyntheticEngineAudio.generate(
            rpm = 3600.0,
            alternatePulseDepth = 0.35,
            harmonicStrength = 0.40,
            noiseAmplitude = 0.18,
            seed = 21L,
        )
        val estimate = estimateStable(audio, RpmConfig(EngineMode.FOUR_STROKE, 1200.0, 4500.0))
        assertNotNull(estimate.rpm)
        val err = abs(estimate.rpm!! - 3600.0) / 3600.0
        assertTrue("alternating pulses got ${estimate.rpm} err=$err method=${estimate.method}", err <= 0.02)
    }

    @Test
    fun firingFrequencyMatchesFourStrokeFormula() {
        val mode = EngineMode.FOUR_STROKE
        assertTrue(abs(mode.hzFromRpm(3600.0) - 30.0) < 1e-9)
        assertTrue(abs(mode.rpmFromHz(15.0) - 1800.0) < 1e-9)
        assertTrue(abs(EngineMode.TWO_STROKE.rpmFromHz(50.0) - 3000.0) < 1e-9)
    }

    private fun assertRpm(
        rpm: Double,
        mode: EngineMode,
        minRpm: Double,
        maxRpm: Double,
    ) {
        val audio = SyntheticEngineAudio.generate(
            rpm = rpm,
            mode = mode,
            durationSec = 2.2,
            noiseAmplitude = 0.20,
            harmonicStrength = 0.40,
            seed = (rpm * 10).toLong(),
        )
        val estimate = estimateStable(audio, RpmConfig(mode, minRpm, maxRpm))
        assertNotNull("no RPM for target $rpm", estimate.rpm)
        val got = estimate.rpm!!
        val err = abs(got - rpm) / rpm
        assertTrue(
            "target=$rpm got=$got err=${"%.4f".format(err)} method=${estimate.method} conf=${estimate.confidence}",
            err <= 0.02,
        )
    }

    /**
     * Run overlapping ~1.2 s windows and take the median of locked estimates,
     * matching how the live app settles after a short listen.
     */
    private fun estimateStable(audio: FloatArray, config: RpmConfig, sampleRate: Int = 16_000): RpmEstimate {
        val estimator = RpmEstimator(config)
        val window = (sampleRate * 1.25).toInt()
        val hop = (sampleRate * 0.20).toInt()
        val rpms = mutableListOf<Double>()
        var last = RpmEstimate.silent(0.0)
        var start = 0
        while (start + window <= audio.size) {
            val slice = audio.copyOfRange(start, start + window)
            last = estimator.estimate(slice, sampleRate)
            last.rpm?.let { rpms += it }
            start += hop
        }
        if (rpms.isEmpty()) return last
        val median = rpms.sorted()[rpms.size / 2]
        return last.copy(rpm = median, firingHz = config.engineMode.hzFromRpm(median))
    }
}
