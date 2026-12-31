package com.ryanbond.tuner212.camera

import com.ryanbond.tuner212.dsp.guide.AssistedCarbDetector
import com.ryanbond.tuner212.dsp.guide.CarbDetector
import com.ryanbond.tuner212.dsp.guide.CarbLandmark
import com.ryanbond.tuner212.dsp.guide.CompositeCarbDetector
import com.ryanbond.tuner212.dsp.guide.GrayImage
import com.ryanbond.tuner212.dsp.guide.MeasuredTurn
import com.ryanbond.tuner212.dsp.guide.PatchTracker
import com.ryanbond.tuner212.dsp.guide.SlotAngleEstimate
import com.ryanbond.tuner212.dsp.guide.SlotAngleEstimator
import com.ryanbond.tuner212.dsp.guide.TrackedLandmark
import com.ryanbond.tuner212.dsp.guide.TurnAccumulator

data class GuideOverlayPoint(
    val kind: CarbLandmark,
    val x: Float,
    val y: Float,
    val locked: Boolean,
    val score: Float,
)

data class GuideFrameResult(
    val overlay: List<GuideOverlayPoint>,
    val mixtureAngle: SlotAngleEstimate? = null,
    val measuredTurn: MeasuredTurn? = null,
)

/**
 * Holds the latest analysis frame, optional detector hits, patch tracks, and
 * mixture-screw slot angle so a turn can be measured while the screw is circled.
 */
class CarbGuideSession(
    extraDetector: CarbDetector? = null,
) {
    private val tracker = PatchTracker()
    private val detector: CarbDetector = CompositeCarbDetector(
        listOfNotNull(extraDetector, AssistedCarbDetector()),
    )
    private val turnAccumulator = TurnAccumulator()

    @Volatile
    var lastFrame: GrayImage? = null
        private set

    @Volatile
    var detectorReady: Boolean = extraDetector?.ready == true
        private set

    @Volatile
    var detectorName: String = detector.name
        private set

    private var autoTried = false

    fun onFrame(image: GrayImage): GuideFrameResult {
        lastFrame = image
        if (tracker.lockedKinds.isEmpty() && !autoTried && detector.ready) {
            autoTried = true
            val hits = detector.detect(image)
            hits.forEach { hit ->
                tracker.lockNormalized(hit.kind, image, hit.x, hit.y)
            }
        }
        val tracked = if (tracker.snapshot(image.width, image.height).isNotEmpty()) {
            tracker.update(image)
        } else {
            emptyList()
        }
        val mixture = tracked.firstOrNull { it.kind == CarbLandmark.MIXTURE && it.locked }
        var angle: SlotAngleEstimate? = null
        var turn: MeasuredTurn? = null
        if (mixture != null) {
            val center = tracker.pixelCenter(CarbLandmark.MIXTURE)
            if (center != null) {
                angle = SlotAngleEstimator.estimate(image, center.first, center.second, radius = 10)
                turn = turnAccumulator.push(angle)
            }
        } else {
            turnAccumulator.reset()
        }
        return GuideFrameResult(tracked.map { it.toOverlay() }, angle, turn)
    }

    fun mark(kind: CarbLandmark, nx: Float, ny: Float): Boolean {
        val frame = lastFrame ?: return false
        val locked = tracker.lockNormalized(kind, frame, nx, ny)
        if (kind == CarbLandmark.MIXTURE) turnAccumulator.reset()
        return locked
    }

    fun lockOutline(points: Map<CarbLandmark, Pair<Float, Float>>): Int {
        val frame = lastFrame ?: return 0
        var locked = 0
        points.forEach { (kind, pos) ->
            if (tracker.lockNormalized(kind, frame, pos.first, pos.second)) locked++
        }
        turnAccumulator.reset()
        return locked
    }

    fun clear() {
        tracker.clear()
        autoTried = false
        turnAccumulator.reset()
    }

    fun current(imageWidth: Int = lastFrame?.width ?: 1, imageHeight: Int = lastFrame?.height ?: 1): List<GuideOverlayPoint> {
        return tracker.snapshot(imageWidth, imageHeight).map { it.toOverlay() }
    }

    private fun TrackedLandmark.toOverlay() = GuideOverlayPoint(kind, x, y, locked, score)
}
