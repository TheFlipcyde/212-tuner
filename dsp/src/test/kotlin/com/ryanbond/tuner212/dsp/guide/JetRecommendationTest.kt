package com.ryanbond.tuner212.dsp.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JetRecommendationTest {
    @Test
    fun cloneNumberLeanModerateGoesFrom36Toward38to40() {
        val rec = JetAdvisor.recommend(
            profile = CarbJetProfile(mainJet = 36.0, scale = JetScale.CLONE_NUMBER),
            richer = true,
            severity = JetSeverity.MODERATE,
        )
        assertEquals("#36", rec.currentLabel)
        assertEquals("#38", rec.targetLowLabel)
        assertEquals("#40", rec.targetHighLabel)
        assertEquals("go from #36 to #38–#40", rec.summary)
    }

    @Test
    fun mildLeanStepsOneCloneSize() {
        val rec = JetAdvisor.recommend(
            profile = CarbJetProfile(mainJet = 36.0, scale = JetScale.CLONE_NUMBER),
            richer = true,
            severity = JetSeverity.MILD,
        )
        assertEquals("#38", rec.targetLowLabel)
        assertEquals("#38", rec.targetHighLabel)
        assertEquals("go from #36 to #38", rec.summary)
    }

    @Test
    fun millimeterScaleUsesHundredths() {
        val rec = JetAdvisor.recommend(
            profile = CarbJetProfile(mainJet = 0.70, scale = JetScale.MILLIMETER),
            richer = true,
            severity = JetSeverity.MILD,
        )
        assertEquals("0.70 mm", rec.currentLabel)
        assertEquals("0.75 mm", rec.targetLowLabel)
    }

    @Test
    fun hundredthNumberingUsesHash72Style() {
        val rec = JetAdvisor.recommend(
            profile = CarbJetProfile(mainJet = 72.0, scale = JetScale.HUNDREDTH_MM),
            richer = false,
            severity = JetSeverity.MILD,
        )
        assertEquals("#72", rec.currentLabel)
        assertEquals("#70", rec.targetLowLabel)
    }

    @Test
    fun modsAndAltitudeIncreaseRicherStep() {
        val plain = JetAdvisor.recommend(
            CarbJetProfile(mainJet = 36.0, scale = JetScale.CLONE_NUMBER),
            richer = true,
            severity = JetSeverity.MODERATE,
        )
        val modded = JetAdvisor.recommend(
            CarbJetProfile(
                mainJet = 36.0,
                scale = JetScale.CLONE_NUMBER,
                exhaustMod = true,
                governorRemoved = true,
                altitudeFt = 4500,
            ),
            richer = true,
            severity = JetSeverity.MODERATE,
        )
        assertTrue(modded.stepsLow > plain.stepsLow)
        assertTrue(modded.detail.contains("exhaust") || modded.detail.contains("altitude") || modded.detail.contains("governor"))
    }

    @Test
    fun highAltitudeKeepsLeanerStepConservative() {
        val sea = JetAdvisor.recommend(
            CarbJetProfile(mainJet = 40.0, scale = JetScale.CLONE_NUMBER, altitudeFt = 200),
            richer = false,
            severity = JetSeverity.SEVERE,
        )
        val high = JetAdvisor.recommend(
            CarbJetProfile(mainJet = 40.0, scale = JetScale.CLONE_NUMBER, altitudeFt = 5000),
            richer = false,
            severity = JetSeverity.SEVERE,
        )
        assertTrue(high.stepsLow <= sea.stepsLow)
    }

    @Test
    fun unknownSizeStillGivesRelativeAdvice() {
        val rec = JetAdvisor.recommend(
            CarbJetProfile(mainJet = null, scale = JetScale.CLONE_NUMBER),
            richer = true,
            severity = JetSeverity.MODERATE,
        )
        assertTrue(rec.summary.contains("richer"))
    }

    @Test
    fun parseAcceptsHashAndMmText() {
        assertEquals(36.0, JetAdvisor.parseSize("#36", JetScale.CLONE_NUMBER))
        assertEquals(0.70, JetAdvisor.parseSize("0.70 mm", JetScale.MILLIMETER)!!, 0.0001)
        assertEquals(72.0, JetAdvisor.parseSize("72", JetScale.HUNDREDTH_MM))
    }
}
