package com.example.weather.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import android.graphics.Bitmap
import com.example.R
import com.example.ui.theme.LocalSkyPalette
import com.example.ui.theme.ResolvedThemeStyle
import com.example.weather.model.SkyMood
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

private data class ParticleSeed(
    val xFrac: Float,
    val yFrac: Float,
    val speed: Float,
    val loopMultiplier: Int,
    val scale: Float,
    val phase: Float
)

private data class SkyVisualConfig(
    @DrawableRes val baseRes: Int,
    val flipBaseHorizontally: Boolean = false,
    @DrawableRes val driftingCloudRes: Int? = null,
    val driftingCloudAlpha: Float = 0f,
    val baseDriftFraction: Float = 0.028f,
    val baseZoom: Float = 1.09f,
    val cloudSecondsPerScreen: Float = 36f
)

private fun skyVisualConfigFor(skyMood: SkyMood): SkyVisualConfig = when (skyMood) {
    SkyMood.SUNNY -> SkyVisualConfig(
        baseRes = R.drawable.img_sky_sunny_1798050381608,
        driftingCloudRes = null,
        driftingCloudAlpha = 0f,
        baseDriftFraction = 0.032f,
        baseZoom = 1.09f
    )
    SkyMood.PARTLY_CLOUDY -> SkyVisualConfig(
        baseRes = R.drawable.img_sky_sunny_1798050381608,
        driftingCloudRes = R.drawable.img_sky_cloudy_1798050382602,
        driftingCloudAlpha = 0.44f,
        baseDriftFraction = 0.036f,
        baseZoom = 1.09f,
        cloudSecondsPerScreen = 20f
    )
    SkyMood.CLOUDY -> SkyVisualConfig(
        baseRes = R.drawable.img_sky_cloudy_1798050382602,
        driftingCloudRes = R.drawable.img_sky_cloudy_1798050382602,
        driftingCloudAlpha = 0.56f,
        baseDriftFraction = 0.042f,
        baseZoom = 1.11f,
        cloudSecondsPerScreen = 18f
    )
    SkyMood.RAINY -> SkyVisualConfig(
        baseRes = R.drawable.img_sky_rain_storm_1798050382314,
        driftingCloudRes = R.drawable.img_sky_rain_storm_1798050382314,
        driftingCloudAlpha = 0.52f,
        baseDriftFraction = 0.042f,
        baseZoom = 1.11f,
        cloudSecondsPerScreen = 16f
    )
    SkyMood.STORMY -> SkyVisualConfig(
        baseRes = R.drawable.img_sky_rain_storm_1798050382314,
        driftingCloudRes = R.drawable.img_sky_rain_storm_1798050382314,
        driftingCloudAlpha = 0.58f,
        baseDriftFraction = 0.048f,
        baseZoom = 1.13f,
        cloudSecondsPerScreen = 13f
    )
    SkyMood.CLEAR_NIGHT -> SkyVisualConfig(
        baseRes = R.drawable.img_sky_night_1798050380427,
        driftingCloudRes = null,
        driftingCloudAlpha = 0f,
        baseDriftFraction = 0.022f,
        baseZoom = 1.07f
    )
    SkyMood.SUNRISE -> SkyVisualConfig(
        baseRes = R.drawable.img_sky_sunset_1798050382692,
        flipBaseHorizontally = true,
        driftingCloudRes = R.drawable.img_sky_cloudy_1798050382602,
        driftingCloudAlpha = 0.22f,
        baseDriftFraction = 0.030f,
        baseZoom = 1.09f,
        cloudSecondsPerScreen = 24f
    )
    SkyMood.SUNSET -> SkyVisualConfig(
        baseRes = R.drawable.img_sky_sunset_1798050382692,
        flipBaseHorizontally = false,
        driftingCloudRes = R.drawable.img_sky_cloudy_1798050382602,
        driftingCloudAlpha = 0.22f,
        baseDriftFraction = 0.030f,
        baseZoom = 1.09f,
        cloudSecondsPerScreen = 24f
    )
    SkyMood.SNOWY -> SkyVisualConfig(
        baseRes = R.drawable.img_sky_cloudy_1798050382602,
        driftingCloudRes = R.drawable.img_sky_cloudy_1798050382602,
        driftingCloudAlpha = 0.44f,
        baseDriftFraction = 0.034f,
        baseZoom = 1.11f,
        cloudSecondsPerScreen = 22f
    )
    SkyMood.FOGGY -> SkyVisualConfig(
        baseRes = R.drawable.img_sky_cloudy_1798050382602,
        driftingCloudRes = R.drawable.img_sky_cloudy_1798050382602,
        driftingCloudAlpha = 0.56f,
        baseDriftFraction = 0.036f,
        baseZoom = 1.12f,
        cloudSecondsPerScreen = 24f
    )
}

