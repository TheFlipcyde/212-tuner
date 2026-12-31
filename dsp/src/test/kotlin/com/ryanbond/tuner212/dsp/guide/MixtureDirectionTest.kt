package com.ryanbond.tuner212.dsp.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MixtureDirectionTest {
    @Test
    fun declaredFuelAndAirMapToOppositeEffects() {
        assertEquals(ClockwiseMixtureEffect.LEANS, MixtureDirection.declaredEffect(MixtureScrewKind.FUEL))
        assertEquals(ClockwiseMixtureEffect.RICHENS, MixtureDirection.declaredEffect(MixtureScrewKind.AIR))
        assertEquals(ClockwiseMixtureEffect.UNKNOWN, MixtureDirection.declaredEffect(MixtureScrewKind.UNKNOWN))
        assertEquals(true, MixtureDirection.effectiveClockwiseLeans(MixtureScrewKind.FUEL, null))
        assertEquals(false, MixtureDirection.effectiveClockwiseLeans(MixtureScrewKind.AIR, null))
        assertEquals(null, MixtureDirection.effectiveClockwiseLeans(MixtureScrewKind.UNKNOWN, null))
        assertEquals(false, MixtureDirection.effectiveClockwiseLeans(MixtureScrewKind.FUEL, false))
    }

    @Test
    fun clockwiseThatRaisesRpmFromRichIdleMeansClockwiseLeans() {
        val inference = MixtureDirection.infer(
            listOf(
                DirectionTrial(
                    clockwiseEighths = 1,
                    before = IdleObservation(1620.0, 48, hunting = false, label = "Four-stroke"),
                    after = IdleObservation(1810.0, 82, hunting = false, label = "Steady"),
                ),
            ),
        )
        assertEquals(ClockwiseMixtureEffect.LEANS, inference.effect)
        assertTrue(inference.confident)
        assertFalse(inference.needsOppositeTrial)
    }

    @Test
    fun clockwiseThatDropsRpmAndHuntsMeansClockwiseLeans() {
        val inference = MixtureDirection.infer(
            listOf(
                DirectionTrial(
                    clockwiseEighths = 1,
                    before = IdleObservation(1800.0, 78, hunting = false, label = "Steady"),
                    after = IdleObservation(1680.0, 40, hunting = true, label = "Hunting"),
                ),
            ),
        )
        assertEquals(ClockwiseMixtureEffect.LEANS, inference.effect)
        assertTrue(inference.confident)
    }

    @Test
    fun clockwiseThatCuresHuntMeansClockwiseRichens() {
        val inference = MixtureDirection.infer(
            listOf(
                DirectionTrial(
                    clockwiseEighths = 1,
                    before = IdleObservation(1700.0, 38, hunting = true, label = "Hunting"),
                    after = IdleObservation(1820.0, 84, hunting = false, label = "Steady"),
                ),
            ),
        )
        assertEquals(ClockwiseMixtureEffect.RICHENS, inference.effect)
        assertTrue(inference.confident)
    }

    @Test
    fun clockwiseThatCausesFourStrokeMeansClockwiseRichens() {
        val inference = MixtureDirection.infer(
            listOf(
                DirectionTrial(
                    clockwiseEighths = 1,
                    before = IdleObservation(1810.0, 80, hunting = false, label = "Steady"),
                    after = IdleObservation(1680.0, 46, hunting = false, label = "Four-stroke"),
                ),
            ),
        )
        assertEquals(ClockwiseMixtureEffect.RICHENS, inference.effect)
        assertTrue(inference.confident)
    }

    @Test
    fun ambiguousFirstTurnAsksForOppositeTrial() {
        val inference = MixtureDirection.infer(
            listOf(
                DirectionTrial(
                    clockwiseEighths = 1,
                    before = IdleObservation(1800.0, 80, hunting = false, label = "Steady"),
                    after = IdleObservation(1810.0, 82, hunting = false, label = "Steady"),
                ),
            ),
        )
        assertEquals(ClockwiseMixtureEffect.UNKNOWN, inference.effect)
        assertFalse(inference.confident)
        assertTrue(inference.needsOppositeTrial)
    }

    @Test
    fun oppositeTrialResolvesAmbiguousFirstTurn() {
        val inference = MixtureDirection.infer(
            listOf(
                DirectionTrial(
                    clockwiseEighths = 1,
                    before = IdleObservation(1800.0, 80, hunting = false, label = "Steady"),
                    after = IdleObservation(1812.0, 81, hunting = false, label = "Steady"),
                ),
                DirectionTrial(
                    clockwiseEighths = -1,
                    before = IdleObservation(1812.0, 81, hunting = false, label = "Steady"),
                    after = IdleObservation(1690.0, 42, hunting = true, label = "Hunting"),
                ),
            ),
        )
        // CCW leaned the idle, so clockwise richens.
        assertEquals(ClockwiseMixtureEffect.RICHENS, inference.effect)
        assertTrue(inference.confident)
    }
}
