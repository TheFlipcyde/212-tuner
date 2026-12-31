package com.ryanbond.tuner212.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Bg = Color(0xFF0B0F14)
val Surface = Color(0xFF151C24)
val Amber = Color(0xFFFFB020)
val Mint = Color(0xFF3DDC97)
val Danger = Color(0xFFFF5A5A)
val Muted = Color(0xFF9AA8B5)
val Text = Color(0xFFF4F7FA)

private val Scheme = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF1A1204),
    secondary = Mint,
    background = Bg,
    surface = Surface,
    onBackground = Text,
    onSurface = Text,
    error = Danger,
)

@Composable
fun TunerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Scheme,
        content = content,
    )
}