@Composable
fun DynamicWeatherBackdrop(
    skyMood: SkyMood,
    temperatureC: Double? = null,
    weatherCode: Int? = null,
    precipitationMm: Double? = null,
    windSpeedKmh: Double? = null,
    animationsActive: Boolean = true,
    subtleMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val topColor by animateColorAsState(palette.top, tween(600), label = "sky_top")
    val midColor by animateColorAsState(palette.middle, tween(600), label = "sky_mid")
    val botColor by animateColorAsState(palette.bottom, tween(600), label = "sky_bot")

    val windMultiplier = ((windSpeedKmh ?: 12.0) / 14.0).toFloat().coerceIn(0.55f, 2.6f)
    val shouldAnimate = animationsActive && !subtleMode

    // Monotonic elapsed clock stored as FloatState and ONLY read inside graphicsLayer / Canvas draw lambdas.
    // This guarantees ZERO recompositions per frame for smooth 60/120 FPS motion.
    val elapsedState = remember { mutableFloatStateOf(12f) }
    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    elapsedState.floatValue += dt
                }
                lastNanos = frameNanos
            }
        }
    }

    val particles = remember {
        List(72) { idx ->
            val h1 = ((idx * 37 + idx * idx * 7 + 17) % 1000) / 1000f
            val h2 = ((idx * 61 + idx * 13 + 43) % 1000) / 1000f
            val h3 = 0.65f + ((idx * 29) % 100) / 120f
            val loopMult = when {
                idx % 5 == 0 -> 3
                idx % 2 == 0 -> 2
                else -> 1
            }
            val h4 = 0.45f + ((idx * 19 + idx * 3) % 100) / 100f
            val h5 = ((idx * 53) % 360) * (PI.toFloat() / 180f)
            ParticleSeed(h1, h2, h3, loopMult, h4, h5)
        }
    }

    // Two pre-rendered organic domain-warped fBm cloud vapor sprites (built once, GPU-blitted at 120Hz)
    val cloudSpriteBrightA = remember { buildOrganicCloudSprite(seed = 11, tintR = 255, tintG = 255, tintB = 255) }
    val cloudSpriteBrightB = remember { buildOrganicCloudSprite(seed = 47, tintR = 244, tintG = 249, tintB = 255) }
    val cloudSpriteStorm = remember { buildOrganicCloudSprite(seed = 83, tintR = 198, tintG = 212, tintB = 228) }

    val intensityScale = when (palette.style) {
        ResolvedThemeStyle.LIQUID_GLASS -> 1.0f
        ResolvedThemeStyle.DARK -> 0.90f
        ResolvedThemeStyle.LIGHT -> 0.85f
    }
    val isFreezing = temperatureC != null && temperatureC <= 3.5
    val isHot = temperatureC != null && temperatureC >= 29.0
    val isDrizzle = weatherCode in listOf(51, 53, 55, 56, 57)
    val isHeavyRain = weatherCode in listOf(65, 82) || (precipitationMm != null && precipitationMm >= 4.0)
    val effectiveRainIntensity = when {
        skyMood == SkyMood.STORMY -> 1.55f
        isHeavyRain -> 1.45f
        isDrizzle -> 0.72f
        else -> 1.05f
    }
    val isLight = palette.isLightSurface

    val topScrimAlpha = when {
        isLight && subtleMode -> 0.54f
        isLight -> 0.30f
        subtleMode -> 0.58f
        skyMood == SkyMood.RAINY || skyMood == SkyMood.STORMY -> 0.36f
        skyMood == SkyMood.CLEAR_NIGHT -> 0.24f
        skyMood == SkyMood.SUNNY -> 0.22f
        else -> 0.32f
    }
    val midScrimAlpha = when {
        isLight && subtleMode -> 0.48f
        isLight -> 0.22f
        subtleMode -> 0.52f
        skyMood == SkyMood.RAINY || skyMood == SkyMood.STORMY -> 0.28f
        skyMood == SkyMood.CLEAR_NIGHT -> 0.16f
        else -> 0.24f
    }
    val botScrimAlpha = when {
        isLight && subtleMode -> 0.58f
        isLight -> 0.34f
        subtleMode -> 0.62f
        else -> 0.42f
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val viewportWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
        val tileWidthPx = ceil(viewportWidthPx).toInt().coerceAtLeast(1)
        val tileWidthDp = with(density) { tileWidthPx.toDp() }
        val viewportHeightDp = maxHeight

        // 1. Real photographic weather skies — recomposes ONLY when skyMood/weatherCode/size changes
        Crossfade(
            targetState = skyMood,
            animationSpec = tween(550),
            label = "sky_photo_crossfade",
            modifier = Modifier.fillMaxSize()
        ) { mood ->
            SkyPhotoLayer(
                mood = mood,
                weatherCode = weatherCode,
                subtleMode = subtleMode,
                viewportWidthPx = viewportWidthPx,
                tileWidthPx = tileWidthPx,
                tileWidthDp = tileWidthDp,
                viewportHeightDp = viewportHeightDp,
                windMultiplier = windMultiplier,
                elapsedState = elapsedState
            )
        }

        // 2. Theme-aware legibility scrim + live particle effects (draw-phase only, zero recomposition)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val elapsedSeconds = elapsedState.floatValue

            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to topColor.copy(alpha = topScrimAlpha),
                        0.45f to midColor.copy(alpha = midScrimAlpha),
                        1.0f to botColor.copy(alpha = botScrimAlpha)
                    )
                )
            )

            // Smooth atmospheric gradient washes for Fog and Snow
            when (skyMood) {
                SkyMood.FOGGY -> {
                    val mistTint = if (isLight) Color(0xFFE6EEF6) else Color(0xFFDCE7F2)
                    val mistShift = 0.08f * sin(elapsedSeconds * 0.28f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to mistTint.copy(alpha = (0.14f + mistShift * 0.3f) * intensityScale),
                                0.48f to mistTint.copy(alpha = 0.26f * intensityScale),
                                1.0f to mistTint.copy(alpha = 0.36f * intensityScale)
                            )
                        )
                    )
                }
                SkyMood.SNOWY -> {
                    val snowVeil = if (isLight) Color(0xFFDCEBF8) else Color(0xFF9AB7D4)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                snowVeil.copy(alpha = 0.12f * intensityScale),
                                Color.Transparent,
                                snowVeil.copy(alpha = 0.18f * intensityScale)
                            )
                        )
                    )
                }
                else -> Unit
            }

            if (shouldAnimate) {
                val rainCycle = (elapsedSeconds / 2.6f) % 1f
                val lightningCycle = (elapsedSeconds / 16f) % 1f

                when (skyMood) {
                    SkyMood.SUNNY -> {
                        drawSunRaysAndGlow(elapsedSeconds, intensityScale, isLight)
                        drawDriftingRealClouds(
                            spriteA = cloudSpriteBrightA,
                            spriteB = cloudSpriteBrightB,
                            elapsedSeconds = elapsedSeconds,
                            count = 5,
                            alphaBase = 0.42f * intensityScale,
                            speedScale = 1.0f * windMultiplier
                        )
                    }
                    SkyMood.PARTLY_CLOUDY -> {
                        drawDriftingRealClouds(
                            spriteA = cloudSpriteBrightA,
                            spriteB = cloudSpriteBrightB,
                            elapsedSeconds = elapsedSeconds,
                            count = 7,
                            alphaBase = 0.56f * intensityScale,
                            speedScale = 1.15f * windMultiplier
                        )
                    }
                    SkyMood.CLOUDY, SkyMood.SNOWY, SkyMood.FOGGY -> {
                        drawDriftingRealClouds(
                            spriteA = cloudSpriteBrightB,
                            spriteB = cloudSpriteStorm,
                            elapsedSeconds = elapsedSeconds,
                            count = 7,
                            alphaBase = 0.48f * intensityScale,
                            speedScale = 1.20f * windMultiplier
                        )
                    }
                    SkyMood.SUNRISE, SkyMood.SUNSET -> {
                        drawDriftingRealClouds(
                            spriteA = cloudSpriteBrightA,
                            spriteB = cloudSpriteBrightB,
                            elapsedSeconds = elapsedSeconds,
                            count = 5,
                            alphaBase = 0.34f * intensityScale,
                            speedScale = 0.90f * windMultiplier
                        )
                    }
                    SkyMood.CLEAR_NIGHT -> {
                        if (!isLight) {
                            drawSubtleStarTwinkles(particles, elapsedSeconds, intensityScale)
                            drawOccasionalShootingStar(elapsedSeconds, intensityScale)
                        }
                    }
                    SkyMood.RAINY -> {
                        drawDriftingRealClouds(
                            spriteA = cloudSpriteStorm,
                            spriteB = cloudSpriteBrightB,
                            elapsedSeconds = elapsedSeconds,
                            count = 6,
                            alphaBase = 0.42f * intensityScale,
                            speedScale = 1.45f * windMultiplier
                        )
                        drawRainStreaks(
                            seeds = particles,
                            cycleFast = rainCycle,
                            intensity = effectiveRainIntensity,
                            alphaScale = intensityScale,
                            isLight = isLight
                        )
                        drawRainRipples(particles, rainCycle, isLight = isLight, alphaScale = intensityScale, heavy = isHeavyRain)
                    }
                    SkyMood.STORMY -> {
                        drawDriftingRealClouds(
                            spriteA = cloudSpriteStorm,
                            spriteB = cloudSpriteStorm,
                            elapsedSeconds = elapsedSeconds,
                            count = 7,
                            alphaBase = 0.48f * intensityScale,
                            speedScale = 1.80f * windMultiplier
                        )
                        drawRainStreaks(
                            seeds = particles,
                            cycleFast = rainCycle,
                            intensity = effectiveRainIntensity,
                            alphaScale = intensityScale,
                            isLight = isLight
                        )
                        drawRainRipples(particles, rainCycle, isLight = isLight, alphaScale = intensityScale, heavy = true)
                        drawCloudLightningGlow(lightningCycle, intensityScale * if (isLight) 0.42f else 0.78f)
                    }
                }
                if (skyMood == SkyMood.SNOWY) {
                    drawSnowflakes(particles, elapsedSeconds, intensityScale * 0.85f, isLight)
                }
            }

            if (!subtleMode && isFreezing && skyMood != SkyMood.SNOWY && skyMood != SkyMood.RAINY && skyMood != SkyMood.STORMY) {
                drawColdFrostShimmer(particles, elapsedSeconds, intensityScale, isLight)
            } else if (isHot && (skyMood == SkyMood.SUNNY || skyMood == SkyMood.PARTLY_CLOUDY || skyMood == SkyMood.SUNSET)) {
                drawWarmHorizonWash(elapsedSeconds, intensityScale * if (subtleMode) 0.5f else 1.0f)
            }
        }
    }
}

