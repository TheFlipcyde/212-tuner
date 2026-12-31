package com.ryanbond.tuner212.dsp.guide

enum class CarbLandmark {
    IDLE_SPEED,
    MIXTURE,
    BOWL,
}

data class DetectedLandmark(
    val kind: CarbLandmark,
    /** Normalized 0–1 in the upright analysis frame. */
    val x: Float,
    val y: Float,
    val confidence: Float,
)

/**
 * Pluggable carb landmark detector. The shipping app uses assisted marking
 * unless a later model returns credible points. Implement this interface to
 * wrap a custom TFLite (or other) model.
 */
interface CarbDetector {
    val name: String
    val ready: Boolean
    fun detect(image: GrayImage): List<DetectedLandmark>
}

/** Default detector: no automatic boxes. The user taps or aligns the outline. */
class AssistedCarbDetector : CarbDetector {
    override val name: String = "assisted"
    override val ready: Boolean = true
    override fun detect(image: GrayImage): List<DetectedLandmark> = emptyList()
}

/**
 * Runs detectors in order and keeps the first result whose landmarks all meet
 * [minConfidence]. Used so a future model can take over without changing UI.
 */
class CompositeCarbDetector(
    private val detectors: List<CarbDetector>,
    private val minConfidence: Float = 0.70f,
) : CarbDetector {
    override val name: String = detectors.joinToString("+") { it.name }
    override val ready: Boolean = detectors.any { it.ready }

    override fun detect(image: GrayImage): List<DetectedLandmark> {
        for (detector in detectors) {
            if (!detector.ready) continue
            val hits = detector.detect(image).filter { it.confidence >= minConfidence }
            if (hits.isNotEmpty()) return hits
        }
        return emptyList()
    }
}
