package com.ryanbond.tuner212.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** Camera preview chrome stays dark, so these do not follow the light theme. */
val OverlayAmber = Color(TunerPalette.DarkAmber)
val OverlayMint = Color(TunerPalette.DarkMint)
val OverlayDanger = Color(TunerPalette.DarkDanger)
val OverlayMuted = Color(TunerPalette.DarkMuted)

val Bg: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.background

val Surface: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.surface

val Amber: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.primary

val Mint: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.secondary

val Danger: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.error

val Muted: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.onSurfaceVariant

val Text: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.onSurface

private val DarkScheme = darkColorScheme(
    primary = Color(TunerPalette.DarkAmber),
    onPrimary = Color(TunerPalette.DarkOnAmber),
    secondary = Color(TunerPalette.DarkMint),
    onSecondary = Color(TunerPalette.DarkOnAmber),
    background = Color(TunerPalette.DarkBg),
    onBackground = Color(TunerPalette.DarkText),
    surface = Color(TunerPalette.DarkSurface),
    onSurface = Color(TunerPalette.DarkText),
    surfaceVariant = Color(TunerPalette.DarkDisabledSurface),
    onSurfaceVariant = Color(TunerPalette.DarkMuted),
    primaryContainer = Color(TunerPalette.DarkDisabledSurface),
    onPrimaryContainer = Color(TunerPalette.DarkText),
    secondaryContainer = Color(TunerPalette.DarkDisabledSurface),
    onSecondaryContainer = Color(TunerPalette.DarkText),
    error = Color(TunerPalette.DarkDanger),
    onError = Color(TunerPalette.DarkOnAmber),
    outline = Color(TunerPalette.DarkMuted),
)

private val LightScheme = lightColorScheme(
    primary = Color(TunerPalette.LightAmber),
    onPrimary = Color(TunerPalette.LightOnAmber),
    secondary = Color(TunerPalette.LightMint),
    onSecondary = Color(TunerPalette.LightOnAmber),
    background = Color(TunerPalette.LightBg),
    onBackground = Color(TunerPalette.LightText),
    surface = Color(TunerPalette.LightSurface),
    onSurface = Color(TunerPalette.LightText),
    surfaceVariant = Color(TunerPalette.LightDisabledSurface),
    onSurfaceVariant = Color(TunerPalette.LightMuted),
    primaryContainer = Color(TunerPalette.LightDisabledSurface),
    onPrimaryContainer = Color(TunerPalette.LightText),
    secondaryContainer = Color(TunerPalette.LightDisabledSurface),
    onSecondaryContainer = Color(TunerPalette.LightText),
    error = Color(TunerPalette.LightDanger),
    onError = Color(TunerPalette.LightOnAmber),
    outline = Color(TunerPalette.LightMuted),
)

@Composable
fun TunerTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) DarkScheme else LightScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = scheme.background.toArgb()
            window.navigationBarColor = scheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !dark
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = scheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = scheme.background,
            contentColor = scheme.onBackground,
            content = content,
        )
    }
}

/** Camera chrome stays dark in both system themes, so Material controls use the dark scheme. */
@Composable
fun CameraOverlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkScheme) {
        CompositionLocalProvider(LocalContentColor provides DarkScheme.onBackground, content = content)
    }
}