@Composable
private fun SkyPhotoLayer(
    mood: SkyMood,
    weatherCode: Int?,
    subtleMode: Boolean,
    viewportWidthPx: Float,
    tileWidthPx: Int,
    tileWidthDp: Dp,
    viewportHeightDp: Dp,
    windMultiplier: Float,
    elapsedState: FloatState
) {
    val cfg = remember(mood) { skyVisualConfigFor(mood) }
    val basePainter = painterResource(id = cfg.baseRes)

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopStart
    ) {
        // Base real sky photograph — animated strictly on the GPU RenderNode layer phase
        Image(
            painter = basePainter,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val t = elapsedState.floatValue
                    val zoom = cfg.baseZoom + 0.022f * sin(t * 0.21f)
                    scaleX = (if (cfg.flipBaseHorizontally) -1f else 1f) * zoom
                    scaleY = zoom
                    translationX = sin(t * 0.17f) * viewportWidthPx * cfg.baseDriftFraction
                    translationY = -sin(t * 0.13f) * viewportWidthPx * 0.011f
                }
        )

        // Seamless infinitely scrolling mirrored cloud deck — speed driven by live wind speed
        val cloudRes = cfg.driftingCloudRes
        if (cloudRes != null && cfg.driftingCloudAlpha > 0f) {
            val cloudPainter = painterResource(id = cloudRes)
            val tileW = tileWidthPx.toFloat()
            val period = 2f * tileW
            val pxPerSecond = (tileW / cfg.cloudSecondsPerScreen) * windMultiplier
            val baseCloudAlpha = if (mood == SkyMood.CLOUDY && weatherCode == 3) 0.50f else cfg.driftingCloudAlpha
            val effectiveAlpha = baseCloudAlpha * if (subtleMode) 0.55f else 1f

            repeat(3) { tileIdx ->
                val isMirrored = tileIdx == 1
                Image(
                    painter = cloudPainter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .requiredSize(width = tileWidthDp, height = viewportHeightDp)
                        .graphicsLayer {
                            val scrollOffset = (elapsedState.floatValue * pxPerSecond) % period
                            val baseOffsetPx = (-scrollOffset).roundToInt().toFloat()
                            translationX = baseOffsetPx + (tileIdx * tileW)
                            translationY = -tileW * 0.04f
                            scaleX = if (isMirrored) -1f else 1f
                            scaleY = 1.16f
                            alpha = effectiveAlpha
                        }
                )
            }
        }
    }
}

