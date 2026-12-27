package com.example.weather.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.weather.model.CurrentWeather
import com.example.weather.model.SkyMood
import com.example.weather.model.WeatherFormatter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private enum class LocalCardTimePhase {
    DEEP_NIGHT,
    PRE_DAWN,
    GOLDEN_HOUR,
    DAY
}

private data class CardSkySpec(
    @DrawableRes val photoRes: Int,
    val photoAlpha: Float,
    val topColor: Color,
    val midColor: Color,
    val botColor: Color,
    val tintStrength: Float,
    val scrimLeftAlpha: Float,
    val timePhase: LocalCardTimePhase,
    val flipHorizontally: Boolean
)

/**
 * Renders a self-contained, luminous weather sky background tailored to an individual city's
 * actual weather condition, local time of day, cloud cover, and temperature—so saved city cards
 * never inherit the active city's background Moon/stars or look visually uniform.
 */
@Composable
fun CityWeatherCardBackdrop(
    current: CurrentWeather,
    seedKey: Int,
    modifier: Modifier = Modifier
) {
    val mood = remember(current) { WeatherFormatter.determineSkyMood(current) }
    val spec = remember(current, mood, seedKey) {
        buildCardSkySpec(current = current, mood = mood, seedKey = seedKey)
    }

    // Subtle per-city crop bias so even two cities sharing a weather photo look distinct
    val seedFracX = ((abs(seedKey * 37 + 13) % 100) / 100f) - 0.5f
    val seedFracY = ((abs(seedKey * 53 + 29) % 100) / 100f) - 0.5f
    val isNightOrStorm = !current.isDay || mood == SkyMood.STORMY || mood == SkyMood.RAINY || mood == SkyMood.CLEAR_NIGHT

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Real photographic weather sky layer (fully opaque backing so active screen never bleeds through)
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(spec.topColor, spec.midColor, spec.botColor)
                )
            )
        }

        Image(
            painter = painterResource(id = spec.photoRes),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val zoom = 1.24f
                    scaleX = (if (spec.flipHorizontally) -1f else 1f) * zoom
                    scaleY = zoom
                    // Keep crops centered safely within zoom bleed so edges never expose blank space
                    translationX = seedFracX * size.width * 0.14f
                    translationY = seedFracY * size.height * 0.14f
                    alpha = spec.photoAlpha
                }
        )

        // 2. Time-of-day glaze + deterministic per-city atmospheric motifs + frosted sheen
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Condition & local-time atmospheric glaze
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        spec.topColor.copy(alpha = spec.tintStrength),
                        spec.midColor.copy(alpha = spec.tintStrength * 0.68f),
                        spec.botColor.copy(alpha = (spec.tintStrength * 0.88f).coerceAtMost(0.92f))
                    ),
                    start = Offset.Zero,
                    end = Offset(w, h)
                )
            )

            // Condition-specific crisp visual cues
            when {
                spec.timePhase == LocalCardTimePhase.PRE_DAWN && (mood == SkyMood.CLEAR_NIGHT || mood == SkyMood.SUNRISE || mood == SkyMood.PARTLY_CLOUDY) -> {
                    // Luminous early-morning horizon glow (visually distinguishes dawn cities like Tokyo from deep night)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFBBF9E).copy(alpha = 0.36f),
                                Color(0xFFB794F4).copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = Offset(w * 0.72f, h * 1.05f),
                            radius = w * 0.78f
                        ),
                        radius = w * 0.78f,
                        center = Offset(w * 0.72f, h * 1.05f)
                    )
                    drawCardStars(seedKey = seedKey, maxCount = 12, alphaScale = 0.55f)
                }

                mood == SkyMood.SUNNY && current.isDay -> {
                    val sunX = w * (0.76f + seedFracX * 0.12f)
                    val sunY = h * 0.18f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFF8DB).copy(alpha = 0.44f),
                                Color(0xFFFFE59D).copy(alpha = 0.18f),
                                Color.Transparent
                            ),
                            center = Offset(sunX, sunY),
                            radius = h * 1.45f
                        ),
                        radius = h * 1.45f,
                        center = Offset(sunX, sunY)
                    )
                    drawSubtleCardSunRays(origin = Offset(sunX, sunY), maxLen = w * 0.58f)
                }

                mood == SkyMood.SUNRISE || mood == SkyMood.SUNSET ||
                    (spec.timePhase == LocalCardTimePhase.GOLDEN_HOUR && mood == SkyMood.PARTLY_CLOUDY) -> {
                    val glowX = if (mood == SkyMood.SUNRISE) w * 0.30f else w * 0.78f
                    val glowY = h * 0.88f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFC178).copy(alpha = 0.40f),
                                Color(0xFFE87A64).copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = Offset(glowX, glowY),
                            radius = w * 0.68f
                        ),
                        radius = w * 0.68f,
                        center = Offset(glowX, glowY)
                    )
                    drawCardCloudBands(seedKey = seedKey, count = 3, color = Color(0xFFFFE2C4), alpha = 0.22f)
                }

                mood == SkyMood.PARTLY_CLOUDY -> {
                    if (current.isDay) {
                        val sunX = w * (0.70f + seedFracX * 0.14f)
                        val sunY = h * 0.22f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFFFFF6D6).copy(alpha = 0.28f), Color.Transparent),
                                center = Offset(sunX, sunY),
                                radius = h * 1.15f
                            ),
                            radius = h * 1.15f,
                            center = Offset(sunX, sunY)
                        )
                        drawCardCloudBands(seedKey = seedKey, count = 4, color = Color.White, alpha = 0.30f)
                    } else {
                        drawCardStars(seedKey = seedKey, maxCount = 14, alphaScale = 0.5f)
                        drawCardCloudBands(seedKey = seedKey, count = 4, color = Color(0xFF9CB4CE), alpha = 0.20f)
                    }
                }

                mood == SkyMood.CLOUDY -> {
                    if (current.isDay) {
                        // Bright cool silver-blue daytime cloud deck (clearly distinct from night overcast)
                        drawCardCloudBands(seedKey = seedKey, count = 5, color = Color(0xFFEFF5FC), alpha = 0.32f)
                        drawCardCloudBands(seedKey = seedKey + 7, count = 3, color = Color(0xFFBBD0E6), alpha = 0.24f)
                    } else {
                        // Moody slate-charcoal nighttime overcast ceiling (no bright stars)
                        drawCardCloudBands(seedKey = seedKey, count = 5, color = Color(0xFF7B90AB), alpha = 0.22f)
                    }
                }

                mood == SkyMood.RAINY -> {
                    drawCardCloudBands(seedKey = seedKey, count = 4, color = Color(0xFF9FB4CC), alpha = 0.22f)
                    drawCardRainStreaks(seedKey = seedKey, count = 24, alpha = 0.32f)
                }

                mood == SkyMood.STORMY -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF93C5FD).copy(alpha = 0.22f), Color.Transparent),
                            center = Offset(w * (0.68f + seedFracX * 0.2f), h * 0.16f),
                            radius = w * 0.45f
                        ),
                        radius = w * 0.45f,
                        center = Offset(w * (0.68f + seedFracX * 0.2f), h * 0.16f)
                    )
                    drawCardCloudBands(seedKey = seedKey, count = 4, color = Color(0xFF70829C), alpha = 0.28f)
                    drawCardRainStreaks(seedKey = seedKey, count = 34, alpha = 0.40f)
                }

                mood == SkyMood.SNOWY -> {
                    drawCardCloudBands(seedKey = seedKey, count = 3, color = Color(0xFFF1F7FD), alpha = 0.24f)
                    drawCardSnowflakes(seedKey = seedKey, count = 26)
                }

                mood == SkyMood.FOGGY -> {
                    drawCardMistRibbons(seedKey = seedKey)
                }

                mood == SkyMood.CLEAR_NIGHT -> {
                    drawCardStars(seedKey = seedKey, maxCount = 24, alphaScale = 0.78f)
                    // Subtle atmospheric blue-indigo zenith glow — deliberately NO Moon so it feels clean & spacious
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF5FA8F5).copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(w * (0.80f - seedFracX * 0.1f), h * 0.10f),
                            radius = w * 0.56f
                        ),
                        radius = w * 0.56f,
                        center = Offset(w * (0.80f - seedFracX * 0.1f), h * 0.10f)
                    )
                }
            }

            // 3. Soft directional legibility scrim (stronger on left text side & bottom metadata edge)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF061325).copy(alpha = spec.scrimLeftAlpha),
                        Color(0xFF061325).copy(alpha = spec.scrimLeftAlpha * 0.35f),
                        Color(0xFF061325).copy(alpha = if (isNightOrStorm) 0.14f else 0.22f)
                    )
                )
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Transparent,
                        Color(0xFF051120).copy(alpha = if (isNightOrStorm) 0.26f else 0.24f)
                    )
                )
            )

            // 4. Unified Home-screen Liquid Glass diagonal specular sheen
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0x2EFFFFFF),
                        Color(0x08FFFFFF),
                        Color.Transparent,
                        Color(0x14071426)
                    ),
                    start = Offset.Zero,
                    end = Offset(w, h)
                )
            )
        }
    }
}

