package com.ryanbond.tuner212.dsp.guide

import kotlin.math.abs
import kotlin.math.roundToInt

enum class JetScale {
    MILLIMETER,
    CLONE_NUMBER,
    HUNDREDTH_MM,
}

enum class JetSeverity {
    MILD,
    MODERATE,
    SEVERE,
}

data class CarbJetProfile(
    val mainJet: Double? = null,
    val scale: JetScale = JetScale.CLONE_NUMBER,
    val pilotJet: Double? = null,
    val airFilterRemoved: Boolean = false,
    val exhaustMod: Boolean = false,
    val governorRemoved: Boolean = false,
    val altitudeFt: Int = 0,
)

data class JetRecommendation(
    val richer: Boolean,
    val currentLabel: String,
    val targetLowLabel: String,
    val targetHighLabel: String,
    val stepsLow: Int,
    val stepsHigh: Int,
    val summary: String,
    val detail: String,
    val pilotNote: String,
)

object JetAdvisor {
    fun formatSize(value: Double, scale: JetScale): String = when (scale) {
        JetScale.MILLIMETER -> String.format(java.util.Locale.US, "%.2f mm", value)
        JetScale.CLONE_NUMBER -> "#${trimNumber(value)}"
        JetScale.HUNDREDTH_MM -> "#${trimNumber(value)}"
    }

    fun stepSize(scale: JetScale): Double = when (scale) {
        JetScale.MILLIMETER -> 0.05
        JetScale.CLONE_NUMBER -> 2.0
        JetScale.HUNDREDTH_MM -> 2.0
    }

    fun parseSize(raw: String, scale: JetScale): Double? {
        val cleaned = raw.trim().removePrefix("#").replace("mm", "", ignoreCase = true).trim()
        if (cleaned.isEmpty()) return null
        val value = cleaned.toDoubleOrNull() ?: return null
        if (value <= 0.0) return null
        return when (scale) {
            JetScale.MILLIMETER -> value
            JetScale.CLONE_NUMBER, JetScale.HUNDREDTH_MM -> value
        }
    }

    fun recommend(
        profile: CarbJetProfile,
        richer: Boolean,
        severity: JetSeverity,
        idleCircuit: Boolean = false,
    ): JetRecommendation {
        val current = profile.mainJet
        val steps = stepCount(profile, richer, severity)
        val stepsHigh = (steps + if (severity == JetSeverity.MILD) 0 else 1).coerceAtMost(4)
        val stepsLow = steps.coerceAtLeast(1)

        val currentLabel = current?.let { formatSize(it, profile.scale) } ?: "unknown size"
        val targetLow = current?.let { shifted(it, profile.scale, richer, stepsLow) }
        val targetHigh = current?.let { shifted(it, profile.scale, richer, stepsHigh) }
        val targetLowLabel = targetLow?.let { formatSize(it, profile.scale) } ?: genericTarget(richer, stepsLow)
        val targetHighLabel = targetHigh?.let { formatSize(it, profile.scale) } ?: genericTarget(richer, stepsHigh)

        val range = if (targetLowLabel == targetHighLabel) targetLowLabel else "$targetLowLabel–$targetHighLabel"
        val summary = if (current != null) {
            "go from $currentLabel to $range"
        } else {
            "change the main jet $range (${if (richer) "richer" else "leaner"})"
        }
        val mods = buildList {
            if (profile.airFilterRemoved) add("air filter removed")
            if (profile.exhaustMod) add("exhaust mod")
            if (profile.governorRemoved) add("governor removed")
            if (profile.altitudeFt >= 3000) add("${profile.altitudeFt} ft altitude")
        }
        val scaleNote = when {
            richer && mods.isNotEmpty() ->
                "Target is scaled up because ${mods.joinToString(", ")} usually needs more fuel."
            !richer && profile.altitudeFt >= 3000 ->
                "High altitude already leans the mixture, so the leaner step stays conservative."
            else ->
                "Step size follows symptom severity" + if (mods.isEmpty()) "." else " and the entered mods/altitude."
        }
        val detail = if (richer) {
            "Fit a richer main jet: $summary. $scaleNote"
        } else {
            "Fit a leaner main jet: $summary. $scaleNote"
        }
        val pilotNote = pilotAdvice(profile, richer, idleCircuit)
        return JetRecommendation(
            richer = richer,
            currentLabel = currentLabel,
            targetLowLabel = targetLowLabel,
            targetHighLabel = targetHighLabel,
            stepsLow = stepsLow,
            stepsHigh = stepsHigh,
            summary = summary,
            detail = detail,
            pilotNote = pilotNote,
        )
    }

    fun severityFrom(stabilityScore: Int, hunting: Boolean, atWot: Boolean): JetSeverity = when {
        stabilityScore in 1..39 || (hunting && atWot && stabilityScore < 50) -> JetSeverity.SEVERE
        hunting || stabilityScore in 40..54 -> JetSeverity.MODERATE
        else -> JetSeverity.MILD
    }

    private fun stepCount(profile: CarbJetProfile, richer: Boolean, severity: JetSeverity): Int {
        var steps = when (severity) {
            JetSeverity.MILD -> 1
            JetSeverity.MODERATE -> 1
            JetSeverity.SEVERE -> 2
        }
        val fuelDemandMods = profile.airFilterRemoved || profile.exhaustMod || profile.governorRemoved
        if (richer && fuelDemandMods) steps += 1
        if (richer && profile.altitudeFt >= 6000) steps += 2
        else if (richer && profile.altitudeFt >= 3000) steps += 1
        if (!richer && profile.altitudeFt >= 3000) steps = (steps - 1).coerceAtLeast(1)
        if (!richer && fuelDemandMods) steps = (steps - 1).coerceAtLeast(1)
        return steps.coerceIn(1, 3)
    }

    private fun shifted(current: Double, scale: JetScale, richer: Boolean, steps: Int): Double {
        val delta = stepSize(scale) * steps * if (richer) 1 else -1
        val next = (current + delta).coerceAtLeast(stepSize(scale))
        return when (scale) {
            JetScale.MILLIMETER -> (next * 100.0).roundToInt() / 100.0
            JetScale.CLONE_NUMBER, JetScale.HUNDREDTH_MM -> next.roundToInt().toDouble()
        }
    }

    private fun genericTarget(richer: Boolean, steps: Int): String {
        val n = if (steps == 1) "one size" else "$steps sizes"
        return if (richer) "$n richer" else "$n leaner"
    }

    private fun pilotAdvice(profile: CarbJetProfile, richer: Boolean, idleCircuit: Boolean): String {
        val pilot = profile.pilotJet ?: return ""
        if (!idleCircuit) return "Pilot jet entered: ${formatSize(pilot, profile.scale)}. Main-jet changes mostly affect WOT."
        val next = shifted(pilot, profile.scale, richer, 1)
        val verb = if (richer) "richer" else "leaner"
        return "Idle circuit: try a $verb pilot jet, ${formatSize(pilot, profile.scale)} → ${formatSize(next, profile.scale)}."
    }

    private fun trimNumber(value: Double): String {
        return if (abs(value - value.roundToInt()) < 0.001) value.roundToInt().toString() else value.toString()
    }
}