private fun DrawScope.drawSunRaysAndGlow(
    elapsedSeconds: Float,
    scale: Float,
    isLight: Boolean
) {
    val w = size.width
    val h = size.height

    // Track the exact sun position inside img_sky_sunny_1798050381608.jpg (x=0.935, y=0.240)
    // matching the base photo's live zoom & drift so the glow stays locked to the real sun.
    val zoom = 1.09f + 0.022f * sin(elapsedSeconds * 0.21f)
    val driftX = sin(elapsedSeconds * 0.17f) * w * 0.028f
    val driftY = -sin(elapsedSeconds * 0.13f) * w * 0.011f
    val sunX = w * 0.5f + (0.935f - 0.5f) * w * zoom + driftX
    val sunY = h * 0.5f + (0.240f - 0.5f) * h * zoom + driftY
    val origin = Offset(sunX, sunY)

    val pulse = 0.80f + 0.20f * sin(elapsedSeconds * 0.48f)
    val glowColor = if (isLight) Color(0xFFFFF5D1) else Color(0xFFFFF0C2)
    val rayScale = scale * (if (isLight) 0.55f else 0.85f) * pulse

    // 1. Ultra-soft breathing atmospheric halo centered on the actual sun
    val haloRadius = size.maxDimension * 0.42f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.18f * rayScale),
                glowColor.copy(alpha = 0.10f * rayScale),
                Color.Transparent
            ),
            center = origin,
            radius = haloRadius
        ),
        radius = haloRadius,
        center = origin
    )

    // 2. Subtle natural radial starburst rays fanning outward from the sun (no hard vertical edges)
    val rayAnglesDeg = floatArrayOf(132f, 152f, 174f, 198f, 218f)
    val rayLength = size.maxDimension * 0.58f
    for (i in rayAnglesDeg.indices) {
        val shimmer = 0.5f + 0.5f * sin(elapsedSeconds * (0.36f + i * 0.09f) + i * 1.3f)
        val swayDeg = sin(elapsedSeconds * 0.18f + i * 0.85f) * 2.2f
        val angleRad = (rayAnglesDeg[i] + swayDeg) * (PI.toFloat() / 180f)
        val halfSpreadRad = (0.045f + (i % 2) * 0.018f)
        val alpha = (0.022f + shimmer * 0.030f) * rayScale

        val tipX1 = sunX + kotlin.math.cos(angleRad - halfSpreadRad) * rayLength
        val tipY1 = sunY + sin(angleRad - halfSpreadRad) * rayLength
        val tipX2 = sunX + kotlin.math.cos(angleRad + halfSpreadRad) * rayLength
        val tipY2 = sunY + sin(angleRad + halfSpreadRad) * rayLength
        val midX = (tipX1 + tipX2) * 0.5f
        val midY = (tipY1 + tipY2) * 0.5f

        val rayPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(sunX, sunY)
            lineTo(tipX1, tipY1)
            lineTo(tipX2, tipY2)
            close()
        }
        drawPath(
            path = rayPath,
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.0f to glowColor.copy(alpha = alpha * 1.35f),
                    0.42f to glowColor.copy(alpha = alpha * 0.50f),
                    1.0f to Color.Transparent
                ),
                center = origin,
                radius = rayLength
            )
        )
        // Extra soft center core streak along each ray
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(glowColor.copy(alpha = alpha * 0.70f), Color.Transparent),
                start = origin,
                end = Offset(midX, midY)
            ),
            start = origin,
            end = Offset(midX, midY),
            strokeWidth = 6f * density,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSubtleStarTwinkles(seeds: List<ParticleSeed>, elapsedSeconds: Float, scale: Float) {
    for (i in 0 until seeds.size.coerceAtMost(36)) {
        val s = seeds[i]
        val twinkle = (0.22f + 0.70f * (0.5f + 0.5f * sin(elapsedSeconds * (0.95f * s.speed) + s.phase))) * scale
        val x = s.xFrac * size.width
        val y = s.yFrac * size.height * 0.62f
        val r = 0.8f + s.scale * 1.15f
        drawCircle(color = Color(0xFFF2F7FF).copy(alpha = twinkle * 0.82f), radius = r, center = Offset(x, y))
    }
}

