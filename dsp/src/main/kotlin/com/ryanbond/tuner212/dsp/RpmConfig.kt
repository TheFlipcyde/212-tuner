package com.ryanbond.tuner212.dsp

data class RpmConfig(
    val engineMode: EngineMode = EngineMode.FOUR_STROKE,
    val minRpm: Double = 1200.0,
    val maxRpm: Double = 4500.0,
    val yinThreshold: Double = 0.18,
) {
    init {
        require(minRpm > 0.0 && maxRpm > minRpm) { "RPM range must be positive and ordered" }
    }

    val minFiringHz: Double get() = engineMode.hzFromRpm(minRpm)
    val maxFiringHz: Double get() = engineMode.hzFromRpm(maxRpm)

    companion object {
        fun stock212(): RpmConfig = RpmConfig(
            engineMode = EngineMode.FOUR_STROKE,
            minRpm = 1200.0,
            maxRpm = 4200.0,
        )

        fun modified212(): RpmConfig = RpmConfig(
            engineMode = EngineMode.FOUR_STROKE,
            minRpm = 1200.0,
            maxRpm = 7000.0,
        )
    }
}
