package com.ryanbond.tuner212.dsp.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PatchTrackerTest {
    @Test
    fun followsMovedScrewPatch() {
        val tracker = PatchTracker(patchRadius = 6, searchRadius = 20, minScore = 0.5f)
        val start = frameWithBlob(80, 80, 22, 24)
        assertTrue(tracker.lock(CarbLandmark.IDLE_SPEED, start, 22, 24))

        val moved = frameWithBlob(80, 80, 34, 31)
        val tracks = tracker.update(moved)
        assertEquals(1, tracks.size)
        val track = tracks.first()
        assertTrue("tracker should stay locked, score=${track.score}", track.locked)
        val px = track.x * 79f
        val py = track.y * 79f
        assertTrue("x ${px} should follow blob", abs(px - 34f) <= 2.5f)
        assertTrue("y ${py} should follow blob", abs(py - 31f) <= 2.5f)
    }

    @Test
    fun losesLockOnBlankFrame() {
        val tracker = PatchTracker(patchRadius = 6, searchRadius = 12, minScore = 0.55f)
        val start = frameWithBlob(64, 64, 20, 20)
        assertTrue(tracker.lock(CarbLandmark.MIXTURE, start, 20, 20))
        val blank = GrayImage.filled(64, 64, 40)
        val track = tracker.update(blank).first()
        assertFalse(track.locked)
    }

    @Test
    fun rejectsFlatPatch() {
        val tracker = PatchTracker()
        val flat = GrayImage.filled(48, 48, 90)
        assertFalse(tracker.lock(CarbLandmark.BOWL, flat, 20, 20))
    }

    @Test
    fun rotateClockwiseMovesCornerPixel() {
        val pixels = ByteArray(6) { 0 }
        pixels[0] = 200.toByte() // (0,0) in 3x2
        val image = GrayImage(3, 2, pixels)
        val rotated = image.rotateClockwise(90)
        assertEquals(2, rotated.width)
        assertEquals(3, rotated.height)
        // 90 CW: (0,0) -> (height-1, 0) = (1, 0)
        assertEquals(200, rotated.luminance(1, 0))
    }

    private fun frameWithBlob(width: Int, height: Int, cx: Int, cy: Int): GrayImage {
        val pixels = ByteArray(width * height) { 30 }
        for (y in (cy - 4)..(cy + 4)) {
            for (x in (cx - 4)..(cx + 4)) {
                if (x in 0 until width && y in 0 until height) {
                    val edge = abs(x - cx) == 4 || abs(y - cy) == 4
                    pixels[y * width + x] = if (edge) 220.toByte() else 90.toByte()
                }
            }
        }
        // unique corner so the patch is not rotationally bland
        if (cx + 2 in 0 until width && cy - 2 in 0 until height) {
            pixels[(cy - 2) * width + (cx + 2)] = 255.toByte()
        }
        return GrayImage(width, height, pixels)
    }
}
