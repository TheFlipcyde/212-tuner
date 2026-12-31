package com.ryanbond.tuner212.camera

import com.ryanbond.tuner212.dsp.guide.CarbGuideAdvisor
import com.ryanbond.tuner212.dsp.guide.CarbLandmark
import com.ryanbond.tuner212.dsp.guide.GuideCarbKind
import com.ryanbond.tuner212.dsp.guide.GuideInputs
import com.ryanbond.tuner212.dsp.guide.GuidePhase
import com.ryanbond.tuner212.dsp.guide.MixtureScrewKind
import com.ryanbond.tuner212.dsp.guide.TurnDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideOverlayCueTest {
    @Test
    fun labelsUseFuelAirAndIdleStop() {
        assertEquals("Idle stop", guideScrewLabel(CarbLandmark.IDLE_SPEED, MixtureScrewKind.FUEL))
        assertEquals("Fuel", guideScrewLabel(CarbLandmark.MIXTURE, MixtureScrewKind.FUEL))
        assertEquals("Air", guideScrewLabel(CarbLandmark.MIXTURE, MixtureScrewKind.AIR))
        assertEquals("1/8", shortTurnAmount(1))
        assertEquals("1/4", shortTurnAmount(2))
    }

    @Test
    fun lowIdleHighlightsIdleStopAndDimsTheOthers() {
        val advice = CarbGuideAdvisor.advise(inputs(phase = GuidePhase.IDLE_SPEED, rpm = 1550.0))
        val cue = guideOverlayCue(advice, MixtureScrewKind.FUEL)
        assertEquals(CarbLandmark.IDLE_SPEED, cue.target)
        assertEquals(TurnDirection.CLOCKWISE, cue.direction)
        assertTrue(cue.needsTurn)
        assertEquals("Idle stop", cue.screwLabel)
        assertTrue(cue.amountLabel == "1/8" || cue.amountLabel == "1/4" || cue.amountLabel == "3/8" || cue.amountLabel == "1/2")
        assertTrue(markIsDimmed(CarbLandmark.MIXTURE, cue))
        assertTrue(markIsDimmed(CarbLandmark.BOWL, cue))
        assertFalse(markIsDimmed(CarbLandmark.IDLE_SPEED, cue))
    }

    @Test
    fun learnedBackwardsFuelScrewFlipsTheMixtureArrow() {
        val standard = CarbGuideAdvisor.advise(
            inputs(phase = GuidePhase.MIXTURE_SWEEP, rpm = 1800.0, clockwiseLeans = true),
        )
        val backwards = CarbGuideAdvisor.advise(
            inputs(phase = GuidePhase.MIXTURE_SWEEP, rpm = 1800.0, clockwiseLeans = false),
        )
        val standardCue = guideOverlayCue(standard, MixtureScrewKind.FUEL)
        val backwardsCue = guideOverlayCue(backwards, MixtureScrewKind.FUEL)
        assertEquals(CarbLandmark.MIXTURE, standardCue.target)
        assertEquals(TurnDirection.CLOCKWISE, standardCue.direction)
        assertEquals("1/8", standardCue.amountLabel)
        assertEquals("Fuel", standardCue.screwLabel)
        assertEquals(TurnDirection.COUNTERCLOCKWISE, backwardsCue.direction)
        assertEquals("1/8", backwardsCue.amountLabel)
        assertTrue(markIsDimmed(CarbLandmark.IDLE_SPEED, backwardsCue))
    }

    @Test
    fun airScrewKeepsItsLabelAndUsesTheAdvisedTurn() {
        val advice = CarbGuideAdvisor.advise(
            inputs(phase = GuidePhase.LEAN_BEST, rpm = 1860.0, clockwiseLeans = false),
        )
        val cue = guideOverlayCue(advice, MixtureScrewKind.AIR)
        assertEquals("Air", cue.screwLabel)
        assertEquals(advice.mixture!!.direction, cue.direction)
        assertEquals(TurnDirection.CLOCKWISE, cue.direction)
    }

    @Test
    fun bowlCalloutHighlightsTheBowl() {
        val advice = CarbGuideAdvisor.advise(
            inputs(
                carb = GuideCarbKind.NO_MIXTURE,
                phase = GuidePhase.JETTING,
                rpm = 1720.0,
                hunting = true,
                stabilityScore = 38,
                stabilityLabel = "Hunting",
            ),
        )
        val cue = guideOverlayCue(advice, MixtureScrewKind.UNKNOWN)
        assertEquals(CarbLandmark.BOWL, cue.target)
        assertTrue(cue.bowlChange)
        assertFalse(cue.needsTurn)
        assertTrue(markIsDimmed(CarbLandmark.IDLE_SPEED, cue))
    }

    private fun inputs(
        carb: GuideCarbKind = GuideCarbKind.ADJUSTABLE,
        phase: GuidePhase = GuidePhase.LIVE,
        rpm: Double? = 1800.0,
        hunting: Boolean = false,
        stabilityScore: Int = 80,
        stabilityLabel: String = "Steady",
        clockwiseLeans: Boolean? = true,
    ) = GuideInputs(
        carb = carb,
        phase = phase,
        rpm = rpm,
        hunting = hunting,
        stabilityScore = stabilityScore,
        stabilityLabel = stabilityLabel,
        mixtureAtLimit = false,
        listening = true,
        clockwiseLeans = clockwiseLeans,
    )
}
