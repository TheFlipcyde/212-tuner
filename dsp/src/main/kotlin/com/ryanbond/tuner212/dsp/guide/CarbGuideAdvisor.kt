package com.ryanbond.tuner212.dsp.guide

import kotlin.math.abs
import kotlin.math.roundToInt

enum class GuideCarbKind {
    ADJUSTABLE,
    NO_MIXTURE,
    UNKNOWN,
}

enum class GuidePhase {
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
    LIVE,
}

enum class TurnDirection {
    CLOCKWISE,
    COUNTERCLOCKWISE,
    HOLD,
}

data class GuideSample(
    val turnsFromStart: Double,
    val meanRpm: Double,
    val stabilityScore: Int,
    val label: String,
)

data class GuideInputs(
    val carb: GuideCarbKind,
    val phase: GuidePhase,
    val rpm: Double?,
    val hunting: Boolean,
    val stabilityScore: Int,
    val stabilityLabel: String,
    val mixtureAtLimit: Boolean,
    val wizardTurns: Double = 0.0,
    val samples: List<GuideSample> = emptyList(),
    val targetIdleRpm: Double = 1800.0,
    val governedWotRpm: Double = 3600.0,
    val listening: Boolean = true,
    val clockwiseLeans: Boolean? = null,
    val jetProfile: CarbJetProfile = CarbJetProfile(),
)

data class ScrewAdvice(
    val landmark: CarbLandmark,
    val direction: TurnDirection,
    val eighthTurns: Int,
    val turnsLabel: String,
    val action: String,
    val active: Boolean,
)

data class BowlAdvice(
    val show: Boolean,
    val richer: Boolean?,
    val sizeStep: String,
    val headline: String,
    val detail: String,
    val safety: String,
    val jetSummary: String = "",
)

data class GuideAdvice(
    val idle: ScrewAdvice,
    val mixture: ScrewAdvice?,
    val bowl: BowlAdvice,
    val summary: String,
    val directionNote: String,
)

/**
 * Turns live RPM / stability and the wizard phase into screw moves the camera
 * overlay can draw. Idle-speed clockwise still raises RPM. Mixture direction
 * comes from the learned or declared Fuel/Air effect — never a hard-coded lean.
 */
object CarbGuideAdvisor {
    const val BOWL_HEADLINE = "Remove the bowl and change the main jet"

    const val BOWL_SAFETY =
        "Shut the fuel valve, drain the bowl into a container, and keep sparks and the hot muffler away. " +
            "Replace a torn bowl gasket, reopen the fuel, and check for leaks before restarting."

    fun advise(input: GuideInputs): GuideAdvice {
        val hasMixture = input.carb != GuideCarbKind.NO_MIXTURE
        val idle = idleAdvice(input)
        val mixture = if (hasMixture) mixtureAdvice(input) else null
        val bowl = bowlAdvice(input, hasMixture)
        val summary = summary(input, idle, mixture, bowl)
        return GuideAdvice(idle, mixture, bowl, summary, directionNote(input))
    }

    fun eighthsForRpmError(errorRpm: Double): Int {
        val a = abs(errorRpm)
        return when {
            a < 80.0 -> 1
            a < 160.0 -> 2
            a < 280.0 -> 3
            else -> 4
        }
    }

    fun turnsLabel(eighthTurns: Int): String = when (eighthTurns) {
        0 -> "hold"
        1 -> "1/8 turn"
        2 -> "1/4 turn"
        3 -> "3/8 turn"
        4 -> "1/2 turn"
        else -> "$eighthTurns/8 turn"
    }

    fun directionNote(input: GuideInputs): String {
        val learned = when (input.clockwiseLeans) {
            true -> "Learned/declared: clockwise leans the mixture."
            false -> "Learned/declared: clockwise richens the mixture."
            null -> "Mixture direction is unknown. Set Fuel/Air or run the 1/8-turn learn step before following mixture arrows."
        }
        return "Idle-speed clockwise raises RPM. $learned"
    }

