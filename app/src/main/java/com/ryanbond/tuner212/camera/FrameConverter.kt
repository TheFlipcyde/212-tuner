package com.ryanbond.tuner212.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import androidx.camera.core.ImageProxy
import com.ryanbond.tuner212.dsp.guide.GrayImage
import com.ryanbond.tuner212.dsp.training.ExifStripper
import java.io.ByteArrayOutputStream

object FrameConverter {
    fun toUprightGray(image: ImageProxy, maxWidth: Int = 320): GrayImage {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val width = image.width
        val height = image.height
        val raw = ByteArray(width * height)
        buffer.rewind()
        if (pixelStride == 1 && rowStride == width) {
            val toRead = minOf(raw.size, buffer.remaining())
            buffer.get(raw, 0, toRead)
        } else {
            var offset = 0
            for (y in 0 until height) {
                val rowStart = y * rowStride
                for (x in 0 until width) {
                    val index = rowStart + x * pixelStride
                    raw[offset++] = if (index < buffer.limit()) buffer.get(index) else 0
                }
            }
        }
        return GrayImage(width, height, raw)
            .rotateClockwise(image.imageInfo.rotationDegrees)
            .downscale(maxWidth)
    }

    fun toUprightJpeg(image: ImageProxy, maxWidth: Int = 960, quality: Int = 80): ByteArray? {
        if (image.format != ImageFormat.YUV_420_888) return null
        val nv21 = yuv420ToNv21(image) ?: return null
        val yuv = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val raw = ByteArrayOutputStream()
        yuv.compressToJpeg(Rect(0, 0, image.width, image.height), quality, raw)
        val decoded = BitmapFactory.decodeByteArray(raw.toByteArray(), 0, raw.size()) ?: return null
        val rotated = rotateAndScale(decoded, image.imageInfo.rotationDegrees, maxWidth)
        if (rotated !== decoded) decoded.recycle()
        val jpeg = ByteArrayOutputStream()
        rotated.compress(Bitmap.CompressFormat.JPEG, quality, jpeg)
        rotated.recycle()
        return ExifStripper.stripJpeg(jpeg.toByteArray())
    }

    private fun rotateAndScale(source: Bitmap, degrees: Int, maxWidth: Int): Bitmap {
        val matrix = Matrix()
        if (degrees != 0) matrix.postRotate(degrees.toFloat())
        val upright = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (upright.width <= maxWidth) return upright
        val scale = maxWidth.toFloat() / upright.width
        val scaled = Bitmap.createScaledBitmap(upright, maxWidth, (upright.height * scale).toInt().coerceAtLeast(1), true)
        if (scaled !== upright) upright.recycle()
        return scaled
    }

    private fun yuv420ToNv21(image: ImageProxy): ByteArray? {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val width = image.width
        val height = image.height
        val nv21 = ByteArray(width * height * 3 / 2)
        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer
        var offset = 0
        for (row in 0 until height) {
            val rowStart = row * yPlane.rowStride
            for (col in 0 until width) {
                val index = rowStart + col * yPlane.pixelStride
                nv21[offset++] = if (index < yBuffer.limit()) yBuffer.get(index) else 0
            }
        }
        val chromaHeight = height / 2
        val chromaWidth = width / 2
        var chroma = width * height
        for (row in 0 until chromaHeight) {
            for (col in 0 until chromaWidth) {
                val uIndex = row * uPlane.rowStride + col * uPlane.pixelStride
                val vIndex = row * vPlane.rowStride + col * vPlane.pixelStride
                nv21[chroma++] = if (vIndex < vBuffer.limit()) vBuffer.get(vIndex) else 0
                nv21[chroma++] = if (uIndex < uBuffer.limit()) uBuffer.get(uIndex) else 0
            }
        }
        return nv21
    }
}
