package com.ryanbond.tuner212.dsp.training

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.min

data class TrainingConsent(
    val optedIn: Boolean = false,
    val reviewBeforeUpload: Boolean = false,
    val allowCellular: Boolean = false,
    val closedTestPromptShown: Boolean = false,
)

object ConsentGate {
    fun canCollect(consent: TrainingConsent): Boolean = consent.optedIn
    fun canUpload(consent: TrainingConsent): Boolean = consent.optedIn
}

object AltitudeBucket {
    fun of(altitudeFt: Int): String = when {
        altitudeFt < 1500 -> "0-1499"
        altitudeFt < 3000 -> "1500-2999"
        altitudeFt < 5000 -> "3000-4999"
        altitudeFt < 8000 -> "5000-7999"
        else -> "8000+"
    }
}

object RetryPolicy {
    fun backoffMs(attempt: Int): Long {
        val capped = attempt.coerceIn(0, 10)
        return min(6L * 60L * 60L * 1000L, 30_000L * (1L shl capped))
    }
}

object ExifStripper {
    fun stripJpeg(bytes: ByteArray): ByteArray {
        if (bytes.size < 4 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) return bytes
        val out = ArrayList<Byte>(bytes.size)
        out += 0xFF.toByte()
        out += 0xD8.toByte()
        var i = 2
        while (i + 3 < bytes.size) {
            if (bytes[i] != 0xFF.toByte()) break
            val marker = bytes[i + 1].toInt() and 0xFF
            if (marker == 0xDA) {
                while (i < bytes.size) out += bytes[i++]
                break
            }
            if (marker == 0xD9) {
                out += 0xFF.toByte()
                out += 0xD9.toByte()
                break
            }
            val len = ((bytes[i + 2].toInt() and 0xFF) shl 8) or (bytes[i + 3].toInt() and 0xFF)
            if (len < 2 || i + 2 + len > bytes.size) break
            val strip = marker == 0xE1 || marker == 0xE2 || marker == 0xED || marker == 0xFE
            if (!strip) {
                for (j in 0 until 2 + len) out += bytes[i + j]
            }
            i += 2 + len
        }
        return out.toByteArray()
    }

    fun containsExifOrXmp(bytes: ByteArray): Boolean {
        val text = bytes.toString(Charsets.ISO_8859_1)
        return text.contains("Exif") || text.contains("http://ns.adobe.com/xap") || text.contains("GPS")
    }
}

object WavAudio {
    fun writePcm16Mono(pcm: ShortArray, sampleRate: Int): ByteArray {
        val dataSize = pcm.size * 2
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray())
        buffer.putInt(36 + dataSize)
        buffer.put("WAVE".toByteArray())
        buffer.put("fmt ".toByteArray())
        buffer.putInt(16)
        buffer.putShort(1)
        buffer.putShort(1)
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * 2)
        buffer.putShort(2)
        buffer.putShort(16)
        buffer.put("data".toByteArray())
        buffer.putInt(dataSize)
        pcm.forEach { buffer.putShort(it) }
        return buffer.array()
    }

    fun trim(pcm: ShortArray, sampleRate: Int, startSec: Double, endSec: Double): ShortArray {
        val start = (startSec * sampleRate).toInt().coerceIn(0, pcm.size)
        val end = (endSec * sampleRate).toInt().coerceIn(start, pcm.size)
        return pcm.copyOfRange(start, end)
    }

    fun trimWav(wav: ByteArray, startSec: Double, endSec: Double): ByteArray {
        if (wav.size < 44) return wav
        val sampleRate = java.nio.ByteBuffer.wrap(wav, 24, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int
        val dataStart = 44
        val samples = (wav.size - dataStart) / 2
        val pcm = ShortArray(samples)
        val buffer = java.nio.ByteBuffer.wrap(wav, dataStart, samples * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (i in pcm.indices) pcm[i] = buffer.short
        return writePcm16Mono(trim(pcm, sampleRate, startSec, endSec), sampleRate)
    }
}

data class QueueItem(
    val id: String,
    val kind: String,
    val status: String,
    val createdAtMs: Long,
    val attempt: Int,
    val nextAttemptMs: Long,
    val metadataJson: String,
    val fileName: String,
    val remoteId: String? = null,
)

class TrainingQueue(
    private val root: File,
    private val consent: () -> TrainingConsent,
) {
    private val indexFile = File(root, "queue.tsv")

    init {
        root.mkdirs()
        File(root, "items").mkdirs()
    }

    @Synchronized
    fun enqueue(
        kind: String,
        payload: ByteArray,
        metadataJson: String,
        nowMs: Long = System.currentTimeMillis(),
    ): QueueItem? {
        if (!ConsentGate.canCollect(consent())) return null
        val id = UUID.randomUUID().toString()
        val fileName = if (kind == "image") "frame.jpg" else "clip.wav"
        val dir = itemDir(id).apply { mkdirs() }
        File(dir, fileName).writeBytes(payload)
        val status = if (consent().reviewBeforeUpload) "pending_review" else "queued"
        val item = QueueItem(id, kind, status, nowMs, 0, nowMs, metadataJson, fileName)
        writeAll(loadAll() + item)
        return item
    }

    @Synchronized
    fun list(): List<QueueItem> = loadAll()

    @Synchronized
    fun approve(id: String, metadataJson: String? = null, payload: ByteArray? = null): QueueItem? {
        if (!ConsentGate.canCollect(consent())) return null
        val items = loadAll().toMutableList()
        val index = items.indexOfFirst { it.id == id }
        if (index < 0) return null
        val current = items[index]
        if (payload != null) File(itemDir(id), current.fileName).writeBytes(payload)
        val updated = current.copy(
            status = "queued",
            metadataJson = metadataJson ?: current.metadataJson,
            nextAttemptMs = System.currentTimeMillis(),
        )
        items[index] = updated
        writeAll(items)
        return updated
    }

    @Synchronized
    fun discard(id: String) {
        writeAll(loadAll().filterNot { it.id == id })
        itemDir(id).deleteRecursively()
    }

    @Synchronized
    fun due(nowMs: Long = System.currentTimeMillis()): List<QueueItem> {
        if (!ConsentGate.canUpload(consent())) return emptyList()
        return loadAll().filter { it.status == "queued" || it.status == "failed" }
            .filter { it.nextAttemptMs <= nowMs }
    }

    @Synchronized
    fun markUploaded(id: String, remoteId: String) {
        update(id) { it.copy(status = "uploaded", remoteId = remoteId) }
    }

    @Synchronized
    fun markFailed(id: String, nowMs: Long = System.currentTimeMillis()) {
        update(id) {
            val attempt = it.attempt + 1
            it.copy(status = "failed", attempt = attempt, nextAttemptMs = nowMs + RetryPolicy.backoffMs(attempt))
        }
    }

    @Synchronized
    fun payload(id: String): ByteArray? {
        val item = loadAll().firstOrNull { it.id == id } ?: return null
        val file = File(itemDir(id), item.fileName)
        return if (file.exists()) file.readBytes() else null
    }

    @Synchronized
    fun clearAll() {
        loadAll().forEach { itemDir(it.id).deleteRecursively() }
        writeAll(emptyList())
    }

    private fun update(id: String, transform: (QueueItem) -> QueueItem) {
        writeAll(loadAll().map { if (it.id == id) transform(it) else it })
    }

    private fun itemDir(id: String) = File(File(root, "items"), id)

    private fun loadAll(): List<QueueItem> {
        if (!indexFile.exists()) return emptyList()
        return indexFile.readLines().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 8) null else QueueItem(
                id = p[0],
                kind = p[1],
                status = p[2],
                createdAtMs = p[3].toLong(),
                attempt = p[4].toInt(),
                nextAttemptMs = p[5].toLong(),
                metadataJson = p[6].replace("\\t", "\t").replace("\\n", "\n"),
                fileName = p[7],
                remoteId = p.getOrNull(8)?.ifBlank { null },
            )
        }
    }

    private fun writeAll(items: List<QueueItem>) {
        indexFile.writeText(
            items.joinToString("\n") { item ->
                listOf(
                    item.id,
                    item.kind,
                    item.status,
                    item.createdAtMs,
                    item.attempt,
                    item.nextAttemptMs,
                    item.metadataJson.replace("\n", "\\n").replace("\t", "\\t"),
                    item.fileName,
                    item.remoteId ?: "",
                ).joinToString("\t")
            },
        )
    }
}

