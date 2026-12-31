package com.ryanbond.tuner212.dsp.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SlotAngleEstimatorTest {
    @Test
    fun estimatesHorizontalAndVerticalSlots() {
        val horizontal = GrayImage.filled(64, 64, 70).drawSlotScrew(32, 32, 12, 0f)
        val vertical = GrayImage.filled(64, 64, 70).drawSlotScrew(32, 32, 12, 90f)
        val h = SlotAngleEstimator.estimate(horizontal, 32, 32, 10)
        val v = SlotAngleEstimator.estimate(vertical, 32, 32, 10)
        assertTrue("horizontal confidence ${h.confidence}", h.confidence >= 0.25f)
        assertTrue("vertical confidence ${v.confidence}", v.confidence >= 0.25f)
        assertTrue("horizontal angle ${h.degrees}", angleError(h.degrees, 0f) <= 15f)
        assertTrue("vertical angle ${v.degrees}", angleError(v.degrees, 90f) <= 15f)
    }

    @Test
    fun measuresClockwiseEighthTurn() {
        val acc = TurnAccumulator(minConfidence = 0.20f, emitDegrees = 30f)
        val first = SlotAngleEstimator.estimate(
            GrayImage.filled(64, 64, 70).drawSlotScrew(32, 32, 12, 10f),
            32,
            32,
            10,
        )
        acc.push(first)
        val second = SlotAngleEstimator.estimate(
            GrayImage.filled(64, 64, 70).drawSlotScrew(32, 32, 12, 55f),
            32,
            32,
            10,
        )
        val turn = acc.push(second)
        assertNotNull(turn)
        assertTrue("expected about +1 eighth, got ${turn!!.clockwiseEighths}", turn.clockwiseEighths > 0.5)
        assertEquals(45.0, abs(turn.deltaDegrees.toDouble()), 20.0)
    }

    @Test
    fun unwrapTreatsHalfTurnAsSameSlot() {
        assertEquals(5f, SlotAngleEstimator.unwrapDelta(10f, 15f), 0.01f)
        assertEquals(-10f, SlotAngleEstimator.unwrapDelta(5f, 175f), 0.01f)
    }

    private fun angleError(actual: Float, expected: Float): Float {
        var d = abs(actual - expected) % 180f
        if (d > 90f) d = 180f - d
        return d
    }
}
