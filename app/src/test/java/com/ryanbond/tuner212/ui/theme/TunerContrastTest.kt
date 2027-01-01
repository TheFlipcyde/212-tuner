package com.ryanbond.tuner212.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test

class TunerContrastTest {
    @Test
    fun textPairsMeetWcagAa() {
        val pairs = listOf(
            "dark text" to (TunerPalette.DarkText to TunerPalette.DarkBg),
            "dark muted" to (TunerPalette.DarkMuted to TunerPalette.DarkBg),
            "dark muted on surface" to (TunerPalette.DarkMuted to TunerPalette.DarkSurface),
            "dark amber" to (TunerPalette.DarkAmber to TunerPalette.DarkBg),
            "dark mint" to (TunerPalette.DarkMint to TunerPalette.DarkBg),
            "dark danger" to (TunerPalette.DarkDanger to TunerPalette.DarkBg),
            "dark on amber" to (TunerPalette.DarkOnAmber to TunerPalette.DarkAmber),
            "dark disabled" to (TunerPalette.DarkMuted to TunerPalette.DarkDisabledSurface),
            "light text" to (TunerPalette.LightText to TunerPalette.LightBg),
            "light muted" to (TunerPalette.LightMuted to TunerPalette.LightBg),
            "light muted on surface" to (TunerPalette.LightMuted to TunerPalette.LightSurface),
            "light amber" to (TunerPalette.LightAmber to TunerPalette.LightBg),
            "light mint" to (TunerPalette.LightMint to TunerPalette.LightBg),
            "light danger" to (TunerPalette.LightDanger to TunerPalette.LightBg),
            "light on amber" to (TunerPalette.LightOnAmber to TunerPalette.LightAmber),
            "light disabled" to (TunerPalette.LightMuted to TunerPalette.LightDisabledSurface),
            "overlay muted" to (TunerPalette.DarkMuted to 0xFF151C24.toInt()),
            "overlay amber" to (TunerPalette.DarkAmber to 0xFF151C24.toInt()),
            "overlay text" to (TunerPalette.DarkText to 0xFF151C24.toInt()),
            "overlay muted on bowl" to (TunerPalette.DarkMuted to 0xFF3A2208.toInt()),
            "light text on light surface" to (TunerPalette.LightText to TunerPalette.LightSurface),
            "dark text on dark surface" to (TunerPalette.DarkText to TunerPalette.DarkSurface),
            "dark chip" to (TunerPalette.DarkText to TunerPalette.DarkDisabledSurface),
            "light chip" to (TunerPalette.LightText to TunerPalette.LightDisabledSurface),
            "dark on danger" to (TunerPalette.DarkOnAmber to TunerPalette.DarkDanger),
            "light on danger" to (TunerPalette.LightOnAmber to TunerPalette.LightDanger),
        )
        for ((name, pair) in pairs) {
            val ratio = TunerPalette.contrastRatio(pair.first, pair.second)
            assertTrue("$name contrast $ratio", ratio >= 4.5)
        }
    }
}
