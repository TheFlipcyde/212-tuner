package com.ryanbond.tuner212.feedback

import com.ryanbond.tuner212.data.Session
import com.ryanbond.tuner212.data.TuneSettings
import com.ryanbond.tuner212.dsp.guide.JetAdvisor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FeedbackDiagnostics(
    val versionName: String,
    val versionCode: Int,
    val deviceModel: String,
    val androidVersion: String,
    val profileSummary: String,
    val recentLogs: String,
    val crashTrace: String?,
)

/**
 * Builds the user-visible email subject, body, and session CSV.
 * Nothing is uploaded; the caller hands this text to the user's email app.
 */
object FeedbackComposer {
    fun subject(kind: String, versionName: String): String =
        "212 Tuner $kind ($versionName)"

    fun body(
        happened: String,
        expected: String,
        diagnostics: FeedbackDiagnostics,
    ): String = buildString {
        appendLine("What happened:")
        appendLine(happened.ifBlank { "(not filled in)" })
        appendLine()
        appendLine("What I expected:")
        appendLine(expected.ifBlank { "(not filled in)" })
        appendLine()
        appendLine("--- diagnostics (please review before sending) ---")
        appendLine("App: 212 Tuner ${diagnostics.versionName} (${diagnostics.versionCode})")
        appendLine("Device: ${diagnostics.deviceModel}")
        appendLine("Android: ${diagnostics.androidVersion}")
        appendLine("Carb profile: ${diagnostics.profileSummary}")
        if (!diagnostics.crashTrace.isNullOrBlank()) {
            appendLine()
            appendLine("Last crash:")
            appendLine(diagnostics.crashTrace.trim())
        }
        if (diagnostics.recentLogs.isNotBlank()) {
            appendLine()
            appendLine("Recent app log:")
            appendLine(diagnostics.recentLogs.trim())
        }
    }

    fun profileSummary(settings: TuneSettings): String {
        val jet = settings.jetProfile
        val main = jet.mainJet?.let { JetAdvisor.formatSize(it, jet.scale) } ?: "unset"
        val pilot = jet.pilotJet?.let { JetAdvisor.formatSize(it, jet.scale) } ?: "unset"
        val mods = buildList {
            if (jet.airFilterRemoved) add("air filter removed")
            if (jet.exhaustMod) add("exhaust mod")
            if (jet.governorRemoved) add("governor removed")
        }.ifEmpty { listOf("none") }
        val direction = when (settings.learnedClockwiseLeans) {
            true -> "learned CW leans"
            false -> "learned CW richens"
            null -> "direction not learned"
        }
        return "${settings.profileName}; screw ${settings.mixtureScrewKind}; $direction; " +
            "main $main; pilot $pilot; scale ${jet.scale}; mods ${mods.joinToString()}; " +
            "altitude ${jet.altitudeFt} ft; carb ${settings.carbType}"
    }

    fun sessionCsv(session: Session?): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return buildString {
            appendLine("timestamp,rpm,stabilityScore,stabilityLabel,note")
            if (session == null) {
                appendLine(",,,,no session")
                return@buildString
            }
            session.readings.forEach { reading ->
                append(csv(fmt.format(Date(reading.timestampMs)))).append(',')
                append(reading.rpm?.let { "%.1f".format(Locale.US, it) } ?: "").append(',')
                append(reading.stabilityScore).append(',')
                append(csv(reading.stabilityLabel)).append(',')
                append(csv(reading.note)).append('\n')
            }
            session.jetChanges.forEach { change ->
                append(csv(fmt.format(Date(change.timestampMs)))).append(',')
                append(change.rpmBefore?.let { "%.1f".format(Locale.US, it) } ?: "").append(',')
                append(change.stabilityBefore).append(',')
                append(csv("jet")).append(',')
                append(csv("${change.fromLabel} -> ${change.toLabel} after ${change.rpmAfter ?: ""} / ${change.stabilityAfter ?: ""}"))
                append('\n')
            }
        }
    }

    private fun csv(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return if (escaped.contains(',') || escaped.contains('"') || escaped.contains('\n')) {
            "\"$escaped\""
        } else {
            escaped
        }
    }
}

class AppLog(
    private val limit: Int = 200,
    private val persistFile: java.io.File? = null,
) {
    private val lines = ArrayDeque<String>()

    init {
        persistFile?.takeIf { it.exists() }?.readLines()?.forEach { line ->
            if (line.isNotBlank()) lines.addLast(line)
        }
        while (lines.size > limit) lines.removeFirst()
    }

    @Synchronized
    fun add(message: String) {
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        lines.addLast("$stamp  $message")
        while (lines.size > limit) lines.removeFirst()
        persistFile?.writeText(lines.joinToString("\n"))
    }

    @Synchronized
    fun snapshot(): String = lines.joinToString("\n")
}
