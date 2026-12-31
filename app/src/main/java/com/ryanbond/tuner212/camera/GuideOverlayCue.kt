package com.ryanbond.tuner212.camera

import com.ryanbond.tuner212.dsp.guide.CarbLandmark
import com.ryanbond.tuner212.dsp.guide.GuideAdvice
import com.ryanbond.tuner212.dsp.guide.MixtureScrewKind
import com.ryanbond.tuner212.dsp.guide.ScrewAdvice
import com.ryanbond.tuner212.dsp.guide.TurnDirection

/**
 * What the camera overlay should emphasize. Mixture turn direction comes from
 * [GuideAdvice], which already applies the learned or declared direction,
 * including a backwards air or fuel screw.
 */
data class GuideOverlayCue(
    val target: CarbLandmark?,
    val direction: TurnDirection,
    val eighthTurns: Int,
    val amountLabel: String,
    val screwLabel: String,
    val bowlChange: Boolean,
) {
    val needsTurn: Boolean
        get() = target != null && direction != TurnDirection.HOLD && eighthTurns > 0
}

fun guideScrewLabel(kind: CarbLandmark, mixtureKind: MixtureScrewKind): String = when (kind) {
    CarbLandmark.IDLE_SPEED -> "Idle stop"
    CarbLandmark.MIXTURE -> when (mixtureKind) {
        MixtureScrewKind.FUEL -> "Fuel"
        MixtureScrewKind.AIR -> "Air"
        MixtureScrewKind.UNKNOWN -> "Mixture"
    }
    CarbLandmark.BOWL -> "Bowl"
}

fun shortTurnAmount(eighthTurns: Int): String = when (eighthTurns) {
    1 -> "1/8"
    2 -> "1/4"
    3 -> "3/8"
    4 -> "1/2"
    else -> if (eighthTurns <= 0) "" else "$eighthTurns/8"
}

/**
 * One target at a time. A jet callout wins, then a mixture turn, then idle.
 * Targets that are only holding are not treated as the active adjustment.
 */
fun guideOverlayCue(
    advice: GuideAdvice,
    mixtureKind: MixtureScrewKind,
): GuideOverlayCue {
    if (advice.bowl.show) {
        return GuideOverlayCue(
            target = CarbLandmark.BOWL,
            direction = TurnDirection.HOLD,
            eighthTurns = 0,
            amountLabel = "",
            screwLabel = guideScrewLabel(CarbLandmark.BOWL, mixtureKind),
            bowlChange = true,
        )
    }
    val mixture = advice.mixture
    if (mixture != null && mixture.active && mixture.direction != TurnDirection.HOLD && mixture.eighthTurns > 0) {
        return turnCue(mixture, mixtureKind)
    }
    val idle = advice.idle
    if (idle.active && idle.direction != TurnDirection.HOLD && idle.eighthTurns > 0) {
        return turnCue(idle, mixtureKind)
    }
    return GuideOverlayCue(
        target = null,
        direction = TurnDirection.HOLD,
        eighthTurns = 0,
        amountLabel = "",
        screwLabel = "",
        bowlChange = false,
    )
}

fun markIsDimmed(kind: CarbLandmark, cue: GuideOverlayCue): Boolean {
    val target = cue.target ?: return false
    return kind != target
}

private fun turnCue(screw: ScrewAdvice, mixtureKind: MixtureScrewKind) = GuideOverlayCue(
    target = screw.landmark,
    direction = screw.direction,
    eighthTurns = screw.eighthTurns,
    amountLabel = shortTurnAmount(screw.eighthTurns),
    screwLabel = guideScrewLabel(screw.landmark, mixtureKind),
    bowlChange = false,
)
