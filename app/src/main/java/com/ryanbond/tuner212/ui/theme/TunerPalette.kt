package com.ryanbond.tuner212.ui.theme

/** Opaque sRGB palette. Contrast checks live in the unit test. */
object TunerPalette {
    const val DarkBg = 0xFF0B0F14.toInt()
    const val DarkSurface = 0xFF151C24.toInt()
    const val DarkText = 0xFFF4F7FA.toInt()
    const val DarkMuted = 0xFFC5D0DA.toInt()
    const val DarkAmber = 0xFFFFB020.toInt()
    const val DarkMint = 0xFF3DDC97.toInt()
    const val DarkDanger = 0xFFFF8A8A.toInt()
    const val DarkOnAmber = 0xFF1A1204.toInt()
    const val DarkDisabledSurface = 0xFF24303A.toInt()

    const val LightBg = 0xFFF6F3EE.toInt()
    const val LightSurface = 0xFFFFFFFF.toInt()
    const val LightText = 0xFF1B2128.toInt()
    const val LightMuted = 0xFF3E4C59.toInt()
    const val LightAmber = 0xFF8A4B00.toInt()
    const val LightMint = 0xFF0C6B45.toInt()
    const val LightDanger = 0xFFB42318.toInt()
    const val LightOnAmber = 0xFFFFFFFF.toInt()
    const val LightDisabledSurface = 0xFFE7E1D8.toInt()

    fun contrastRatio(foreground: Int, background: Int): Double {
        val lighter: Double
        val darker: Double
        val a = luminance(foreground)
        val b = luminance(background)
        if (a >= b) {
            lighter = a
            darker = b
        } else {
            lighter = b
            darker = a
        }
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val value = ((color shr shift) and 0xFF) / 255.0
            return if (value <= 0.04045) value / 12.92 else Math.pow((value + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
