package com.ryanbond.tuner212.dsp.guide

import kotlin.math.sqrt

data class TrackedLandmark(
    val kind: CarbLandmark,
    val x: Float,
    val y: Float,
    val score: Float,
    val locked: Boolean,
)

/**
 * On-device patch tracker. After the user (or a detector) marks a screw, a
 * small luminance template is stored and relocated each frame with normalized
 * cross-correlation in a local search window.
 */
class PatchTracker(
    private val patchRadius: Int = 10,
    private val searchRadius: Int = 26,
    private val minScore: Float = 0.42f,
) {
    private data class Track(
        val kind: CarbLandmark,
        var x: Int,
        var y: Int,
        var score: Float,
        var locked: Boolean,
        val template: FloatArray,
        val tw: Int,
        val th: Int,
    )

    private val tracks = LinkedHashMap<CarbLandmark, Track>()
    private var lastWidth = 0
    private var lastHeight = 0

    val lockedKinds: Set<CarbLandmark> get() = tracks.filterValues { it.locked }.keys

    fun clear() {
        tracks.clear()
        lastWidth = 0
        lastHeight = 0
    }

    fun unlock(kind: CarbLandmark) {
        tracks.remove(kind)
    }

    fun lock(kind: CarbLandmark, image: GrayImage, x: Int, y: Int): Boolean {
        val template = extractPatch(image, x, y) ?: return false
        if (variance(template) < 18f) return false
        tracks[kind] = Track(
            kind = kind,
            x = x.coerceIn(0, image.width - 1),
            y = y.coerceIn(0, image.height - 1),
            score = 1f,
            locked = true,
            template = template,
            tw = patchRadius * 2 + 1,
            th = patchRadius * 2 + 1,
        )
        lastWidth = image.width
        lastHeight = image.height
        return true
    }

    fun lockNormalized(kind: CarbLandmark, image: GrayImage, nx: Float, ny: Float): Boolean {
        val x = (nx.coerceIn(0f, 1f) * (image.width - 1)).toInt()
        val y = (ny.coerceIn(0f, 1f) * (image.height - 1)).toInt()
        return lock(kind, image, x, y)
    }

    fun update(image: GrayImage): List<TrackedLandmark> {
        if (tracks.isEmpty()) return emptyList()
        if (lastWidth != 0 && (image.width != lastWidth || image.height != lastHeight)) {
            val sx = image.width.toFloat() / lastWidth.toFloat()
            val sy = image.height.toFloat() / lastHeight.toFloat()
            tracks.values.forEach { track ->
                track.x = (track.x * sx).toInt().coerceIn(0, image.width - 1)
                track.y = (track.y * sy).toInt().coerceIn(0, image.height - 1)
            }
        }
        lastWidth = image.width
        lastHeight = image.height

        return tracks.values.map { track ->
            val match = search(image, track)
            if (match != null && match.third >= minScore) {
                track.x = match.first
                track.y = match.second
                track.score = match.third
                track.locked = true
            } else {
                track.score = match?.third ?: 0f
                track.locked = false
            }
            TrackedLandmark(
                kind = track.kind,
                x = track.x.toFloat() / (image.width - 1).coerceAtLeast(1),
                y = track.y.toFloat() / (image.height - 1).coerceAtLeast(1),
                score = track.score,
                locked = track.locked,
            )
        }
    }

    fun pixelCenter(kind: CarbLandmark): Pair<Int, Int>? {
        val track = tracks[kind] ?: return null
        return track.x to track.y
    }

    fun snapshot(imageWidth: Int, imageHeight: Int): List<TrackedLandmark> {
        return tracks.values.map { track ->
            TrackedLandmark(
                kind = track.kind,
                x = track.x.toFloat() / (imageWidth - 1).coerceAtLeast(1),
                y = track.y.toFloat() / (imageHeight - 1).coerceAtLeast(1),
                score = track.score,
                locked = track.locked,
            )
        }
    }

    private fun search(image: GrayImage, track: Track): Triple<Int, Int, Float>? {
        var bestX = track.x
        var bestY = track.y
        var best = -1f
        val x0 = (track.x - searchRadius).coerceAtLeast(patchRadius)
        val y0 = (track.y - searchRadius).coerceAtLeast(patchRadius)
        val x1 = (track.x + searchRadius).coerceAtMost(image.width - 1 - patchRadius)
        val y1 = (track.y + searchRadius).coerceAtMost(image.height - 1 - patchRadius)
        if (x1 < x0 || y1 < y0) return null
        for (y in y0..y1) {
            for (x in x0..x1) {
                val patch = extractPatch(image, x, y) ?: continue
                val score = ncc(track.template, patch)
                if (score > best) {
                    best = score
                    bestX = x
                    bestY = y
                }
            }
        }
        return Triple(bestX, bestY, best)
    }

    private fun extractPatch(image: GrayImage, cx: Int, cy: Int): FloatArray? {
        if (image.width < patchRadius * 2 + 1 || image.height < patchRadius * 2 + 1) return null
        val x = cx.coerceIn(patchRadius, image.width - 1 - patchRadius)
        val y = cy.coerceIn(patchRadius, image.height - 1 - patchRadius)
        val size = patchRadius * 2 + 1
        val out = FloatArray(size * size)
        var i = 0
        for (py in (y - patchRadius)..(y + patchRadius)) {
            for (px in (x - patchRadius)..(x + patchRadius)) {
                out[i++] = image.luminance(px, py).toFloat()
            }
        }
        return out
    }

    private fun ncc(a: FloatArray, b: FloatArray): Float {
        val n = a.size
        var meanA = 0f
        var meanB = 0f
        for (i in 0 until n) {
            meanA += a[i]
            meanB += b[i]
        }
        meanA /= n
        meanB /= n
        var num = 0f
        var denA = 0f
        var denB = 0f
        for (i in 0 until n) {
            val da = a[i] - meanA
            val db = b[i] - meanB
            num += da * db
            denA += da * da
            denB += db * db
        }
        val den = sqrt(denA * denB)
        return if (den < 1e-3f) 0f else num / den
    }

    private fun variance(values: FloatArray): Float {
        var mean = 0f
        for (v in values) mean += v
        mean /= values.size
        var acc = 0f
        for (v in values) {
            val d = v - mean
            acc += d * d
        }
        return acc / values.size
    }
}
