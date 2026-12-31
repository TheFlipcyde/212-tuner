package com.ryanbond.tuner212.dsp

import org.junit.Assert.assertTrue
import org.junit.Test

class StabilityAnalyzerTest {
    @Test
    fun steadySeriesScoresHigh() {
        val analyzer = StabilityAnalyzer()
        repeat(24) { analyzer.push(1800.0 + (it % 3) - 1.0) }
        val snap = analyzer.snapshot()
        assertTrue("steady score ${snap.score}", snap.score >= 80)
        assertTrue(snap.label == "Steady" || snap.label == "Slight wander")
    }

    @Test
    fun huntingSeriesIsFlagged() {
        val analyzer = StabilityAnalyzer()
        repeat(24) { i ->
            val rpm = 1800.0 + 90.0 * kotlin.math.sin(i * 0.7)
            analyzer.push(rpm)
        }
        val snap = analyzer.snapshot()
        assertTrue("hunting should lower score, got ${snap.score} label=${snap.label}", snap.score < 70)
        assertTrue(snap.hunting || snap.label == "Hunting" || snap.label == "Unstable" || snap.label == "Uneven")
    }
}