    private fun idleAdvice(input: GuideInputs): ScrewAdvice {
        val rpm = input.rpm
        val huntingIdle = input.hunting && rpm != null && rpm < input.targetIdleRpm + 400.0
        if (!input.listening || rpm == null) {
            return hold(
                CarbLandmark.IDLE_SPEED,
                "Start listening so the guide can see idle RPM.",
                active = input.phase == GuidePhase.IDLE_SPEED || input.phase == GuidePhase.RESET_IDLE,
            )
        }
        if (huntingIdle && abs(rpm - input.targetIdleRpm) < 220.0) {
            return hold(
                CarbLandmark.IDLE_SPEED,
                "Idle is hunting. Leave the speed screw and correct mixture or jetting.",
                active = true,
            )
        }
        val error = input.targetIdleRpm - rpm
        val nearIdleBand = rpm <= input.targetIdleRpm + 500.0
        val idlePhase = input.phase == GuidePhase.IDLE_SPEED ||
            input.phase == GuidePhase.RESET_IDLE ||
            input.phase == GuidePhase.LIVE ||
            input.phase == GuidePhase.DONE
        if (!nearIdleBand && input.phase != GuidePhase.IDLE_SPEED && input.phase != GuidePhase.RESET_IDLE) {
            return hold(
                CarbLandmark.IDLE_SPEED,
                "Idle-speed screw is for the idle stop, not governed WOT.",
                active = false,
            )
        }
        if (abs(error) <= 50.0) {
            return hold(
                CarbLandmark.IDLE_SPEED,
                "Idle is in the ${input.targetIdleRpm.roundToInt()} RPM window.",
                active = idlePhase,
            )
        }
        val eighths = eighthsForRpmError(error)
        val direction = if (error > 0) TurnDirection.CLOCKWISE else TurnDirection.COUNTERCLOCKWISE
        val verb = if (direction == TurnDirection.CLOCKWISE) "clockwise (faster)" else "counterclockwise (slower)"
        return ScrewAdvice(
            landmark = CarbLandmark.IDLE_SPEED,
            direction = direction,
            eighthTurns = eighths,
            turnsLabel = turnsLabel(eighths),
            action = "Turn idle speed $verb ${turnsLabel(eighths)} toward ${input.targetIdleRpm.roundToInt()} RPM.",
            active = true,
        )
    }

    private fun mixtureAdvice(input: GuideInputs): ScrewAdvice {
        if (input.mixtureAtLimit) {
            return hold(
                CarbLandmark.MIXTURE,
                "Mixture screw is at its limit. Stop turning it and change jetting.",
                active = true,
            )
        }
        val clockwiseLeans = input.clockwiseLeans
        if (clockwiseLeans == null) {
            return hold(
                CarbLandmark.MIXTURE,
                "Learn whether clockwise leans or richens before turning the mixture screw. Use Fuel/Air if you already know.",
                active = true,
            )
        }
        val last = input.samples.lastOrNull()
        val richCue = isRich(input.stabilityLabel) || (last != null && isRich(last.label))
        val leanCue = input.hunting || isLean(input.stabilityLabel) || (last != null && isLean(last.label))
        val rpm = input.rpm
        val atWot = rpm != null && rpm >= input.governedWotRpm - 500.0
        val leaner = if (clockwiseLeans) TurnDirection.CLOCKWISE else TurnDirection.COUNTERCLOCKWISE
        val richer = if (clockwiseLeans) TurnDirection.COUNTERCLOCKWISE else TurnDirection.CLOCKWISE

        when (input.phase) {
            GuidePhase.DIRECTION_LEARN -> {
                return hold(
                    CarbLandmark.MIXTURE,
                    "Direction learn: turn 1/8 clockwise, wait for the idle to settle, then follow the prompt.",
                    active = true,
                )
            }
            GuidePhase.MIXTURE_SWEEP -> {
                if (leanCue) {
                    return turn(
                        CarbLandmark.MIXTURE,
                        richer,
                        1,
                        "Last step looked lean. Turn mixture ${dirWord(richer)} (richer) 1/8 turn, then record.",
                    )
                }
                if (richCue) {
                    return turn(
                        CarbLandmark.MIXTURE,
                        leaner,
                        1,
                        "Last step looked rich. Turn mixture ${dirWord(leaner)} (leaner) 1/8 turn, then record.",
                    )
                }
                return turn(
                    CarbLandmark.MIXTURE,
                    leaner,
                    1,
                    "Sweep: turn mixture ${dirWord(leaner)} (leaner) 1/8 turn, wait for RPM to settle, then record.",
                )
            }
            GuidePhase.LEAN_BEST -> {
                val eighths = if (input.samples.any { it.stabilityScore < 50 || isLean(it.label) }) 2 else 1
                return turn(
                    CarbLandmark.MIXTURE,
                    richer,
                    eighths,
                    "From lean-best, turn mixture ${dirWord(richer)} (richer) ${turnsLabel(eighths)} so idle is slightly rich of peak.",
                )
            }
            else -> Unit
        }

        if (atWot) {
            return hold(
                CarbLandmark.MIXTURE,
                "At governed WOT the idle mixture screw barely meters fuel. Use the main jet if it surges.",
                active = false,
            )
        }
        if (!input.listening || rpm == null) {
            return hold(
                CarbLandmark.MIXTURE,
                "Start listening, then trim the mixture screw in 1/8-turn steps.",
                active = input.phase == GuidePhase.MIXTURE_SWEEP || input.phase == GuidePhase.LEAN_BEST,
            )
        }
        if (leanCue && rpm < input.targetIdleRpm + 400.0) {
            return turn(
                CarbLandmark.MIXTURE,
                richer,
                1,
                "Idle looks lean (hunt / surge / stumble). Turn mixture ${dirWord(richer)} (richer) 1/8 turn.",
            )
        }
        if (richCue && rpm < input.targetIdleRpm + 400.0) {
            return turn(
                CarbLandmark.MIXTURE,
                leaner,
                1,
                "Idle looks rich (lazy / four-stroke / burble). Turn mixture ${dirWord(leaner)} (leaner) 1/8 turn.",
            )
        }
        return hold(
            CarbLandmark.MIXTURE,
            "Mixture looks close. Recheck after the engine heat-soaks.",
            active = input.phase == GuidePhase.LIVE || input.phase == GuidePhase.DONE,
        )
    }

