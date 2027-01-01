package com.ryanbond.tuner212.training

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.ryanbond.tuner212.BuildConfig
import com.ryanbond.tuner212.dsp.guide.JetAdvisor
import com.ryanbond.tuner212.dsp.training.AltitudeBucket
import com.ryanbond.tuner212.dsp.training.ConsentGate
import com.ryanbond.tuner212.dsp.training.ExifStripper
import com.ryanbond.tuner212.dsp.training.QueueItem
import com.ryanbond.tuner212.dsp.training.TrainingConsent
import com.ryanbond.tuner212.dsp.training.TrainingQueue
import com.ryanbond.tuner212.dsp.training.WavAudio
import com.ryanbond.tuner212.data.TuneSettings
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.TimeUnit

class TrainingStore(context: Context) {
    private val prefs = context.getSharedPreferences("tuner212_training", Context.MODE_PRIVATE)

    fun load(): TrainingConsent = TrainingConsent(
        optedIn = prefs.getBoolean("optedIn", false),
        reviewBeforeUpload = prefs.getBoolean("reviewBeforeUpload", false),
        allowCellular = prefs.getBoolean("allowCellular", false),
        closedTestPromptShown = prefs.getBoolean("closedTestPromptShown", false),
    )

    fun save(consent: TrainingConsent) {
        prefs.edit()
            .putBoolean("optedIn", consent.optedIn)
            .putBoolean("reviewBeforeUpload", consent.reviewBeforeUpload)
            .putBoolean("allowCellular", consent.allowCellular)
            .putBoolean("closedTestPromptShown", consent.closedTestPromptShown)
            .apply()
    }

