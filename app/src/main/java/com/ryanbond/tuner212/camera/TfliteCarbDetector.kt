package com.ryanbond.tuner212.camera

import android.content.Context
import com.ryanbond.tuner212.dsp.guide.CarbDetector
import com.ryanbond.tuner212.dsp.guide.CarbLandmark
import com.ryanbond.tuner212.dsp.guide.DetectedLandmark
import com.ryanbond.tuner212.dsp.guide.GrayImage
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Optional on-device detector. Loads `assets/carb_detector.tflite` when present.
 *
 * Expected contract (document in README):
 * - Input: 1 x 320 x 320 x 3 float32 RGB, values 0..1
 * - Output: 1 x 3 x 3 float32 — rows are idle speed, mixture, bowl;
 *   columns are normalized x, normalized y, confidence.
 *
 * If the asset is missing or the tensors do not match, [ready] is false and
 * [detect] returns no points so the assisted tracker stays in charge.
 */
class TfliteCarbDetector(context: Context) : CarbDetector {
    override val name: String = "tflite"
    override val ready: Boolean

    private val interpreter: Interpreter?
    private val inputSize = 320

    init {
        var loaded: Interpreter? = null
        var ok = false
        try {
            val model = loadModel(context, MODEL_ASSET)
            val options = Interpreter.Options().apply { setNumThreads(2) }
            val candidate = Interpreter(model, options)
            val inShape = candidate.getInputTensor(0).shape()
            val outShape = candidate.getOutputTensor(0).shape()
            ok = inShape.contentEquals(intArrayOf(1, inputSize, inputSize, 3)) &&
                outShape.size == 3 &&
                outShape[0] == 1 &&
                outShape[1] == 3 &&
                outShape[2] == 3
            if (ok) {
                loaded = candidate
            } else {
                candidate.close()
            }
        } catch (_: Exception) {
            loaded = null
            ok = false
        }
        interpreter = loaded
        ready = ok
    }

    override fun detect(image: GrayImage): List<DetectedLandmark> {
        val tflite = interpreter ?: return emptyList()
        if (!ready) return emptyList()
        val input = ByteBuffer.allocateDirect(4 * inputSize * inputSize * 3).order(ByteOrder.nativeOrder())
        for (y in 0 until inputSize) {
            val sy = ((y + 0.5f) * image.height / inputSize).toInt().coerceIn(0, image.height - 1)
            for (x in 0 until inputSize) {
                val sx = ((x + 0.5f) * image.width / inputSize).toInt().coerceIn(0, image.width - 1)
                val v = image.luminance(sx, sy) / 255f
                input.putFloat(v)
                input.putFloat(v)
                input.putFloat(v)
            }
        }
        input.rewind()
        val output = Array(1) { Array(3) { FloatArray(3) } }
        return try {
            tflite.run(input, output)
            val kinds = arrayOf(CarbLandmark.IDLE_SPEED, CarbLandmark.MIXTURE, CarbLandmark.BOWL)
            kinds.mapIndexed { index, kind ->
                val row = output[0][index]
                DetectedLandmark(
                    kind = kind,
                    x = row[0].coerceIn(0f, 1f),
                    y = row[1].coerceIn(0f, 1f),
                    confidence = row[2].coerceIn(0f, 1f),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun close() {
        interpreter?.close()
    }

    companion object {
        const val MODEL_ASSET = "carb_detector.tflite"

        private fun loadModel(context: Context, asset: String): MappedByteBuffer {
            context.assets.openFd(asset).use { fd ->
                FileInputStream(fd.fileDescriptor).use { input ->
                    return input.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
                }
            }
        }
    }
}
