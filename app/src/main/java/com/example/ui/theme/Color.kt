package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import com.example.weather.model.AppThemeMode
import com.example.weather.model.SkyMood

// Brand & M3 tokens
val SkyBluePrimary = Color(0xFF2D8CFF)
val SkyBlueContainer = Color(0xFF0E3A73)
val SunGoldAccent = Color(0xFFFFCA3A)
val MintCyanAccent = Color(0xFF4CE0D2)
val CoralAlert = Color(0xFFFF5E5B)
val AmberWarning = Color(0xFFFFB020)
val EmeraldGood = Color(0xFF34D399)

// Dark surface palette
val DeepNightBg = Color(0xFF070A10)
val DeepNightSurface = Color(0xFF121924)
val DeepNightSurfaceVariant = Color(0xFF1C2536)

// Light surface palette
val CrispSkyBg = Color(0xFFF3F7FC)
val CrispSkySurface = Color(0xFFFFFFFF)
val CrispSkySurfaceVariant = Color(0xFFE5EEF9)

// Temperature scale spectrum (Apple Weather inspired)
val TempFreeze = Color(0xFF47B5FF)
val TempCool = Color(0xFF5CE1E6)
val TempMild = Color(0xFF7CE87E)
val TempWarm = Color(0xFFFFD166)
val TempHot = Color(0xFFFF8C42)
val TempExtreme = Color(0xFFFF4D6D)

// AQI spectrum
val AqiGood = Color(0xFF34D399)
val AqiModerate = Color(0xFFFACC15)
val AqiSensitive = Color(0xFFFB923C)
val AqiUnhealthy = Color(0xFFF87171)
val AqiVeryUnhealthy = Color(0xFFC084FC)
val AqiHazardous = Color(0xFF9F1239)

enum class ResolvedThemeStyle {
    LIGHT,
    DARK,
    LIQUID_GLASS
}

data class SkyPalette(
    val style: ResolvedThemeStyle,
    val isLightSurface: Boolean,
    val top: Color,
    val middle: Color,
    val bottom: Color,
    val cardBg: Color,
    val cardBgTop: Color,
    val cardBorder: Color,
    val cardBorderSecondary: Color,
    val onSkyPrimary: Color,
    val onSkySecondary: Color,
    val accent: Color,
    val chipBg: Color,
    val chipActiveBg: Color,
    val divider: Color,
    val trackBg: Color,
    val navBarBg: Color,
    val navBarBorder: Color,
    val navActivePill: Color,
    val navActiveContent: Color,
    val navInactiveContent: Color
)

fun resolveThemeStyle(mode: AppThemeMode, isSystemDark: Boolean): ResolvedThemeStyle = when (mode) {
    AppThemeMode.LIGHT -> ResolvedThemeStyle.LIGHT
    AppThemeMode.DARK -> ResolvedThemeStyle.DARK
    AppThemeMode.SYSTEM -> if (isSystemDark) ResolvedThemeStyle.DARK else ResolvedThemeStyle.LIGHT
    AppThemeMode.LIQUID_GLASS -> ResolvedThemeStyle.LIQUID_GLASS
}

private fun lerpColor(a: Color, b: Color, t: Float): Color {
    val f = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * f,
        green = a.green + (b.green - a.green) * f,
        blue = a.blue + (b.blue - a.blue) * f,
        alpha = a.alpha + (b.alpha - a.alpha) * f
    )
}

