package com.ryanbond.tuner212.dsp.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarbGuideAdvisorTest {
    @Test
    fun lowIdleTurnsSpeedScrewClockwise() {
        val advice = CarbGuideAdvisor.advise(
            base(phase = GuidePhase.IDLE_SPEED, rpm = 1550.0),
        )
        assertEquals(TurnDirection.CLOCKWISE, advice.idle.direction)
        assertTrue(advice.idle.eighthTurns in 1..4)
        assertTrue(advice.idle.action.contains("clockwise"))
        assertFalse(advice.bowl.show)
    }

    @Test
    fun highIdleTurnsSpeedScrewCounterclockwise() {
        val advice = CarbGuideAdvisor.advise(
            base(phase = GuidePhase.IDLE_SPEED, rpm = 2050.0),
        )
        assertEquals(TurnDirection.COUNTERCLOCKWISE, advice.idle.direction)
        assertTrue(advice.idle.action.contains("counterclockwise"))
    }

    @Test
    fun idleInWindowHoldsSpeedScrew() {
        val advice = CarbGuideAdvisor.advise(
            base(phase = GuidePhase.RESET_IDLE, rpm = 1810.0, hunting = false, stabilityScore = 88),
        )
        assertEquals(TurnDirection.HOLD, advice.idle.direction)
        assertEquals(0, advice.idle.eighthTurns)
    }

    @Test
    fun huntingIdleDoesNotChaseSpeedScrew() {
        val advice = CarbGuideAdvisor.advise(
            base(
                phase = GuidePhase.IDLE_SPEED,
                rpm = 1780.0,
                hunting = true,
                stabilityScore = 42,
                stabilityLabel = "Hunting",
            ),
        )
        assertEquals(TurnDirection.HOLD, advice.idle.direction)
        assertNotNull(advice.mixture)
        assertEquals(TurnDirection.COUNTERCLOCKWISE, advice.mixture!!.direction)
        assertEquals(1, advice.mixture!!.eighthTurns)
        assertFalse(advice.bowl.show)
    }

    @Test
    fun leanBestBacksMixtureOutOneEighth() {
        val advice = CarbGuideAdvisor.advise(
            base(
                phase = GuidePhase.LEAN_BEST,
                rpm = 1860.0,
                samples = listOf(
                    GuideSample(0.0, 1700.0, 60, "Uneven"),
                    GuideSample(0.25, 1880.0, 86, "Steady"),
                ),
            ),
        )
        assertEquals(TurnDirection.COUNTERCLOCKWISE, advice.mixture!!.direction)
        assertEquals(1, advice.mixture!!.eighthTurns)
        assertEquals("1/8 turn", advice.mixture!!.turnsLabel)
        assertTrue(advice.mixture!!.action.contains("richer"))
    }

    @Test
    fun mixtureSweepStepsClockwiseLeaner() {
        val advice = CarbGuideAdvisor.advise(
            base(phase = GuidePhase.MIXTURE_SWEEP, rpm = 1800.0, hunting = false, stabilityLabel = "Steady"),
        )
        assertEquals(TurnDirection.CLOCKWISE, advice.mixture!!.direction)
        assertEquals(1, advice.mixture!!.eighthTurns)
        assertTrue(advice.mixture!!.action.contains("leaner"))
    }

    @Test
    fun noMixtureScrewShowsBowlCallout() {
        val advice = CarbGuideAdvisor.advise(
            base(
                carb = GuideCarbKind.NO_MIXTURE,
                phase = GuidePhase.JETTING,
                rpm = 1720.0,
                hunting = true,
                stabilityScore = 38,
                stabilityLabel = "Hunting",
            ),
        )
        assertEquals(null, advice.mixture)
        assertTrue(advice.bowl.show)
        assertEquals(CarbGuideAdvisor.BOWL_HEADLINE, advice.bowl.headline)
        assertEquals(true, advice.bowl.richer)
        assertTrue(advice.bowl.detail.contains("richer") || advice.bowl.jetSummary.contains("richer") || advice.bowl.detail.contains("#"))
        assertTrue(advice.bowl.safety.contains("fuel valve"))
    }

    @Test
    fun mixtureAtLimitShowsBowlCallout() {
        val advice = CarbGuideAdvisor.advise(
            base(
                phase = GuidePhase.WOT_CHECK,
                rpm = 3580.0,
                hunting = true,
                stabilityScore = 40,
                stabilityLabel = "Hunting",
                mixtureAtLimit = true,
            ),
        )
        assertTrue(advice.bowl.show)
        assertEquals(true, advice.bowl.richer)
        assertEquals(TurnDirection.HOLD, advice.mixture!!.direction)
    }

    @Test
    fun governedWotHuntShowsBowlWhenIdleCircuitCannotFix() {
        val advice = CarbGuideAdvisor.advise(
            base(
                phase = GuidePhase.WOT_CHECK,
                rpm = 3550.0,
                hunting = true,
                stabilityScore = 36,
                stabilityLabel = "Hunting",
            ),
        )
        assertTrue(advice.bowl.show)
        assertEquals(true, advice.bowl.richer)
        assertTrue(advice.bowl.detail.contains("wide-open") || advice.bowl.detail.contains("WOT"))
        assertEquals(TurnDirection.HOLD, advice.mixture!!.direction)
    }

    @Test
    fun richWotSuggestsLeanerJet() {
        val advice = CarbGuideAdvisor.advise(
            base(
                phase = GuidePhase.WOT_CHECK,
                rpm = 3480.0,
                hunting = false,
                stabilityScore = 44,
                stabilityLabel = "Four-stroke",
            ),
        )
        assertTrue(advice.bowl.show)
        assertEquals(false, advice.bowl.richer)
        assertTrue(advice.bowl.detail.contains("leaner") || advice.bowl.jetSummary.contains("leaner"))
    }

    @Test
    fun stableIdleDoesNotAskForJetChange() {
        val advice = CarbGuideAdvisor.advise(
            base(
                phase = GuidePhase.LIVE,
                rpm = 1800.0,
                hunting = false,
                stabilityScore = 90,
                stabilityLabel = "Steady",
            ),
        )
        assertFalse(advice.bowl.show)
    }

    @Test
    fun unknownMixtureDirectionDoesNotGuessArrow() {
        val advice = CarbGuideAdvisor.advise(
            base(
                phase = GuidePhase.LIVE,
                rpm = 1720.0,
                hunting = true,
                stabilityScore = 40,
                stabilityLabel = "Hunting",
                clockwiseLeans = null,
            ),
        )
        assertEquals(TurnDirection.HOLD, advice.mixture!!.direction)
        assertTrue(advice.mixture!!.action.contains("Learn") || advice.mixture!!.action.contains("Fuel"))
    }

    @Test
    fun airScrewReversesRicherArrow() {
        val advice = CarbGuideAdvisor.advise(
            base(
                phase = GuidePhase.LIVE,
                rpm = 1720.0,
                hunting = true,
                stabilityScore = 40,
                stabilityLabel = "Hunting",
                clockwiseLeans = false,
            ),
        )
        assertEquals(TurnDirection.CLOCKWISE, advice.mixture!!.direction)
        assertTrue(advice.mixture!!.action.contains("richer"))
    }

    @Test
    fun bowlCalloutUsesEnteredJetSize() {
        val advice = CarbGuideAdvisor.advise(
            base(
                carb = GuideCarbKind.NO_MIXTURE,
                phase = GuidePhase.JETTING,
                rpm = 3500.0,
                hunting = true,
                stabilityScore = 36,
                stabilityLabel = "Hunting",
                jetProfile = CarbJetProfile(mainJet = 36.0, scale = JetScale.CLONE_NUMBER),
            ),
        )
        assertTrue(advice.bowl.show)
        assertTrue(advice.bowl.jetSummary.contains("#36"))
        assertTrue(advice.bowl.detail.contains("#36"))
    }

    @Test
    fun eighthTurnStepsMatchRpmError() {
        assertEquals(1, CarbGuideAdvisor.eighthsForRpmError(40.0))
        assertEquals(2, CarbGuideAdvisor.eighthsForRpmError(120.0))
        assertEquals(3, CarbGuideAdvisor.eighthsForRpmError(200.0))
        assertEquals(4, CarbGuideAdvisor.eighthsForRpmError(400.0))
        assertEquals("1/4 turn", CarbGuideAdvisor.turnsLabel(2))
    }

    private fun base(
        carb: GuideCarbKind = GuideCarbKind.ADJUSTABLE,
        phase: GuidePhase = GuidePhase.LIVE,
        rpm: Double? = 1800.0,
        hunting: Boolean = false,
        stabilityScore: Int = 80,
        stabilityLabel: String = "Steady",
        mixtureAtLimit: Boolean = false,
        samples: List<GuideSample> = emptyList(),
        clockwiseLeans: Boolean? = true,
        jetProfile: CarbJetProfile = CarbJetProfile(),
    ) = GuideInputs(
        carb = carb,
        phase = phase,
        rpm = rpm,
        hunting = hunting,
        stabilityScore = stabilityScore,
        stabilityLabel = stabilityLabel,
        mixtureAtLimit = mixtureAtLimit,
        samples = samples,
        listening = true,
        clockwiseLeans = clockwiseLeans,
        jetProfile = jetProfile,
    )
}