private fun DrawScope.drawOccasionalShootingStar(elapsedSeconds: Float, scale: Float) {
    val cycle = elapsedSeconds % 11.5f
    if (cycle > 1.05f) return
    val p = (cycle / 1.05f).coerceIn(0f, 1f)
    val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
    val alternate = ((elapsedSeconds / 11.5f).toInt() % 2) == 0

    val startX = if (alternate) size.width * 0.82f else size.width * 0.64f
    val startY = if (alternate) size.height * 0.11f else size.height * 0.17f
    val travelX = -size.width * 0.48f
    val travelY = size.height * 0.18f

    val headX = startX + travelX * p
    val headY = startY + travelY * p
    val tailFrac = 0.24f
    val tailX = headX - travelX * tailFrac
    val tailY = headY - travelY * tailFrac

    val head = Offset(headX, headY)
    val tail = Offset(tailX, tailY)
    drawLine(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                Color(0xFFBDE0FE).copy(alpha = 0.45f * fade * scale),
                Color.White.copy(alpha = 0.90f * fade * scale)
            ),
            start = tail,
            end = head
        ),
        start = tail,
        end = head,
        strokeWidth = 2.0f * density,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.92f * fade * scale),
        radius = 2.2f * density,
        center = head
    )
}

private fun DrawScope.drawColdFrostShimmer(
    seeds: List<ParticleSeed>,
    elapsedSeconds: Float,
    scale: Float,
    isLight: Boolean
) {
    val frostTint = if (isLight) Color(0xFF7CC4FA) else Color(0xFFE0F4FF)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(frostTint.copy(alpha = 0.12f * scale), Color.Transparent),
            startY = 0f,
            endY = size.height * 0.36f
        )
    )
    for (i in 0 until 14) {
        val s = seeds[i]
        val twinkle = (0.16f + 0.45f * (0.5f + 0.5f * sin(elapsedSeconds * (0.75f * s.speed) + s.phase))) * scale
        val x = ((s.xFrac + elapsedSeconds * 0.006f) % 1f) * size.width
        val y = s.yFrac * size.height * 0.48f
        val r = 0.9f + s.scale * 1.2f
        drawCircle(color = frostTint.copy(alpha = twinkle * 0.55f), radius = r, center = Offset(x, y))
    }
}

