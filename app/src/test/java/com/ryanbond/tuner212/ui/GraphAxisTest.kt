package com.ryanbond.tuner212.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphAxisTest {
    @Test
    fun defaultRangeHasAFewReadableRpmTicks() {
        val ticks = GraphAxis.rpmTicks(1200f, 4200f)
        assertTrue(ticks.size in 3..6)
        assertTrue(ticks.contains(2000))
        assertTrue(ticks.contains(3000))
        assertTrue(ticks.contains(4000))
        assertTrue(ticks.zipWithNext().all { (a, b) -> b - a >= 200 })
    }

    @Test
    fun fullWindowLabelsTimeInSecondsAgo() {
        assertEquals(listOf(0, 10, 20, 30), GraphAxis.timeTicks(30f))
        assertEquals(30f, GraphAxis.timeSpanSec(0, emptyList()))
    }

    @Test
    fun slowSampleWindowDoesNotCrowdTheOldestTimeTick() {
        assertEquals(listOf(0, 15, 30, 45, 60), GraphAxis.timeTicks(68f))
    }

    @Test
    fun missingTimestampsFallBackToTheSampleHop() {
        val ages = GraphAxis.agesOrHop(3, emptyList())
        assertEquals(listOf(0.4f, 0.2f, 0f), ages)
    }
}
