package com.ryanbond.tuner212.dsp

/**
 * Crank revolutions per combustion event.
 *
 * A 4-stroke fires once every two revolutions, so RPM = firingHz * 120.
 * A 2-stroke fires once per revolution, so RPM = firingHz * 60.
 */
enum class EngineMode(val revolutionsPerFire: Int) {
    FOUR_STROKE(2),
    TWO_STROKE(1);

    val rpmPerHz: Double get() = 60.0 * revolutionsPerFire

    fun rpmFromHz(hz: Double): Double = hz * rpmPerHz

    fun hzFromRpm(rpm: Double): Double = rpm / rpmPerHz
}
