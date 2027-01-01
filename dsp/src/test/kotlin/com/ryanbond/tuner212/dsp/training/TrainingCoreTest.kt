package com.ryanbond.tuner212.dsp.training

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TrainingCoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun optedOutCollectsAndUploadsNothing() {
        var consent = TrainingConsent(optedIn = false)
        val queue = TrainingQueue(folder.newFolder("q"), consent = { consent })
        assertNull(queue.enqueue("audio", byteArrayOf(1, 2, 3), """{"rpm":1800}"""))
        assertTrue(queue.list().isEmpty())
        consent = TrainingConsent(optedIn = true, reviewBeforeUpload = false)
        val item = queue.enqueue("audio", byteArrayOf(1, 2, 3), """{"rpm":1800}""")
        assertNotNull(item)
        consent = TrainingConsent(optedIn = false)
        assertTrue(queue.due().isEmpty())
        assertFalse(ConsentGate.canUpload(consent))
    }

    @Test
    fun stripsExifApp1FromJpeg() {
        val jpeg = jpegWithExif()
        assertTrue(ExifStripper.containsExifOrXmp(jpeg))
        val stripped = ExifStripper.stripJpeg(jpeg)
        assertFalse(ExifStripper.containsExifOrXmp(stripped))
        assertEquals(0xFF.toByte(), stripped[0])
        assertEquals(0xD8.toByte(), stripped[1])
        assertTrue(stripped.size < jpeg.size)
    }

    @Test
    fun failedUploadBacksOffThenBecomesDue() {
        val consent = TrainingConsent(optedIn = true, reviewBeforeUpload = false)
        val queue = TrainingQueue(folder.newFolder("retry"), consent = { consent })
        val item = queue.enqueue("audio", byteArrayOf(9), "{}", nowMs = 1_000L)!!
        assertEquals(1, queue.due(1_000L).size)
        queue.markFailed(item.id, nowMs = 1_000L)
        assertTrue(queue.due(1_000L).isEmpty())
        val wait = RetryPolicy.backoffMs(1)
        assertEquals(1, queue.due(1_000L + wait).size)
        queue.markUploaded(item.id, "remote-1")
        assertTrue(queue.due(1_000L + wait).isEmpty())
        assertEquals("uploaded", queue.list().single().status)
    }

    @Test
    fun reviewBeforeUploadDefaultsOff() {
        assertFalse(TrainingConsent().reviewBeforeUpload)
        val consent = TrainingConsent(optedIn = true)
        val queue = TrainingQueue(folder.newFolder("default-review"), consent = { consent })
        val item = queue.enqueue("audio", byteArrayOf(1, 2, 3), """{"rpm":1800}""")!!
        assertEquals("queued", item.status)
    }

    @Test
    fun reviewKeepsItemUntilApproved() {
        val consent = TrainingConsent(optedIn = true, reviewBeforeUpload = true)
        val queue = TrainingQueue(folder.newFolder("review"), consent = { consent })
        val item = queue.enqueue("image", byteArrayOf(1), """{"w":10}""")!!
        assertEquals("pending_review", item.status)
        assertTrue(queue.due().isEmpty())
        queue.approve(item.id)
        assertEquals(1, queue.due().size)
    }

    @Test
    fun manifestsAreTrainingFriendly() {
        val csv = TrainingManifest.audioCsv(
            listOf(
                mapOf(
                    "clip_id" to "c1",
                    "install_id" to "inst",
                    "duration_sec" to "8.0",
                    "estimated_rpm" to "1810",
                    "stability_score" to "90",
                    "stability_label" to "Steady",
                    "user_label" to "idle smooth",
                    "tach_rpm" to "1800",
                    "screw_type" to "UNKNOWN",
                    "jet" to "#36",
                    "mods" to "exhaust",
                    "altitude_bucket" to "3000-4999",
                    "file" to "c1.wav",
                ),
            ),
        )
        assertTrue(csv.startsWith("clip_id,install_id"))
        assertTrue(csv.contains("idle smooth"))
        val json = TrainingManifest.audioJson(listOf(mapOf("clip_id" to "c1", "user_label" to "hunting")))
        assertTrue(json.contains("\"clip_id\":\"c1\""))
        val coco = TrainingManifest.coco(
            listOf(
                CocoImage(
                    id = 1,
                    fileName = "frame.jpg",
                    width = 100,
                    height = 50,
                    keypoints = listOf(CocoKeypoint("idle_speed", 0.5, 0.4)),
                ),
            ),
        )
        assertTrue(coco.contains("\"categories\""))
        assertTrue(coco.contains("idle_speed"))
        assertTrue(coco.contains("\"keypoints\""))
        assertEquals("3000-4999", AltitudeBucket.of(4200))
    }

    private fun jpegWithExif(): ByteArray {
        val exifPayload = "Exif\u0000\u0000GPSLatitude".toByteArray(Charsets.ISO_8859_1)
        val len = exifPayload.size + 2
        return byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(),
            0xFF.toByte(), 0xE1.toByte(),
            ((len shr 8) and 0xFF).toByte(), (len and 0xFF).toByte(),
        ) + exifPayload + byteArrayOf(
            0xFF.toByte(), 0xDA.toByte(), 0x00, 0x08, 0, 0, 0, 0, 0, 0,
            0xFF.toByte(), 0xD9.toByte(),
        )
    }
}