private fun buildCardSkySpec(
    current: CurrentWeather,
    mood: SkyMood,
    seedKey: Int
): CardSkySpec {
    val nowMin = WeatherFormatter.isoToMinutesOfDay(current.observationTimeIso)
    val riseMin = WeatherFormatter.isoToMinutesOfDay(current.sunriseIso)
    val setMin = WeatherFormatter.isoToMinutesOfDay(current.sunsetIso)

    val timePhase = when {
        nowMin != null && riseMin != null && (riseMin - nowMin) in 1..65 -> LocalCardTimePhase.PRE_DAWN
        nowMin != null && setMin != null && (setMin - nowMin) in -20..75 -> LocalCardTimePhase.GOLDEN_HOUR
        nowMin != null && riseMin != null && (nowMin - riseMin) in 0..55 -> LocalCardTimePhase.GOLDEN_HOUR
        current.isDay -> LocalCardTimePhase.DAY
        else -> LocalCardTimePhase.DEEP_NIGHT
    }

    val isCold = current.temperatureC <= 4.0
    val isWarm = current.temperatureC >= 28.0
    val flip = (abs(seedKey) % 2) == 1

    return when (mood) {
        SkyMood.SUNNY -> {
            if (isWarm) {
                CardSkySpec(
                    photoRes = R.drawable.img_sky_sunny_1798050381608,
                    photoAlpha = 0.72f,
                    topColor = Color(0xFF1368C9),
                    midColor = Color(0xFF3393E8),
                    botColor = Color(0xFFD6A876),
                    tintStrength = 0.44f,
                    scrimLeftAlpha = 0.34f,
                    timePhase = timePhase,
                    flipHorizontally = flip
                )
            } else {
                CardSkySpec(
                    photoRes = R.drawable.img_sky_sunny_1798050381608,
                    photoAlpha = 0.76f,
                    topColor = if (isCold) Color(0xFF12458C) else Color(0xFF1064C9),
                    midColor = if (isCold) Color(0xFF2873BF) else Color(0xFF2B8CE8),
                    botColor = if (isCold) Color(0xFF6BA9DE) else Color(0xFF5FB0F5),
                    tintStrength = 0.40f,
                    scrimLeftAlpha = 0.32f,
                    timePhase = timePhase,
                    flipHorizontally = flip
                )
            }
        }

        SkyMood.PARTLY_CLOUDY -> {
            if (!current.isDay) {
                CardSkySpec(
                    photoRes = R.drawable.img_sky_night_1798050380427,
                    photoAlpha = 0.56f,
                    topColor = Color(0xFF12233E),
                    midColor = Color(0xFF213A5E),
                    botColor = Color(0xFF355478),
                    tintStrength = 0.58f,
                    scrimLeftAlpha = 0.30f,
                    timePhase = timePhase,
                    flipHorizontally = flip
                )
            } else if (timePhase == LocalCardTimePhase.GOLDEN_HOUR) {
                CardSkySpec(
                    photoRes = R.drawable.img_sky_sunset_1798050382692,
                    photoAlpha = 0.62f,
                    topColor = Color(0xFF2A4D85),
                    midColor = Color(0xFF6B5D8C),
                    botColor = Color(0xFFE08C6A),
                    tintStrength = 0.46f,
                    scrimLeftAlpha = 0.34f,
                    timePhase = timePhase,
                    flipHorizontally = flip
                )
            } else {
                CardSkySpec(
                    photoRes = R.drawable.img_sky_cloudy_1798050382602,
                    photoAlpha = 0.58f,
                    topColor = Color(0xFF2261AA),
                    midColor = Color(0xFF4282C4),
                    botColor = Color(0xFF79AED9),
                    tintStrength = 0.50f,
                    scrimLeftAlpha = 0.34f,
                    timePhase = timePhase,
                    flipHorizontally = flip
                )
            }
        }

        SkyMood.CLOUDY -> {
            if (current.isDay) {
                CardSkySpec(
                    photoRes = R.drawable.img_sky_cloudy_1798050382602,
                    photoAlpha = 0.72f,
                    topColor = Color(0xFF49627D),
                    midColor = Color(0xFF66809C),
                    botColor = Color(0xFF8CA4BC),
                    tintStrength = 0.46f,
                    scrimLeftAlpha = 0.42f,
                    timePhase = timePhase,
                    flipHorizontally = flip
                )
            } else {
                CardSkySpec(
                    photoRes = R.drawable.img_sky_cloudy_1798050382602,
                    photoAlpha = 0.38f,
                    topColor = Color(0xFF1F2B3D),
                    midColor = Color(0xFF2D3E54),
                    botColor = Color(0xFF41556E),
                    tintStrength = 0.72f,
                    scrimLeftAlpha = 0.36f,
                    timePhase = timePhase,
                    flipHorizontally = flip
                )
            }
        }

        SkyMood.SUNRISE -> CardSkySpec(
            photoRes = R.drawable.img_sky_sunset_1798050382692,
            photoAlpha = 0.72f,
            topColor = Color(0xFF2C3E7A),
            midColor = Color(0xFF8E5B85),
            botColor = Color(0xFFF09E70),
            tintStrength = 0.42f,
            scrimLeftAlpha = 0.36f,
            timePhase = timePhase,
            flipHorizontally = true
        )

        SkyMood.SUNSET -> CardSkySpec(
            photoRes = R.drawable.img_sky_sunset_1798050382692,
            photoAlpha = 0.74f,
            topColor = Color(0xFF232B5C),
            midColor = Color(0xFF85416E),
            botColor = Color(0xFFE87454),
            tintStrength = 0.42f,
            scrimLeftAlpha = 0.36f,
            timePhase = timePhase,
            flipHorizontally = false
        )

        SkyMood.CLEAR_NIGHT -> {
            if (timePhase == LocalCardTimePhase.PRE_DAWN) {
                CardSkySpec(
                    photoRes = R.drawable.img_sky_night_1798050380427,
                    photoAlpha = 0.44f,
                    topColor = Color(0xFF13224A),
                    midColor = Color(0xFF293B6E),
                    botColor = Color(0xFF6B658E),
                    tintStrength = 0.66f,
                    scrimLeftAlpha = 0.30f,
                    timePhase = timePhase,
                    flipHorizontally = !flip
                )
            } else {
                CardSkySpec(
                    photoRes = R.drawable.img_sky_night_1798050380427,
                    photoAlpha = 0.48f,
                    topColor = Color(0xFF060E24),
                    midColor = Color(0xFF0E2147),
                    botColor = Color(0xFF193668),
                    tintStrength = 0.66f,
                    scrimLeftAlpha = 0.24f,
                    timePhase = timePhase,
                    flipHorizontally = flip
                )
            }
        }

        SkyMood.RAINY -> CardSkySpec(
            photoRes = R.drawable.img_sky_rain_storm_1798050382314,
            photoAlpha = 0.66f,
            topColor = Color(0xFF1C3047),
            midColor = Color(0xFF2C4866),
            botColor = Color(0xFF436587),
            tintStrength = 0.56f,
            scrimLeftAlpha = 0.36f,
            timePhase = timePhase,
            flipHorizontally = flip
        )

        SkyMood.STORMY -> CardSkySpec(
            photoRes = R.drawable.img_sky_rain_storm_1798050382314,
            photoAlpha = 0.62f,
            topColor = Color(0xFF111829),
            midColor = Color(0xFF212B42),
            botColor = Color(0xFF33415C),
            tintStrength = 0.66f,
            scrimLeftAlpha = 0.34f,
            timePhase = timePhase,
            flipHorizontally = flip
        )

        SkyMood.SNOWY -> CardSkySpec(
            photoRes = R.drawable.img_sky_cloudy_1798050382602,
            photoAlpha = 0.62f,
            topColor = Color(0xFF3E5D7E),
            midColor = Color(0xFF6486A8),
            botColor = Color(0xFF93B3CE),
            tintStrength = 0.50f,
            scrimLeftAlpha = 0.42f,
            timePhase = timePhase,
            flipHorizontally = flip
        )

        SkyMood.FOGGY -> CardSkySpec(
            photoRes = R.drawable.img_sky_cloudy_1798050382602,
            photoAlpha = 0.54f,
            topColor = Color(0xFF495A69),
            midColor = Color(0xFF6A7D8C),
            botColor = Color(0xFF90A2B0),
            tintStrength = 0.58f,
            scrimLeftAlpha = 0.42f,
            timePhase = timePhase,
            flipHorizontally = flip
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSubtleCardSunRays(
    origin: Offset,
    maxLen: Float
) {
    val angles = floatArrayOf(138f, 162f, 190f, 214f)
    for (i in angles.indices) {
        val rad = angles[i] * (PI.toFloat() / 180f)
        val spread = 0.08f
        val path = Path().apply {
            moveTo(origin.x, origin.y)
            lineTo(origin.x + cos(rad - spread) * maxLen, origin.y + sin(rad - spread) * maxLen)
            lineTo(origin.x + cos(rad + spread) * maxLen, origin.y + sin(rad + spread) * maxLen)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to Color(0xFFFFF4CC).copy(alpha = 0.14f),
                    0.5f to Color(0xFFFFF0B8).copy(alpha = 0.05f),
                    1f to Color.Transparent
                ),
                center = origin,
                radius = maxLen
            )
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCardStars(
    seedKey: Int,
    maxCount: Int,
    alphaScale: Float
) {
    val w = size.width
    val h = size.height
    val base = abs(seedKey)
    for (i in 0 until maxCount) {
        val hx = ((base * 13 + i * 47 + i * i * 7 + 19) % 1000) / 1000f
        val hy = ((base * 29 + i * 67 + i * 17 + 11) % 1000) / 1000f
        val hs = ((base + i * 31) % 100) / 100f
        val x = w * (0.06f + hx * 0.88f)
        val y = h * (0.08f + hy * 0.72f)
        val r = (0.7f + hs * 1.1f) * density
        val a = (0.28f + hs * 0.56f) * alphaScale
        drawCircle(
            color = Color(0xFFF2F7FF).copy(alpha = a),
            radius = r,
            center = Offset(x, y)
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCardCloudBands(
    seedKey: Int,
    count: Int,
    color: Color,
    alpha: Float
) {
    val w = size.width
    val h = size.height
    val base = abs(seedKey)
    for (i in 0 until count) {
        val fracX = ((base * 17 + i * 37 + 23) % 100) / 100f
        val fracY = ((base * 11 + i * 29 + 13) % 100) / 100f
        val cx = w * (0.18f + fracX * 0.78f)
        val cy = h * (0.12f + fracY * 0.62f)
        val rx = w * (0.22f + (i % 3) * 0.08f)
        val ry = h * (0.34f + (i % 2) * 0.16f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to color.copy(alpha = alpha),
                    0.55f to color.copy(alpha = alpha * 0.42f),
                    1f to Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = maxOf(rx, ry)
            ),
            radius = maxOf(rx, ry),
            center = Offset(cx, cy)
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCardRainStreaks(
    seedKey: Int,
    count: Int,
    alpha: Float
) {
    val w = size.width
    val h = size.height
    val base = abs(seedKey)
    val dp = density
    for (i in 0 until count) {
        val hx = ((base * 19 + i * 43 + 7) % 1000) / 1000f
        val hy = ((base * 31 + i * 59 + 13) % 1000) / 1000f
        val len = (14f + (i % 4) * 5f) * dp
        val x = hx * w
        val y = hy * h - len * 0.5f
        val dx = -len * 0.20f
        drawLine(
            color = Color(0xFFDCEEFF).copy(alpha = alpha * (0.55f + (i % 3) * 0.20f)),
            start = Offset(x, y),
            end = Offset(x + dx, y + len),
            strokeWidth = (0.9f + (i % 2) * 0.45f) * dp,
            cap = StrokeCap.Round
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCardSnowflakes(
    seedKey: Int,
    count: Int
) {
    val w = size.width
    val h = size.height
    val base = abs(seedKey)
    val dp = density
    for (i in 0 until count) {
        val hx = ((base * 23 + i * 61 + 17) % 1000) / 1000f
        val hy = ((base * 37 + i * 41 + 29) % 1000) / 1000f
        val sizeFactor = ((i * 19) % 100) / 100f
        drawCircle(
            color = Color.White.copy(alpha = 0.34f + sizeFactor * 0.44f),
            radius = (1.1f + sizeFactor * 2.1f) * dp,
            center = Offset(hx * w, hy * h)
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCardMistRibbons(
    seedKey: Int
) {
    val w = size.width
    val h = size.height
    val base = abs(seedKey) % 10
    val bands = floatArrayOf(0.28f, 0.54f, 0.80f)
    for (i in bands.indices) {
        val y = h * (bands[i] + (base - 5) * 0.01f)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFFEAF2F8).copy(alpha = 0.22f + i * 0.04f),
                    Color.Transparent
                ),
                startY = y - h * 0.22f,
                endY = y + h * 0.22f
            ),
            topLeft = Offset(0f, y - h * 0.22f),
            size = androidx.compose.ui.geometry.Size(w, h * 0.44f)
        )
    }
}
