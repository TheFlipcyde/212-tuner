package com.ryanbond.tuner212.feedback

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.ryanbond.tuner212.BuildConfig
import com.ryanbond.tuner212.data.Session
import com.ryanbond.tuner212.data.TuneSettings
import java.io.File

object FeedbackMailer {
    fun destinationEmail(): String = BuildConfig.FEEDBACK_EMAIL

    fun send(
        context: Context,
        kind: String,
        happened: String,
        expected: String,
        settings: TuneSettings,
        lastSession: Session?,
        crashTrace: String?,
        recentLogs: String,
        screenshot: Uri?,
    ): Boolean {
        val dir = File(context.cacheDir, "feedback").apply { mkdirs() }
        val csv = File(dir, "last-session.csv")
        csv.writeText(FeedbackComposer.sessionCsv(lastSession))
        val logFile = File(dir, "app-log.txt")
        logFile.writeText(recentLogs.ifBlank { "(no recent log lines)" })
        val crashFile = File(dir, "last-crash.txt")
        if (!crashTrace.isNullOrBlank()) {
            crashFile.writeText(crashTrace)
        } else if (crashFile.exists()) {
            crashFile.delete()
        }

        val authority = "${context.packageName}.fileprovider"
        val streams = ArrayList<Uri>()
        streams += FileProvider.getUriForFile(context, authority, csv)
        streams += FileProvider.getUriForFile(context, authority, logFile)
        if (crashFile.exists()) {
            streams += FileProvider.getUriForFile(context, authority, crashFile)
        }
        screenshot?.let { source ->
            val shot = File(dir, "screenshot.jpg")
            context.contentResolver.openInputStream(source)?.use { input ->
                shot.outputStream().use { output -> input.copyTo(output) }
            }
            if (shot.exists() && shot.length() > 0L) {
                streams += FileProvider.getUriForFile(context, authority, shot)
            }
        }

        val diagnostics = FeedbackDiagnostics(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            androidVersion = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            profileSummary = FeedbackComposer.profileSummary(settings),
            recentLogs = recentLogs,
            crashTrace = crashTrace,
        )
        val subject = FeedbackComposer.subject(kind, BuildConfig.VERSION_NAME)
        val body = FeedbackComposer.body(happened, expected, diagnostics)
        val email = destinationEmail()

        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, streams)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val mailto = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$email")
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, streams)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Send feedback").apply {
            putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(mailto))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }
}