    private fun bowlAdvice(input: GuideInputs, hasMixture: Boolean): BowlAdvice {
        val rpm = input.rpm
        val atWot = rpm != null && rpm >= input.governedWotRpm - 500.0
        val atIdle = rpm == null || rpm < input.targetIdleRpm + 400.0
        val leanCue = input.hunting || isLean(input.stabilityLabel)
        val richCue = isRich(input.stabilityLabel)
        val idleCircuitCanFix = hasMixture && !input.mixtureAtLimit && atIdle && !atWot && input.clockwiseLeans != null
        val wotNeedsJet = atWot && (leanCue || richCue || input.stabilityScore in 1..54)
        val noScrew = !hasMixture && (leanCue || richCue || input.phase == GuidePhase.JETTING || input.stabilityScore in 1..54)
        val atLimit = input.mixtureAtLimit && (leanCue || richCue || atWot || input.phase == GuidePhase.WOT_CHECK)
        val wizardJet = input.phase == GuidePhase.JETTING ||
            (input.phase == GuidePhase.WOT_CHECK && (leanCue || input.stabilityScore in 1..54))
        val show = !idleCircuitCanFix && (wotNeedsJet || noScrew || atLimit || wizardJet)

        if (!show) {
            return BowlAdvice(
                show = false,
                richer = null,
                sizeStep = "",
                headline = "",
                detail = "",
                safety = BOWL_SAFETY,
            )
        }

        val richer = when {
            richCue && !leanCue -> false
            else -> true
        }
        val severity = JetAdvisor.severityFrom(input.stabilityScore, input.hunting, atWot)
        val rec = JetAdvisor.recommend(
            profile = input.jetProfile,
            richer = richer,
            severity = severity,
            idleCircuit = !hasMixture || input.mixtureAtLimit || atIdle,
        )
        val reason = when {
            !hasMixture -> "This carb has no usable mixture screw, so the idle and main circuits are fixed jets."
            input.mixtureAtLimit -> "The mixture screw is already at its stop, so the idle circuit cannot correct this."
            atWot && leanCue -> "Governed WOT is hunting or surging. The idle circuit cannot fix a lean main jet at wide-open throttle."
            atWot && richCue -> "Governed WOT looks rich or bogged. The main jet, not the idle screw, meters fuel here."
            input.phase == GuidePhase.JETTING -> "The wizard is on jetting because this carb has a fixed main jet or no mixture screw."
            else -> "Idle-circuit adjustment will not finish this tune."
        }
        val detail = buildString {
            append(reason)
            append(' ')
            append(rec.detail)
            if (rec.pilotNote.isNotBlank()) {
                append(' ')
                append(rec.pilotNote)
            }
        }
        return BowlAdvice(
            show = true,
            richer = richer,
            sizeStep = rec.summary,
            headline = BOWL_HEADLINE,
            detail = detail,
            safety = BOWL_SAFETY,
            jetSummary = rec.summary,
        )
    }

    private fun summary(
        input: GuideInputs,
        idle: ScrewAdvice,
        mixture: ScrewAdvice?,
        bowl: BowlAdvice,
    ): String {
        if (bowl.show) return "${bowl.headline}: ${bowl.jetSummary.ifBlank { bowl.detail }}"
        if (mixture?.active == true && mixture.direction != TurnDirection.HOLD) return mixture.action
        if (idle.active && idle.direction != TurnDirection.HOLD) return idle.action
        if (mixture?.active == true) return mixture.action
        if (input.rpm == null) return "Mark the screws, start listening, and follow the arrows."
        return "Hold current settings and watch RPM and stability."
    }

    private fun turn(
        landmark: CarbLandmark,
        direction: TurnDirection,
        eighths: Int,
        action: String,
    ) = ScrewAdvice(
        landmark = landmark,
        direction = direction,
        eighthTurns = eighths,
        turnsLabel = turnsLabel(eighths),
        action = action,
        active = true,
    )

    private fun hold(landmark: CarbLandmark, action: String, active: Boolean) = ScrewAdvice(
        landmark = landmark,
        direction = TurnDirection.HOLD,
        eighthTurns = 0,
        turnsLabel = turnsLabel(0),
        action = action,
        active = active,
    )

    private fun dirWord(direction: TurnDirection) = when (direction) {
        TurnDirection.CLOCKWISE -> "clockwise"
        TurnDirection.COUNTERCLOCKWISE -> "counterclockwise"
        TurnDirection.HOLD -> "hold"
    }

    private fun isLean(label: String): Boolean {
        val t = label.lowercase()
        return t.contains("hunt") || t.contains("lean") || t.contains("surge") || t.contains("stumble")
    }

    private fun isRich(label: String): Boolean {
        val t = label.lowercase()
        return t.contains("rich") || t.contains("four") || t.contains("burble") || t.contains("lope") || t.contains("lazy")
    }
}