    fun installId(): String {
        val existing = prefs.getString("installId", null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        prefs.edit().putString("installId", created).apply()
        return created
    }

    fun installSecret(): String {
        val existing = prefs.getString("installSecret", null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        prefs.edit().putString("installSecret", created).apply()
        return created
    }
}

class TrainingService(private val context: Context) {
    private val store = TrainingStore(context)
    private val queue = TrainingQueue(File(context.filesDir, "training"), consent = { store.load() })

    fun consent(): TrainingConsent = store.load()

    fun setConsent(consent: TrainingConsent) {
        store.save(consent)
        schedule()
    }

    fun markClosedTestPromptShown() {
        store.save(store.load().copy(closedTestPromptShown = true))
    }

    fun items(): List<QueueItem> = queue.list()

    fun offerAudio(
        pcm: ShortArray,
        sampleRate: Int,
        settings: TuneSettings,
        estimatedRpm: Double?,
        stabilityScore: Int,
        stabilityLabel: String,
        userLabel: String,
        tachRpm: String = "",
        turnNote: String = "",
    ): QueueItem? {
        if (!ConsentGate.canCollect(store.load())) return null
        if (pcm.size < sampleRate * 2) return null
        if (queue.list().count { it.status == "pending_review" || it.status == "queued" } >= 24) return null
        val wav = WavAudio.writePcm16Mono(pcm, sampleRate)
        return queue.enqueue(
            kind = "audio",
            payload = wav,
            metadataJson = profileJson(settings).apply {
                put("kind", "audio")
                put("durationSec", pcm.size.toDouble() / sampleRate)
                put("sampleRate", sampleRate)
                put("estimatedRpm", estimatedRpm ?: JSONObject.NULL)
                put("stabilityScore", stabilityScore)
                put("stabilityLabel", stabilityLabel)
                put("userLabel", userLabel)
                put("tachRpm", tachRpm)
                put("turnNote", turnNote)
                put("installId", store.installId())
            }.toString(),
        )
    }

    fun offerImage(
        jpeg: ByteArray,
        width: Int,
        height: Int,
        settings: TuneSettings,
        marks: List<Triple<String, Float, Float>>,
    ): QueueItem? {
        if (!ConsentGate.canCollect(store.load())) return null
        if (queue.list().count { it.status != "uploaded" } >= 24) return null
        val clean = ExifStripper.stripJpeg(jpeg)
        val marksJson = org.json.JSONArray()
        marks.forEach { (name, x, y) ->
            marksJson.put(JSONObject().put("name", name).put("x", x.toDouble()).put("y", y.toDouble()))
        }
        return queue.enqueue(
            kind = "image",
            payload = clean,
            metadataJson = profileJson(settings).apply {
                put("kind", "image")
                put("width", width)
                put("height", height)
                put("marks", marksJson)
                put("installId", store.installId())
            }.toString(),
        )
    }

    fun approve(id: String, metadataJson: String? = null, payload: ByteArray? = null): QueueItem? {
        val item = queue.approve(id, metadataJson, payload)
        if (item != null) schedule()
        return item
    }

    fun discard(id: String) = queue.discard(id)

    fun payload(id: String): ByteArray? = queue.payload(id)

    fun deleteAllLocal() = queue.clearAll()

    fun uploadDue(): UploadPass {
        val consent = store.load()
        if (!ConsentGate.canUpload(consent)) return UploadPass(uploaded = 0, retry = false)
        if (!networkAllowed(consent.allowCellular)) return UploadPass(uploaded = 0, retry = true)
        val base = BuildConfig.TRAINING_API_BASE_URL.trim().trimEnd('/')
        if (base.isEmpty()) return UploadPass(uploaded = 0, retry = true)
        var uploaded = 0
        var retry = false
        queue.due().forEach { item ->
            val bytes = queue.payload(item.id)
            if (bytes == null) {
                queue.discard(item.id)
                return@forEach
            }
            val result = TrainingUploader.upload(
                baseUrl = base,
                installId = store.installId(),
                installSecret = store.installSecret(),
                item = item,
                payload = bytes,
            )
            if (result.ok && result.remoteId != null) {
                queue.markUploaded(item.id, result.remoteId)
                uploaded++
            } else {
                queue.markFailed(item.id)
                retry = true
            }
        }
        return UploadPass(uploaded, retry)
    }

    fun requestServerDelete(): Boolean {
        val base = BuildConfig.TRAINING_API_BASE_URL.trim().trimEnd('/')
        deleteAllLocal()
        if (base.isEmpty()) return true
        return TrainingUploader.deleteInstall(base, store.installId(), store.installSecret())
    }

    fun schedule() {
        val consent = store.load()
        val work = WorkManager.getInstance(context)
        if (!consent.optedIn) {
            work.cancelUniqueWork(WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (consent.allowCellular) NetworkType.CONNECTED else NetworkType.UNMETERED)
            .build()
        val request = PeriodicWorkRequestBuilder<TrainingUploadWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    private fun networkAllowed(allowCellular: Boolean): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
        val wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        return wifi || allowCellular
    }

    private fun profileJson(settings: TuneSettings): JSONObject {
        val jet = settings.jetProfile
        val main = jet.mainJet?.let { JetAdvisor.formatSize(it, jet.scale) } ?: ""
        val mods = buildList {
            if (jet.airFilterRemoved) add("air-filter-removed")
            if (jet.exhaustMod) add("exhaust")
            if (jet.governorRemoved) add("governor-removed")
        }.joinToString("|")
        return JSONObject()
            .put("screwType", settings.mixtureScrewKind.name)
            .put("carbType", settings.carbType.name)
            .put("jet", main)
            .put("jetScale", jet.scale.name)
            .put("mods", mods)
            .put("altitudeBucket", AltitudeBucket.of(jet.altitudeFt))
            .put("appVersion", BuildConfig.VERSION_NAME)
    }

    companion object {
        const val WORK_NAME = "tuner212-training-upload"
    }
}

data class UploadPass(val uploaded: Int, val retry: Boolean)

object TrainingUploader {
    fun upload(
        baseUrl: String,
        installId: String,
        installSecret: String,
        item: QueueItem,
        payload: ByteArray,
    ): UploadResult {
        return try {
            val slotBody = JSONObject()
                .put("kind", item.kind)
                .put("bytes", payload.size)
                .put("clientId", item.id)
                .put("metadata", JSONObject(item.metadataJson))
            val slot = request("POST", "$baseUrl/v1/slots", installId, installSecret, slotBody.toString().toByteArray(), "application/json")
            if (slot.code !in 200..299) return UploadResult(false, null)
            val slotJson = JSONObject(slot.body)
            val slotId = slotJson.getString("slotId")
            val file = request(
                "PUT",
                "$baseUrl/v1/slots/$slotId",
                installId,
                installSecret,
                payload,
                if (item.kind == "image") "image/jpeg" else "audio/wav",
            )
            if (file.code !in 200..299) return UploadResult(false, null)
            UploadResult(true, JSONObject(file.body).optString("remoteId", slotId))
        } catch (_: Exception) {
            UploadResult(false, null)
        }
    }

    fun deleteInstall(baseUrl: String, installId: String, installSecret: String): Boolean {
        return try {
            val response = request("DELETE", "$baseUrl/v1/installs/$installId", installId, installSecret, ByteArray(0), "application/json")
            response.code in 200..299
        } catch (_: Exception) {
            false
        }
    }

    private fun request(
        method: String,
        url: String,
        installId: String,
        installSecret: String,
        body: ByteArray,
        contentType: String,
    ): HttpResult {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("X-Install-Id", installId)
            setRequestProperty("X-Install-Secret", installSecret)
            setRequestProperty("Content-Type", contentType)
            doInput = true
            if (method != "GET" && method != "DELETE") {
                doOutput = true
                outputStream.use { it.write(body) }
            }
        }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        connection.disconnect()
        return HttpResult(code, text)
    }
}

data class UploadResult(val ok: Boolean, val remoteId: String?)

private data class HttpResult(val code: Int, val body: String)