object TrainingManifest {
    fun audioCsv(rows: List<Map<String, String>>): String {
        val header = "clip_id,install_id,duration_sec,estimated_rpm,stability_score,stability_label,user_label,tach_rpm,screw_type,jet,mods,altitude_bucket,file"
        return buildString {
            appendLine(header)
            rows.forEach { row ->
                appendLine(
                    listOf(
                        "clip_id", "install_id", "duration_sec", "estimated_rpm", "stability_score",
                        "stability_label", "user_label", "tach_rpm", "screw_type", "jet", "mods",
                        "altitude_bucket", "file",
                    ).joinToString(",") { csv(row[it].orEmpty()) },
                )
            }
        }
    }

    fun audioJson(rows: List<Map<String, String>>): String {
        return rows.joinToString(prefix = "[\n", postfix = "\n]", separator = ",\n") { row ->
            row.entries.joinToString(prefix = "  {", postfix = "}") { (k, v) ->
                "\"$k\":${json(v)}"
            }
        }
    }

    fun coco(
        images: List<CocoImage>,
    ): String {
        val categories = listOf("idle_speed", "mixture", "bowl")
        val anns = mutableListOf<String>()
        var annId = 1
        images.forEach { image ->
            image.keypoints.forEach { kp ->
                val cat = categories.indexOf(kp.name).let { if (it < 0) 1 else it + 1 }
                val x = kp.x * image.width
                val y = kp.y * image.height
                val box = 24.0
                anns += """{"id":$annId,"image_id":${image.id},"category_id":$cat,"bbox":[${x - box},${y - box},${box * 2},${box * 2}],"keypoints":[$x,$y,2],"num_keypoints":1,"iscrowd":0,"area":${box * box * 4}}"""
                annId++
            }
        }
        val imageJson = images.joinToString(",") {
            """{"id":${it.id},"file_name":"${it.fileName}","width":${it.width},"height":${it.height}}"""
        }
        val catJson = categories.mapIndexed { i, name ->
            """{"id":${i + 1},"name":"$name","keypoints":["center"],"skeleton":[]}"""
        }.joinToString(",")
        return """{"images":[$imageJson],"annotations":[${anns.joinToString(",")}],"categories":[$catJson]}"""
    }

    private fun csv(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return if (escaped.contains(',') || escaped.contains('"') || escaped.contains('\n')) "\"$escaped\"" else escaped
    }

    private fun json(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

data class CocoImage(
    val id: Int,
    val fileName: String,
    val width: Int,
    val height: Int,
    val keypoints: List<CocoKeypoint>,
)

data class CocoKeypoint(
    val name: String,
    val x: Double,
    val y: Double,
)
