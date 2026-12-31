package com.ryanbond.tuner212.dsp

data class RpmEstimate(
    val rpm: Double?,
    val firingHz: Double?,
    val confidence: Double,
    val signalRms: Double,
    val method: String,
    val locked: Boolean,
) {
    companion object {
        fun silent(rms: Double) = RpmEstimate(
            rpm = null,
            firingHz = null,
            confidence = 0.0,
            signalRms = rms,
            method = "silence",
            locked = false,
        )
    }
}