fun skyMoodGradientColors(mood: SkyMood, temperatureC: Double? = null): Triple<Color, Color, Color> {
    val base = when (mood) {
        SkyMood.SUNNY -> Triple(Color(0xFF1462C4), Color(0xFF2E8AE6), Color(0xFF63B4F7))
        SkyMood.SUNRISE -> Triple(Color(0xFF283770), Color(0xFF8C537C), Color(0xFFF29C6B))
        SkyMood.SUNSET -> Triple(Color(0xFF1A2552), Color(0xFF7B3B6B), Color(0xFFE86F52))
        SkyMood.CLEAR_NIGHT -> Triple(Color(0xFF070D1D), Color(0xFF111E3B), Color(0xFF1E335C))
        SkyMood.PARTLY_CLOUDY -> Triple(Color(0xFF265C99), Color(0xFF4780B8), Color(0xFF7BA9D1))
        SkyMood.CLOUDY -> Triple(Color(0xFF394859), Color(0xFF53667A), Color(0xFF73879C))
        SkyMood.RAINY -> Triple(Color(0xFF1E2B3D), Color(0xFF2F435C), Color(0xFF465F7D))
        SkyMood.STORMY -> Triple(Color(0xFF111624), Color(0xFF22293D), Color(0xFF353E57))
        SkyMood.SNOWY -> Triple(Color(0xFF3A5573), Color(0xFF5F7F9E), Color(0xFF8DAAC4))
        SkyMood.FOGGY -> Triple(Color(0xFF45515E), Color(0xFF63717F), Color(0xFF8896A3))
    }

    val temp = temperatureC ?: return base

    // Replicate outside temperature feel in the live sky palette:
    // Freezing/cold shifts toward crisp arctic cobalt & frost blue; hot shifts toward radiant warm amber-azure.
    return when {
        temp <= 4.0 -> when (mood) {
            SkyMood.SUNNY -> Triple(Color(0xFF163D78), Color(0xFF2E6CB5), Color(0xFF7DB6E8))
            SkyMood.PARTLY_CLOUDY -> Triple(Color(0xFF1F4B7E), Color(0xFF4678AA), Color(0xFF8CB6D8))
            SkyMood.SUNRISE -> Triple(Color(0xFF1C3566), Color(0xFF5C6C9E), Color(0xFFBF9AB0))
            SkyMood.SUNSET -> Triple(Color(0xFF162452), Color(0xFF584E85), Color(0xFFC47D88))
            SkyMood.CLEAR_NIGHT -> Triple(Color(0xFF050B1C), Color(0xFF0D2045), Color(0xFF1F4270))
            else -> Triple(
                lerpColor(base.first, Color(0xFF1D3E66), 0.28f),
                lerpColor(base.second, Color(0xFF3B6691), 0.28f),
                lerpColor(base.third, Color(0xFF7CA4C7), 0.30f)
            )
        }
        temp <= 14.0 -> when (mood) {
            SkyMood.SUNNY -> Triple(Color(0xFF1554AE), Color(0xFF2D7ED6), Color(0xFF6CAEEB))
            SkyMood.PARTLY_CLOUDY -> Triple(Color(0xFF225590), Color(0xFF447AB2), Color(0xFF7EA9CE))
            else -> base
        }
        temp >= 31.0 -> when (mood) {
            SkyMood.SUNNY -> Triple(Color(0xFF1A5DB5), Color(0xFF478FC9), Color(0xFFD9AE7E))
            SkyMood.PARTLY_CLOUDY -> Triple(Color(0xFF2B619E), Color(0xFF628DB5), Color(0xFFC9A682))
            SkyMood.SUNRISE, SkyMood.SUNSET -> Triple(Color(0xFF33265A), Color(0xFFA84C5E), Color(0xFFFF9A52))
            SkyMood.CLEAR_NIGHT -> Triple(Color(0xFF0F1026), Color(0xFF211E42), Color(0xFF382C54))
            else -> Triple(
                lerpColor(base.first, Color(0xFF4A423C), 0.18f),
                lerpColor(base.second, Color(0xFF756254), 0.18f),
                lerpColor(base.third, Color(0xFFB39478), 0.22f)
            )
        }
        temp >= 25.0 -> when (mood) {
            SkyMood.SUNNY -> Triple(Color(0xFF1567C7), Color(0xFF3994E3), Color(0xFF8EC5E0))
            else -> base
        }
        else -> base
    }
}

