package com.ryanbond.tuner212.ui

/**
 * Operating points and acoustic cues drawn from factory specs for Predator 212 and clone engines
 * and published dyno sheets (stock governed ~3600 RPM ceiling; idle spec
 * 1800 RPM; peak power on a governed stock engine around 3200–3600 RPM).
 *
 * A healthy single-cylinder 4-stroke radiates one exhaust pulse every two
 * crank revolutions. At the factory idle that is about 15 Hz; at governed
 * WOT about 30 Hz. The stock muffler turns those pulses into a muffled,
 * evenly spaced putt-putt rather than an open-pipe bark.
 */
object HealthyAcoustics {
    const val FACTORY_IDLE_RPM = 1800
    const val FACTORY_IDLE_TOLERANCE = 150
    const val GOVERNED_WOT_RPM = 3600
    const val SOUND_DB_AT_22_FT = 104

    val liveHint =
        "Healthy stock 212: even pulse spacing, idle near 1800 RPM (about 15 firing pulses/sec), " +
            "governed WOT near 3600 RPM (about 30 pulses/sec). Hold the phone 30–50 cm from the muffler, out of the blast."

    val leanHint =
        "Lean: RPM hunts or surges, idle stumbles, engine may die when the choke comes off. A vacuum leak can sound the same."

    val richHint =
        "Rich: lazy or uneven idle, sputtering, black smoke, or four-stroking/burble where every other cycle is weak."

    val healthyHint =
        "A perfectly running stock engine holds a steady beat. Pulse loudness stays similar from cycle to cycle, " +
            "and RPM does not wander more than a few tens of RPM once warm."
}
