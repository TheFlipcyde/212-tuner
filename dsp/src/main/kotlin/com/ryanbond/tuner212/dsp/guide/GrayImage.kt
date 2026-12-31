package com.ryanbond.tuner212.dsp.guide

/**
 * 8-bit luminance frame used by the carb tracker and optional detector.
 * Pixels are row-major, 0 = black, 255 = white.
 */
class GrayImage(
    val width: Int,
    val height: Int,
    val pixels: ByteArray,
) {
    init {
        require(width > 0 && height > 0) { "image size must be positive" }
        require(pixels.size == width * height) { "pixel buffer does not match ${width}x$height" }
    }

    fun luminance(x: Int, y: Int): Int {
        val cx = x.coerceIn(0, width - 1)
        val cy = y.coerceIn(0, height - 1)
        return pixels[cy * width + cx].toInt() and 0xFF
    }

    fun downscale(maxWidth: Int): GrayImage {
        if (width <= maxWidth) return this
        val scale = maxWidth.toFloat() / width.toFloat()
        val nw = maxWidth
        val nh = (height * scale).toInt().coerceAtLeast(1)
        val out = ByteArray(nw * nh)
        for (y in 0 until nh) {
            val sy = ((y + 0.5f) / scale).toInt().coerceIn(0, height - 1)
            for (x in 0 until nw) {
                val sx = ((x + 0.5f) / scale).toInt().coerceIn(0, width - 1)
                out[y * nw + x] = pixels[sy * width + sx]
            }
        }
        return GrayImage(nw, nh, out)
    }

    /**
     * Rotate clockwise by 0, 90, 180, or 270 degrees so the buffer matches
     * the upright camera preview.
     */
    fun rotateClockwise(degrees: Int): GrayImage {
        val d = ((degrees % 360) + 360) % 360
        return when (d) {
            0 -> this
            90 -> {
                val out = ByteArray(width * height)
                val nw = height
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        val nx = height - 1 - y
                        val ny = x
                        out[ny * nw + nx] = pixels[y * width + x]
                    }
                }
                GrayImage(height, width, out)
            }
            180 -> {
                val out = ByteArray(width * height)
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        out[(height - 1 - y) * width + (width - 1 - x)] = pixels[y * width + x]
                    }
                }
                GrayImage(width, height, out)
            }
            270 -> {
                val out = ByteArray(width * height)
                val nw = height
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        val nx = y
                        val ny = width - 1 - x
                        out[ny * nw + nx] = pixels[y * width + x]
                    }
                }
                GrayImage(height, width, out)
            }
            else -> this
        }
    }

    companion object {
        fun filled(width: Int, height: Int, value: Int = 0): GrayImage {
            val v = value.coerceIn(0, 255).toByte()
            return GrayImage(width, height, ByteArray(width * height) { v })
        }
    }
}