fun skyPaletteFor(
    mood: SkyMood,
    style: ResolvedThemeStyle,
    temperatureC: Double? = null
): SkyPalette {
    val (moodTop, moodMid, moodBot) = skyMoodGradientColors(mood, temperatureC)

    return when (style) {
        ResolvedThemeStyle.LIGHT -> {
            // Preserve true outdoor sky & temperature hue vividly while keeping Light Mode crisp and high-contrast
            val isPrecipMood = mood == SkyMood.RAINY || mood == SkyMood.STORMY
            val top = lerpColor(moodTop, Color(0xFFF4F8FC), if (isPrecipMood) 0.16f else 0.34f)
            val mid = lerpColor(moodMid, Color(0xFFF6F9FD), if (isPrecipMood) 0.28f else 0.46f)
            val bot = lerpColor(moodBot, Color(0xFFF9FBFE), if (isPrecipMood) 0.46f else 0.62f)
            val accent = when {
                temperatureC != null && temperatureC <= 4.0 -> Color(0xFF0369A1)
                temperatureC != null && temperatureC >= 31.0 -> Color(0xFFD97706)
                mood == SkyMood.SUNRISE || mood == SkyMood.SUNSET -> Color(0xFFD45A38)
                mood == SkyMood.RAINY -> Color(0xFF0284C7)
                mood == SkyMood.STORMY -> Color(0xFF334155)
                else -> Color(0xFF0066E6)
            }
            SkyPalette(
                style = ResolvedThemeStyle.LIGHT,
                isLightSurface = true,
                top = top,
                middle = mid,
                bottom = bot,
                cardBg = Color(0xE8FFFFFF),
                cardBgTop = Color(0xF6FFFFFF),
                cardBorder = Color(0xD9FFFFFF),
                cardBorderSecondary = Color(0xA6C6D8EC),
                onSkyPrimary = Color(0xFF0A1525),
                onSkySecondary = Color(0xFF2B3E57),
                accent = accent,
                chipBg = Color(0xD4FFFFFF),
                chipActiveBg = accent.copy(alpha = 0.20f),
                divider = Color(0x220E1726),
                trackBg = Color(0x220E1726),
                navBarBg = Color(0xF2FFFFFF),
                navBarBorder = Color(0xFFD0DEEF),
                navActivePill = accent.copy(alpha = 0.16f),
                navActiveContent = accent,
                navInactiveContent = Color(0xFF425670)
            )
        }

        ResolvedThemeStyle.DARK -> {
            // Infuse real outdoor weather & temperature atmosphere clearly into deep dark sky
            val isPrecipMood = mood == SkyMood.RAINY || mood == SkyMood.STORMY
            val topTint = lerpColor(Color(0xFF070B12), moodTop, if (isPrecipMood) 0.56f else 0.44f)
            val midTint = lerpColor(Color(0xFF080C14), moodMid, if (isPrecipMood) 0.40f else 0.28f)
            val botTint = lerpColor(Color(0xFF05080E), moodBot, if (isPrecipMood) 0.28f else 0.18f)
            val accent = when {
                temperatureC != null && temperatureC <= 4.0 -> Color(0xFF67D2FF)
                temperatureC != null && temperatureC >= 31.0 -> Color(0xFFFFB454)
                mood == SkyMood.SUNRISE || mood == SkyMood.SUNSET -> Color(0xFFFF9E72)
                else -> Color(0xFF5AA9FF)
            }
            SkyPalette(
                style = ResolvedThemeStyle.DARK,
                isLightSurface = false,
                top = topTint,
                middle = midTint,
                bottom = botTint,
                cardBg = Color(0xD6101826),
                cardBgTop = Color(0xE21A263A),
                cardBorder = Color(0x4EFFFFFF),
                cardBorderSecondary = Color(0x22FFFFFF),
                onSkyPrimary = Color(0xFFF7FAFF),
                onSkySecondary = Color(0xFFC8D6E8),
                accent = accent,
                chipBg = Color(0xA61D2A3F),
                chipActiveBg = accent.copy(alpha = 0.28f),
                divider = Color(0x26FFFFFF),
                trackBg = Color(0x30FFFFFF),
                navBarBg = Color(0xF00A101B),
                navBarBorder = Color(0x3DFFFFFF),
                navActivePill = accent.copy(alpha = 0.22f),
                navActiveContent = accent,
                navInactiveContent = Color(0xFF9EB0C7)
            )
        }

        ResolvedThemeStyle.LIQUID_GLASS -> {
            val accent = when {
                temperatureC != null && temperatureC <= 4.0 -> Color(0xFF9CE3FF)
                temperatureC != null && temperatureC >= 31.0 -> Color(0xFFFFCF6E)
                mood == SkyMood.SUNNY || mood == SkyMood.PARTLY_CLOUDY -> SunGoldAccent
                mood == SkyMood.SUNRISE || mood == SkyMood.SUNSET -> Color(0xFFFFD166)
                mood == SkyMood.RAINY -> Color(0xFF67E8F9)
                mood == SkyMood.STORMY -> Color(0xFFFFD166)
                mood == SkyMood.SNOWY -> Color(0xFFC2F0FF)
                else -> Color(0xFF8CD3FF)
            }
            SkyPalette(
                style = ResolvedThemeStyle.LIQUID_GLASS,
                isLightSurface = false,
                top = moodTop,
                middle = moodMid,
                bottom = moodBot,
                cardBg = Color(0x3009182E),
                cardBgTop = Color(0x47FFFFFF).copy(alpha = 0.16f),
                cardBorder = Color(0x6BFFFFFF),
                cardBorderSecondary = Color(0x1EFFFFFF),
                onSkyPrimary = Color.White,
                onSkySecondary = Color(0xFFE6F1FC),
                accent = accent,
                chipBg = Color(0x28FFFFFF),
                chipActiveBg = Color(0x4DFFFFFF),
                divider = Color(0x26FFFFFF),
                trackBg = Color(0x2EFFFFFF),
                navBarBg = Color(0x420A1629),
                navBarBorder = Color(0x57FFFFFF),
                navActivePill = Color(0x3DFFFFFF),
                navActiveContent = Color.White,
                navInactiveContent = Color(0xC4E3EFFB)
            )
        }
    }
}