private fun DrawScope.drawWarmHorizonWash(elapsedSeconds: Float, scale: Float) {
    val strength = (0.14f + 0.03f * sin(elapsedSeconds * 0.45f)) * scale
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color(0xFFFFB25E).copy(alpha = strength)),
            startY = size.height * 0.48f,
            endY = size.height
        )
    )
}

private fun DrawScope.drawRainStreaks(
    seeds: List<ParticleSeed>,
    cycleFast: Float,
    intensity: Float,
    alphaScale: Float,
    isLight: Boolean
) {
    val w = size.width
    val h = size.height
    val dp = density
    val count = when {
        intensity >= 1.4f -> seeds.size
        intensity >= 0.95f -> (seeds.size * 0.67f).toInt()
        else -> (seeds.size * 0.39f).toInt()
    }
    val baseColor = if (isLight) Color(0xFF1D4E89) else Color(0xFFD9EEFF)
    val tipColor = if (isLight) Color(0xFF0F3A6D) else Color(0xFFFFFFFF)
    val slantRatio = if (intensity >= 1.4f) 0.16f else 0.12f
    val padY = 56f * dp
    val wrapW = w + 60f * dp

    for (i in 0 until count) {
        val s = seeds[i]
        val isForeground = i % 3 == 0
        val yProgress = (s.yFrac + cycleFast * s.loopMultiplier) % 1f
        val xDrift = yProgress * (w * 0.10f * slantRatio / 0.13f)
        val xBase = ((s.xFrac * wrapW) - 30f * dp)
        val x = ((xBase - xDrift) % wrapW + wrapW) % wrapW - 30f * dp
        val y = yProgress * (h + padY * 2f) - padY

        val streakLen = if (isForeground) {
            (18f + s.scale * 16f) * dp * intensity.coerceIn(0.75f, 1.25f)
        } else {
            (11f + s.scale * 10f) * dp * intensity.coerceIn(0.72f, 1.18f)
        }
        val dx = -streakLen * slantRatio
        val strokeW = if (isForeground) {
            (1.1f + s.scale * 0.55f) * dp
        } else {
            (0.7f + s.scale * 0.35f) * dp
        }
        val alpha = if (isForeground) {
            ((0.26f + s.scale * 0.15f) * alphaScale).coerceAtMost(0.42f)
        } else {
            ((0.15f + s.scale * 0.10f) * alphaScale).coerceAtMost(0.26f)
        }

        val startPt = Offset(x, y)
        val endPt = Offset(x + dx, y + streakLen)
        if (isForeground) {
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color.Transparent, baseColor.copy(alpha = alpha * 0.65f), tipColor.copy(alpha = alpha)),
                    start = startPt,
                    end = endPt
                ),
                start = startPt,
                end = endPt,
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        } else {
            // Solid thin distant drops avoid per-drop shader allocations for ultra-smooth 120Hz frames
            drawLine(
                color = baseColor.copy(alpha = alpha * 0.85f),
                start = startPt,
                end = endPt,
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawRainRipples(
    seeds: List<ParticleSeed>,
    cycleFast: Float,
    isLight: Boolean,
    alphaScale: Float,
    heavy: Boolean
) {
    val w = size.width
    val h = size.height
    val dp = density
    val rippleColor = if (isLight) Color(0xFF2B6CB0) else Color(0xFFDCEEFF)
    val rippleCount = if (heavy) 8 else 5
    for (i in 0 until rippleCount) {
        val s = seeds[(i * 7 + 5) % seeds.size]
        val life = (s.yFrac + cycleFast * 2f) % 1f
        val fade = (1f - life) * alphaScale
        if (fade <= 0.03f) continue
        val rx = s.xFrac * w
        val ry = h * (0.78f + (i % 5) * 0.044f)
        val rw = (10f + life * (if (heavy) 30f else 22f)) * dp
        val rh = rw * 0.26f
        drawOval(
            color = rippleColor.copy(alpha = fade * 0.13f),
            topLeft = Offset(rx - rw * 0.5f, ry - rh * 0.5f),
            size = Size(rw, rh),
            style = Stroke(width = 1.0f * dp)
        )
    }
}

private fun DrawScope.drawCloudLightningGlow(cycleMedium: Float, scale: Float) {
    val flashAlpha = when {
        cycleMedium in 0.180f..0.194f -> 0.30f * scale
        cycleMedium in 0.198f..0.208f -> 0.20f * scale
        cycleMedium in 0.720f..0.734f -> 0.38f * scale
        else -> 0f
    }
    if (flashAlpha > 0f) {
        val origin = Offset(
            x = if (cycleMedium < 0.5f) size.width * 0.70f else size.width * 0.28f,
            y = size.height * 0.20f
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFDCEEFF).copy(alpha = flashAlpha * 0.85f),
                    Color(0xFF9EC5FA).copy(alpha = flashAlpha * 0.35f),
                    Color.Transparent
                ),
                center = origin,
                radius = size.maxDimension * 0.65f
            )
        )
    }
}

