package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.weather.model.AppThemeMode
import com.example.weather.model.SkyMood

private val SkyDarkColorScheme = darkColorScheme(
    primary = SkyBluePrimary,
    onPrimary = Color.White,
    primaryContainer = SkyBlueContainer,
    onPrimaryContainer = Color(0xFFD6E9FF),
    secondary = MintCyanAccent,
    onSecondary = Color(0xFF002A26),
    tertiary = SunGoldAccent,
    background = DeepNightBg,
    onBackground = Color(0xFFF3F7FD),
    surface = DeepNightSurface,
    onSurface = Color(0xFFF3F7FD),
    surfaceVariant = DeepNightSurfaceVariant,
    onSurfaceVariant = Color(0xFFBBC9DE),
    error = CoralAlert
)

private val SkyLightColorScheme = lightColorScheme(
    primary = Color(0xFF0066E6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD4E7FF),
    onPrimaryContainer = Color(0xFF06254D),
    secondary = Color(0xFF007B83),
    onSecondary = Color.White,
    tertiary = Color(0xFFE08E00),
    background = CrispSkyBg,
    onBackground = Color(0xFF0E1726),
    surface = CrispSkySurface,
    onSurface = Color(0xFF0E1726),
    surfaceVariant = CrispSkySurfaceVariant,
    onSurfaceVariant = Color(0xFF4D5E75),
    error = Color(0xFFD32F2F)
)

val LocalSkyPalette = staticCompositionLocalOf {
    skyPaletteFor(SkyMood.SUNNY, ResolvedThemeStyle.LIQUID_GLASS)
}

val LocalContentBottomPadding = staticCompositionLocalOf { 16.dp }

@Composable
fun SkyPulseTheme(
    themeMode: AppThemeMode = AppThemeMode.LIQUID_GLASS,
    skyMood: SkyMood = SkyMood.SUNNY,
    temperatureC: Double? = null,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val resolvedStyle = resolveThemeStyle(themeMode, systemDark)
    val useLightM3 = resolvedStyle == ResolvedThemeStyle.LIGHT

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (useLightM3) dynamicLightColorScheme(context) else dynamicDarkColorScheme(context)
        }
        useLightM3 -> SkyLightColorScheme
        else -> SkyDarkColorScheme
    }

    val skyPalette = skyPaletteFor(skyMood, resolvedStyle, temperatureC)

    CompositionLocalProvider(LocalSkyPalette provides skyPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
