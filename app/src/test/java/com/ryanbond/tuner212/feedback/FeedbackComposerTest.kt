package com.ryanbond.tuner212.feedback

import com.ryanbond.tuner212.data.CarbType
import com.ryanbond.tuner212.data.Reading
import com.ryanbond.tuner212.data.Session
import com.ryanbond.tuner212.data.TuneSettings
import com.ryanbond.tuner212.dsp.guide.CarbJetProfile
import com.ryanbond.tuner212.dsp.guide.JetScale
import com.ryanbond.tuner212.dsp.guide.MixtureScrewKind
import com.ryanbond.tuner212.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackComposerTest {
    @Test
    fun feedbackEmailIsASingleBuildConfigPlaceholder() {
        assertEquals("feedback@example.com", BuildConfig.FEEDBACK_EMAIL)
        assertTrue(BuildConfig.FEEDBACK_EMAIL.contains("@"))
    }

    @Test
    fun bodyIncludesDiagnosticsAndUserText() {
        val body = FeedbackComposer.body(
            happened = "RPM jumped to 3600 at idle",
            expected = "Stay near 1800",
            diagnostics = FeedbackDiagnostics(
                versionName = "1.0.0",
                versionCode = 1,
                deviceModel = "Pixel 8",
                androidVersion = "16",
                profileSummary = "Fuel screw; main #36",
                recentLogs = "12:00:00  App start",
                crashTrace = "java.lang.IllegalStateException: boom",
            ),
        )
        assertTrue(body.contains("RPM jumped to 3600 at idle"))
        assertTrue(body.contains("Stay near 1800"))
        assertTrue(body.contains("212 Tuner 1.0.0 (1)"))
        assertTrue(body.contains("Pixel 8"))
        assertTrue(body.contains("Android: 16"))
        assertTrue(body.contains("Fuel screw; main #36"))
        assertTrue(body.contains("IllegalStateException"))
        assertTrue(body.contains("App start"))
    }

    @Test
    fun profileSummaryIncludesScrewJetModsAndAltitude() {
        val summary = FeedbackComposer.profileSummary(
            TuneSettings(
                carbType = CarbType.ADJUSTABLE_PILOT,
                mixtureScrewKind = MixtureScrewKind.AIR,
                learnedClockwiseLeans = false,
                profileName = "Kart carb",
                jetProfile = CarbJetProfile(
                    mainJet = 36.0,
                    scale = JetScale.CLONE_NUMBER,
                    pilotJet = 35.0,
                    exhaustMod = true,
                    altitudeFt = 4200,
                ),
            ),
        )
        assertTrue(summary.contains("Kart carb"))
        assertTrue(summary.contains("AIR"))
        assertTrue(summary.contains("#36"))
        assertTrue(summary.contains("#35"))
        assertTrue(summary.contains("exhaust mod"))
        assertTrue(summary.contains("4200 ft"))
    }

    @Test
    fun sessionCsvEscapesCommasAndIncludesReadings() {
        val csv = FeedbackComposer.sessionCsv(
            Session(
                id = "s1",
                startedAtMs = 0L,
                title = "Listen",
                readings = listOf(
                    Reading(0L, 1800.0, 15.0, 88, "Steady", "Manual, snapshot"),
                ),
            ),
        )
        assertTrue(csv.startsWith("timestamp,rpm,stabilityScore,stabilityLabel,note"))
        assertTrue(csv.contains("1800.0"))
        assertTrue(csv.contains("\"Manual, snapshot\""))
    }

    @Test
    fun appLogKeepsRecentLinesOnly() {
        val log = AppLog(limit = 3)
        log.add("one")
        log.add("two")
        log.add("three")
        log.add("four")
        val snap = log.snapshot()
        assertFalse(snap.contains("one"))
        assertTrue(snap.contains("four"))
    }

    @Test
    fun appLogReloadsPersistedLines() {
        val file = java.io.File.createTempFile("app-log", ".txt")
        file.deleteOnExit()
        val first = AppLog(limit = 5, persistFile = file)
        first.add("before crash")
        val second = AppLog(limit = 5, persistFile = file)
        assertTrue(second.snapshot().contains("before crash"))
    }
}
