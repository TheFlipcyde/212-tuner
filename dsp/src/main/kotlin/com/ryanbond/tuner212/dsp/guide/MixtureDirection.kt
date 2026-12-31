package com.ryanbond.tuner212.dsp.guide

import kotlin.math.abs

enum class MixtureScrewKind {
    FUEL,
    AIR,
    UNKNOWN,
}

enum class ClockwiseMixtureEffect {
    LEANS,
    RICHENS,
    UNKNOWN,
}

data class IdleObservation(
    val meanRpm: Double,
    val stabilityScore: Int,
    val hunting: Boolean,
    val label: String,
)

data class DirectionTrial(
    /** Signed eighth-turns: +1 = 1/8 clockwise, -2 = 1/4 counterclockwise. */
    val clockwiseEighths: Int,
    val before: IdleObservation,
    val after: IdleObservation,
)

data class DirectionInference(
    val effect: ClockwiseMixtureEffect,
    val confident: Boolean,
    val needsOppositeTrial: Boolean,
    val reason: String,
)

/**
 * Infers whether a clockwise mixture-screw turn leans or richens the idle.
 * Fuel screws lean when turned in/clockwise; air screws richen. Unknown carbs
 * must be learned from a small trial turn and, if needed, one opposite turn.
 */
object MixtureDirection {
    fun declaredEffect(kind: MixtureScrewKind): ClockwiseMixtureEffect = when (kind) {
        MixtureScrewKind.FUEL -> ClockwiseMixtureEffect.LEANS
        MixtureScrewKind.AIR -> ClockwiseMixtureEffect.RICHENS
        MixtureScrewKind.UNKNOWN -> ClockwiseMixtureEffect.UNKNOWN
    }

    fun effectiveClockwiseLeans(
        kind: MixtureScrewKind,
        learnedClockwiseLeans: Boolean?,
    ): Boolean? = when {
        learnedClockwiseLeans != null -> learnedClockwiseLeans
        kind == MixtureScrewKind.FUEL -> true
        kind == MixtureScrewKind.AIR -> false
        else -> null
    }

    fun infer(trials: List<DirectionTrial>): DirectionInference {
        if (trials.isEmpty()) {
            return DirectionInference(
                effect = ClockwiseMixtureEffect.UNKNOWN,
                confident = false,
                needsOppositeTrial = true,
                reason = "No trial turn recorded yet.",
            )
        }

        val votes = trials.mapNotNull { voteFor(it) }
        if (votes.isEmpty()) {
            val needsOpposite = trials.size < 2
            return DirectionInference(
                effect = ClockwiseMixtureEffect.UNKNOWN,
                confident = false,
                needsOppositeTrial = needsOpposite,
                reason = if (needsOpposite) {
                    "The first turn did not change RPM or stability enough. Turn 1/8 the opposite way and settle again."
                } else {
                    "Both trial turns were ambiguous. Set Fuel or Air if you know the screw type, or try a slightly larger turn."
                },
            )
        }

        val leans = votes.count { it == ClockwiseMixtureEffect.LEANS }
        val richens = votes.count { it == ClockwiseMixtureEffect.RICHENS }
        return when {
            leans > 0 && richens > 0 -> DirectionInference(
                effect = ClockwiseMixtureEffect.UNKNOWN,
                confident = false,
                needsOppositeTrial = trials.size < 2,
                reason = "Trial turns disagreed. Repeat the opposite 1/8 turn after the idle settles.",
            )
            leans > 0 -> DirectionInference(
                effect = ClockwiseMixtureEffect.LEANS,
                confident = true,
                needsOppositeTrial = false,
                reason = "Clockwise moved the idle leaner (toward lean-best or into a lean hunt/stumble).",
            )
            else -> DirectionInference(
                effect = ClockwiseMixtureEffect.RICHENS,
                confident = true,
                needsOppositeTrial = false,
                reason = "Clockwise moved the idle richer (away from a lean hunt, or into a rich lope/four-stroke).",
            )
        }
    }

    /**
     * Positive = the turn leaned the mixture. Negative = the turn richened it.
     * Near zero = ambiguous.
     */
    fun leanDelta(trial: DirectionTrial): Double {
        val before = trial.before
        val after = trial.after
        var delta = 0.0
        val rpmDelta = after.meanRpm - before.meanRpm
        val scoreDelta = after.stabilityScore - before.stabilityScore

        if (scoreDelta >= 8 && looksRich(before)) delta += 0.8
        if (scoreDelta >= 8 && looksLean(before)) delta -= 0.8
        if (scoreDelta <= -8) delta -= 0.2

        if (looksRich(before) && rpmDelta >= 30.0) delta += 1.6
        if (looksLean(before) && rpmDelta >= 30.0) delta -= 1.6
        if (!looksLean(before) && !looksRich(before) && rpmDelta >= 50.0) delta += 0.5
        if (looksLean(before) && (rpmDelta <= -30.0 || after.hunting)) delta += 0.8
        if (looksRich(before) && rpmDelta <= -30.0) delta -= 0.8

        if (looksLean(after) && !looksLean(before)) delta += 1.6
        if (looksRich(after) && !looksRich(before)) delta -= 1.6
        if (after.hunting && !before.hunting) delta += 1.3
        if (!after.hunting && before.hunting && rpmDelta >= 20.0) delta -= 1.1
        if (looksRich(after) && rpmDelta <= -25.0) delta -= 1.0
        if (looksLean(after) && rpmDelta <= -25.0) delta += 1.0

        return delta
    }

    private fun voteFor(trial: DirectionTrial): ClockwiseMixtureEffect? {
        if (trial.clockwiseEighths == 0) return null
        val delta = leanDelta(trial)
        if (abs(delta) < 1.0) return null
        val turnLeaned = delta > 0
        val clockwise = trial.clockwiseEighths > 0
        val clockwiseLeans = turnLeaned == clockwise
        return if (clockwiseLeans) ClockwiseMixtureEffect.LEANS else ClockwiseMixtureEffect.RICHENS
    }

    fun looksLean(obs: IdleObservation): Boolean {
        val t = obs.label.lowercase()
        return obs.hunting || t.contains("hunt") || t.contains("lean") || t.contains("surge") || t.contains("stumble")
    }

    fun looksRich(obs: IdleObservation): Boolean {
        val t = obs.label.lowercase()
        return t.contains("rich") || t.contains("four") || t.contains("burble") || t.contains("lope") || t.contains("lazy")
    }
}
