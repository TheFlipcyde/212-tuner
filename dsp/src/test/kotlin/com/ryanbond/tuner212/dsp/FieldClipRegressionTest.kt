package com.ryanbond.tuner212.dsp

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class FieldClipRegressionTest {
    @Test
    fun videoIdleStaysNear1800() {
        val track = track("field/video-idle.wav")
        assertTrue("video locked ${track.locked}/${track.windows}", track.locked >= track.windows - 1)
        assertNotNull(track.medianRpm)
        val rpm = track.medianRpm!!
        assertTrue("video idle $rpm", rpm in 1700.0..1950.0)
        assertTrue("video should not octave-jump, max ${track.maxRpm}", (track.maxRpm ?: 0.0) < 2400.0)
    }

    @Test
    fun octaveProneIdleDoesNotLockAtDoubleRate() {
        val track = track("field/idle-octave.wav")
        assertTrue("octave clip locked ${track.locked}/${track.windows}", track.locked >= 4)
        val rpm = track.medianRpm!!
        assertTrue("octave-prone idle $rpm", rpm in 1600.0..2100.0)
        assertTrue("must not lock near 2x idle, max ${track.maxRpm}", (track.maxRpm ?: 9999.0) < 2600.0)
    }

    @Test
    fun stumbleClipStaysLowRatherThanDoubling() {
        val track = track("field/stumble.wav")
        assertTrue("stumble locked ${track.locked}/${track.windows}", track.locked >= 3)
        val rpm = track.medianRpm!!
        assertTrue("stumble rpm $rpm", rpm in 950.0..1450.0)
        assertTrue("stumble must not double, max ${track.maxRpm}", (track.maxRpm ?: 9999.0) < 1800.0)
    }

    private data class Track(
        val medianRpm: Double?,
        val maxRpm: Double?,
        val locked: Int,
        val windows: Int,
    )

    private fun track(resource: String): Track {
        val (sr, pcm) = readWav(resource)
        val estimator = RpmEstimator(RpmConfig.stock212())
        val window = (sr * 1.25).toInt()
        val hop = (sr * 0.20).toInt()
        val rpms = mutableListOf<Double>()
        var windows = 0
        var i = 0
        while (i + window <= pcm.size) {
            windows++
            val est = estimator.estimate(pcm.copyOfRange(i, i + window), sr)
            if (est.locked && est.rpm != null) rpms += est.rpm!!
            i += hop
        }
        val median = if (rpms.isEmpty()) null else rpms.sorted()[rpms.size / 2]
        return Track(median, rpms.maxOrNull(), rpms.size, windows)
    }

    private fun readWav(resource: String): Pair<Int, FloatArray> {
        val stream = checkNotNull(javaClass.classLoader.getResourceAsStream(resource)) { resource }
        val bytes = stream.readBytes()
        var pos = 12
        var dataOff = 44
        var dataLen = bytes.size - 44
        val head = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        head.position(22)
        val channels = head.short.toInt()
        val sr = head.int
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4)
            val len = ByteBuffer.wrap(bytes, pos + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (id == "data") {
                dataOff = pos + 8
                dataLen = len
                break
            }
            pos += 8 + len
        }
        val samples = dataLen / 2 / channels
        val pcm = FloatArray(samples)
        val bb = ByteBuffer.wrap(bytes, dataOff, dataLen).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until samples) {
            pcm[i] = bb.short / 32768f
            if (channels > 1) bb.short
        }
        return sr to pcm
    }
}
