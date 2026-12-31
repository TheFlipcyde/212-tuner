package com.ryanbond.tuner212.data

import com.ryanbond.tuner212.dsp.EngineMode
import com.ryanbond.tuner212.dsp.guide.CarbJetProfile
import com.ryanbond.tuner212.dsp.guide.JetScale
import com.ryanbond.tuner212.dsp.guide.MixtureScrewKind

enum class CarbType {
    ADJUSTABLE_PILOT,
    NO_MIXTURE_SCREW,
    UNKNOWN,
}

enum class AppTab { LIVE, TUNE, CAMERA, LOG, SETUP }

data class TuneSettings(
    val engineMode: EngineMode = EngineMode.FOUR_STROKE,
    val minRpm: Float = 1200f,
    val maxRpm: Float = 4200f,
    val carbType: CarbType = CarbType.UNKNOWN,
    val demoMode: Boolean = false,
    val governedWotRpm: Float = 3600f,
    val mixtureScrewKind: MixtureScrewKind = MixtureScrewKind.UNKNOWN,
    val learnedClockwiseLeans: Boolean? = null,
    val jetProfile: CarbJetProfile = CarbJetProfile(),
    val profileName: String = "Default carb",
)

data class Reading(
    val timestampMs: Long,
    val rpm: Double?,
    val firingHz: Double?,
    val stabilityScore: Int,
    val stabilityLabel: String,
    val note: String,
)

data class JetChangeLog(
    val timestampMs: Long,
    val fromLabel: String,
    val toLabel: String,
    val rpmBefore: Double?,
    val stabilityBefore: Int,
    val rpmAfter: Double? = null,
    val stabilityAfter: Int? = null,
    val note: String = "",
)

data class TurnLog(
    val timestampMs: Long,
    val clockwiseEighths: Double,
    val source: String,
    val confidence: Float,
    val rpmBefore: Double?,
    val stabilityBefore: Int,
    val rpmAfter: Double? = null,
    val stabilityAfter: Int? = null,
)

data class Session(
    val id: String,
    val startedAtMs: Long,
    val title: String,
    val readings: List<Reading>,
    val jetChanges: List<JetChangeLog> = emptyList(),
    val turns: List<TurnLog> = emptyList(),
)

data class WizardSample(
    val turnsFromStart: Double,
    val meanRpm: Double,
    val stabilityScore: Int,
    val label: String,
)

enum class WizardStep {
    SAFETY,
    WARMUP,
    CARB_ID,
    DIRECTION_LEARN,
    IDLE_SPEED,
    MIXTURE_SWEEP,
    LEAN_BEST,
    RESET_IDLE,
    WOT_CHECK,
    JETTING,
    DONE,
}

enum class LearnPhase {
    IDLE,
    BASELINE,
    WAIT_CLOCKWISE,
    SETTLE_CLOCKWISE,
    WAIT_COUNTERCLOCKWISE,
    SETTLE_COUNTERCLOCKWISE,
    DONE,
}

fun TuneSettings.jetScaleLabel(): String = when (jetProfile.scale) {
    JetScale.MILLIMETER -> "mm"
    JetScale.CLONE_NUMBER -> "#36 clone"
    JetScale.HUNDREDTH_MM -> "#72"
}
