package com.ryanbond.tuner212.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.ryanbond.tuner212.dsp.EngineMode
import com.ryanbond.tuner212.dsp.RpmConfig
import com.ryanbond.tuner212.dsp.RpmEstimate
import com.ryanbond.tuner212.dsp.RpmEstimator
import com.ryanbond.tuner212.dsp.RpmTracker
import com.ryanbond.tuner212.dsp.StabilityAnalyzer
import com.ryanbond.tuner212.dsp.StabilitySnapshot
import com.ryanbond.tuner212.dsp.SyntheticEngineAudio
import kotlin.concurrent.thread
import kotlin.math.min

data class LiveSample(
    val estimate: RpmEstimate,
    val smoothedRpm: Double?,
    val stability: StabilitySnapshot,
    val timestampMs: Long,
)

class EngineListener(
    private val onSample: (LiveSample) -> Unit,
    private val onError: (String) -> Unit,
) {
    @Volatile private var running = false
    @Volatile private var captureEnabled = false
    private val capture = ArrayDeque<Short>()
    private val captureLock = Any()
    private var worker: Thread? = null
    private var estimator = RpmEstimator()
    private val tracker = RpmTracker()
    private val stability = StabilityAnalyzer()

    fun start(config: ListenConfig) {
        stop()
        estimator = RpmEstimator(
            RpmConfig(
                engineMode = config.engineMode,
                minRpm = config.minRpm,
                maxRpm = config.maxRpm,
            ),
        )
        tracker.reset()
        stability.reset()
        running = true
        worker = thread(name = "engine-listener", isDaemon = true) {
            if (config.demoMode) runDemo(config) else runMic(config)
        }
    }

    fun setCaptureEnabled(enabled: Boolean) {
        captureEnabled = enabled
        if (!enabled) {
            synchronized(captureLock) { capture.clear() }
        }
    }

    fun snapshotClip(seconds: Double = 8.0): ShortArray? {
        val want = (SAMPLE_RATE * seconds).toInt()
        val copy = synchronized(captureLock) {
            if (capture.size < SAMPLE_RATE * 2) return null
            capture.toShortArray()
        }
        return if (copy.size <= want) copy else copy.copyOfRange(copy.size - want, copy.size)
    }

    fun stop() {
        running = false
        worker?.join(500)
        worker = null
    }

    @SuppressLint("MissingPermission")
    private fun runMic(config: ListenConfig) {
        val sampleRate = SAMPLE_RATE
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            onError("This phone cannot open a microphone buffer.")
            return
        }
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
        } catch (t: Throwable) {
            onError("Microphone failed to open: ${t.message}")
            return
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            onError("Microphone is not available. Check permission and that no other app is using it.")
            return
        }

        val window = (sampleRate * WINDOW_SEC).toInt()
        val hop = (sampleRate * HOP_SEC).toInt()
        val ring = FloatArray(window)
        val pcm = ShortArray(hop)
        var filled = 0

        try {
            recorder.startRecording()
            while (running) {
                val n = recorder.read(pcm, 0, pcm.size)
                if (n <= 0) continue
                rememberPcm(pcm, n)
                // Slide left by n samples and append new audio.
                if (n < window) {
                    System.arraycopy(ring, n, ring, 0, window - n)
                    val start = window - n
                    for (i in 0 until n) {
                        ring[start + i] = pcm[i] / 32768.0f
                    }
                }
                filled = min(window, filled + n)
                if (filled >= window) {
                    emit(ring, sampleRate)
                }
            }
        } catch (t: Throwable) {
            onError("Listening stopped: ${t.message}")
        } finally {
            try {
                recorder.stop()
            } catch (_: Throwable) {
            }
            recorder.release()
        }
    }

    private fun runDemo(config: ListenConfig) {
        val sampleRate = SAMPLE_RATE
        val window = (sampleRate * WINDOW_SEC).toInt()
        val hopMs = (HOP_SEC * 1000).toLong()
        var t = 0.0
        while (running) {
            val rpm = config.demoRpm + 18.0 * kotlin.math.sin(t)
            val audio = SyntheticEngineAudio.generate(
                rpm = rpm,
                mode = config.engineMode,
                durationSec = WINDOW_SEC,
                sampleRate = sampleRate,
                noiseAmplitude = 0.16,
                seed = (t * 1000).toLong() + 3,
            )
            val slice = if (audio.size >= window) audio.copyOf(window) else audio
            val shorts = ShortArray(slice.size) { (slice[it] * 32767f).toInt().toShort() }
            rememberPcm(shorts, shorts.size)
            emit(slice, sampleRate)
            t += HOP_SEC
            try {
                Thread.sleep(hopMs)
            } catch (_: InterruptedException) {
                break
            }
        }
    }

    private fun rememberPcm(pcm: ShortArray, count: Int) {
        if (!captureEnabled) return
        synchronized(captureLock) {
            for (i in 0 until count) {
                capture.addLast(pcm[i])
                if (capture.size > SAMPLE_RATE * 10) capture.removeFirst()
            }
        }
    }

    private fun emit(pcm: FloatArray, sampleRate: Int) {
        val estimate = estimator.estimate(pcm, sampleRate)
        val smoothed = if (estimate.locked) tracker.push(estimate.rpm) else tracker.current()
        if (estimate.locked) stability.push(smoothed)
        onSample(
            LiveSample(
                estimate = estimate,
                smoothedRpm = smoothed,
                stability = stability.snapshot(),
                timestampMs = System.currentTimeMillis(),
            ),
        )
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val WINDOW_SEC = 1.25
        const val HOP_SEC = 0.20
    }
}

data class ListenConfig(
    val engineMode: EngineMode,
    val minRpm: Double,
    val maxRpm: Double,
    val demoMode: Boolean,
    val demoRpm: Double = 1800.0,
)