private fun DrawScope.drawSnowflakes(
    seeds: List<ParticleSeed>,
    elapsedSeconds: Float,
    scale: Float,
    isLight: Boolean
) {
    val w = size.width
    val h = size.height
    val color = if (isLight) Color(0xFF7BB3E0) else Color.White
    for (i in 0 until seeds.size.coerceAtMost(56)) {
        val s = seeds[i]
        val y = ((s.yFrac + elapsedSeconds * (0.042f + s.speed * 0.036f)) % 1.08f) * h - 10f
        val sway = sin(elapsedSeconds * 0.70f + s.phase) * 24f * s.scale
        val x = ((s.xFrac * w + sway) + w) % w
        val radius = 1.6f + s.scale * 3.0f
        val alpha = ((0.28f + s.scale * 0.44f) * scale).coerceAtMost(0.80f)
        drawCircle(
            color = color.copy(alpha = alpha),
            radius = radius,
            center = Offset(x, y)
        )
    }
}

// Fast deterministic value noise for organic domain-warped fBm cloud vapor sprites (zero circle look)
private fun backdropHash2d(ix: Int, iy: Int, seed: Int): Float {
    var n = ix * 374761393 + iy * 668265263 + seed * 1442695041
    n = (n xor (n ushr 13)) * 1274126177
    n = n xor (n ushr 16)
    return (n and 0x7FFFFFFF).toFloat() / 2147483647f
}

private fun backdropValueNoise(x: Float, y: Float, seed: Int): Float {
    val ix = floor(x).toInt()
    val iy = floor(y).toInt()
    val fx = x - ix
    val fy = y - iy
    val ux = fx * fx * (3f - 2f * fx)
    val uy = fy * fy * (3f - 2f * fy)
    val a = backdropHash2d(ix, iy, seed)
    val b = backdropHash2d(ix + 1, iy, seed)
    val c = backdropHash2d(ix, iy + 1, seed)
    val d = backdropHash2d(ix + 1, iy + 1, seed)
    return a + (b - a) * ux + (c - a) * uy + (a - b - c + d) * ux * uy
}

private fun backdropFbm(x: Float, y: Float, seed: Int): Float {
    var amp = 0.52f
    var freq = 1f
    var sum = 0f
    var norm = 0f
    for (oct in 0 until 4) {
        sum += backdropValueNoise(x * freq, y * freq, seed + oct * 19) * amp
        norm += amp
        freq *= 2.08f
        amp *= 0.48f
    }
    return ((sum / norm - 0.28f) / 0.44f).coerceIn(0f, 1f)
}

private fun buildOrganicCloudSprite(seed: Int, tintR: Int, tintG: Int, tintB: Int): ImageBitmap {
    val bw = 160
    val bh = 84
    val pixels = IntArray(bw * bh)
    for (y in 0 until bh) {
        val v = y.toFloat() / (bh - 1)
        // Flat soft base + billowing feathered top envelope
        val envY = (sin(v * PI.toFloat()).coerceIn(0f, 1f)) * (0.65f + 0.35f * (1f - v))
        for (x in 0 until bw) {
            val u = x.toFloat() / (bw - 1)
            val envX = sin(u * PI.toFloat()).coerceIn(0f, 1f)
            val env = envX * envX * envY

            val nx = u * 3.8f + seed * 0.13f
            val ny = v * 2.1f + seed * 0.07f
            val warpX = (backdropValueNoise(nx * 0.9f, ny * 0.9f, seed + 3) - 0.5f) * 1.1f
            val warpY = (backdropValueNoise(nx * 0.9f + 4.1f, ny * 0.9f + 2.7f, seed + 7) - 0.5f) * 0.8f
            val n = backdropFbm(nx + warpX, ny + warpY, seed)

            val raw = (n * env * 1.48f - 0.20f).coerceIn(0f, 1f)
            val density = raw * raw * (3f - 2f * raw)
            val alpha = (density * 230f).roundToInt().coerceIn(0, 230)
            if (alpha == 0) {
                pixels[y * bw + x] = 0
            } else {
                // Bright sunlit crown, soft cool-blue underside shading
                val shade = (0.74f + 0.26f * (1f - v) + (n - 0.5f) * 0.20f).coerceIn(0.62f, 1.0f)
                val r = (tintR * shade).roundToInt().coerceIn(0, 255)
                val g = (tintG * (shade * 0.985f + 0.015f)).roundToInt().coerceIn(0, 255)
                val b = (tintB * (shade * 0.94f + 0.06f)).roundToInt().coerceIn(0, 255)
                pixels[y * bw + x] = (alpha shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }
    return Bitmap.createBitmap(pixels, bw, bh, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun DrawScope.drawDriftingRealClouds(
    spriteA: ImageBitmap,
    spriteB: ImageBitmap,
    elapsedSeconds: Float,
    count: Int,
    alphaBase: Float,
    speedScale: Float
) {
    val w = size.width
    val h = size.height
    val bandsY = floatArrayOf(0.06f, 0.16f, 0.27f, 0.11f, 0.36f, 0.21f, 0.44f)
    val widthFracs = floatArrayOf(0.62f, 0.78f, 0.56f, 0.68f, 0.84f, 0.52f, 0.72f)
    val speeds = floatArrayOf(18f, 12f, 24f, 15f, 11f, 21f, 14f)
    val startPhases = floatArrayOf(0.08f, 0.54f, 0.31f, 0.78f, 0.20f, 0.66f, 0.43f)
    val safeCount = count.coerceAtMost(bandsY.size)

    for (i in 0 until safeCount) {
        val cw = (w * widthFracs[i]).roundToInt().coerceAtLeast(1)
        val ch = (cw * 0.50f).roundToInt().coerceAtLeast(1)
        val span = w + cw * 1.15f
        val pxPerSec = speeds[i] * density * speedScale
        val rawX = ((startPhases[i] * span) + elapsedSeconds * pxPerSec) % span
        val drawX = (rawX - cw * 1.07f).roundToInt()
        val drawY = (h * bandsY[i] - ch * 0.30f).roundToInt()
        val sprite = if (i % 2 == 0) spriteA else spriteB
        val depthAlpha = (alphaBase * (0.72f + (i % 3) * 0.14f)).coerceIn(0f, 0.85f)

        drawImage(
            image = sprite,
            dstOffset = IntOffset(drawX, drawY),
            dstSize = IntSize(cw, ch),
            alpha = depthAlpha,
            filterQuality = FilterQuality.Medium
        )
    }
}
