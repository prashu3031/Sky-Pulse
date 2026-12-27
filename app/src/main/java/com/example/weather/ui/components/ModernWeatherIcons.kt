package com.example.weather.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.model.WeatherCondition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Modern, multi-layered Apple Weather-inspired vector symbols rendered on Canvas
 * for crisp legibility across Light, Dark, System, and Liquid Glass surfaces.
 */
@Composable
fun ModernWeatherIcon(
    condition: WeatherCondition,
    isDay: Boolean = true,
    size: Dp = 24.dp,
    windSpeedKmh: Double? = null,
    modifier: Modifier = Modifier
) {
    val isLight = LocalSkyPalette.current.isLightSurface
    val isDryCondition = condition == WeatherCondition.CLEAR_SKY ||
        condition == WeatherCondition.MAINLY_CLEAR ||
        condition == WeatherCondition.PARTLY_CLOUDY ||
        condition == WeatherCondition.OVERCAST
    // Show dedicated wind symbol for genuinely windy dry conditions (~20 mph / 32 km/h or higher)
    val showWindIcon = isDryCondition && (windSpeedKmh != null && windSpeedKmh >= 32.0)

    Canvas(
        modifier = modifier
            .size(size)
            .semantics {
                contentDescription = if (showWindIcon) "Windy • ${condition.label}" else condition.label
            }
    ) {
        val s = this.size.minDimension
        val cloudColors = cloudPalette(isLight, stormy = false)
        val stormColors = cloudPalette(isLight, stormy = true)
        val rainLight = if (isLight) Color(0xFF0284C7) else Color(0xFF56CCF2)
        val rainBold = if (isLight) Color(0xFF0369A1) else Color(0xFF38BDF8)
        val snowColor = if (isLight) Color(0xFF0EA5E9) else Color(0xFFE8F7FF)

        if (showWindIcon) {
            drawWindSymbol(s = s, isLight = isLight)
            return@Canvas
        }

        when (condition) {
            WeatherCondition.CLEAR_SKY -> {
                if (isDay) {
                    drawRadiantSun(
                        center = Offset(s * 0.50f, s * 0.50f),
                        coreRadius = s * 0.24f,
                        rayInner = s * 0.33f,
                        rayOuter = s * 0.44f,
                        strokeW = s * 0.068f
                    )
                } else {
                    drawCrescentMoon(
                        center = Offset(s * 0.48f, s * 0.52f),
                        radius = s * 0.34f,
                        isLight = isLight
                    )
                    drawSparkleStar(Offset(s * 0.78f, s * 0.25f), s * 0.075f, isLight)
                    drawSparkleStar(Offset(s * 0.24f, s * 0.26f), s * 0.048f, isLight)
                }
            }

            WeatherCondition.MAINLY_CLEAR -> {
                if (isDay) {
                    drawRadiantSun(
                        center = Offset(s * 0.44f, s * 0.44f),
                        coreRadius = s * 0.21f,
                        rayInner = s * 0.29f,
                        rayOuter = s * 0.39f,
                        strokeW = s * 0.060f
                    )
                    drawSculptedCloud(
                        left = s * 0.34f,
                        top = s * 0.48f,
                        width = s * 0.58f,
                        height = s * 0.36f,
                        palette = cloudColors
                    )
                } else {
                    drawCrescentMoon(
                        center = Offset(s * 0.56f, s * 0.40f),
                        radius = s * 0.27f,
                        isLight = isLight
                    )
                    drawSculptedCloud(
                        left = s * 0.14f,
                        top = s * 0.50f,
                        width = s * 0.58f,
                        height = s * 0.35f,
                        palette = cloudColors
                    )
                }
            }

            WeatherCondition.PARTLY_CLOUDY -> {
                if (isDay) {
                    drawRadiantSun(
                        center = Offset(s * 0.66f, s * 0.34f),
                        coreRadius = s * 0.16f,
                        rayInner = s * 0.23f,
                        rayOuter = s * 0.30f,
                        strokeW = s * 0.052f
                    )
                } else {
                    drawCrescentMoon(
                        center = Offset(s * 0.70f, s * 0.32f),
                        radius = s * 0.21f,
                        isLight = isLight
                    )
                }
                drawSculptedCloud(
                    left = s * 0.08f,
                    top = s * 0.36f,
                    width = s * 0.76f,
                    height = s * 0.48f,
                    palette = cloudColors
                )
            }

            WeatherCondition.OVERCAST -> {
                // Layered dual clouds for clear visual depth
                drawSculptedCloud(
                    left = s * 0.28f,
                    top = s * 0.20f,
                    width = s * 0.64f,
                    height = s * 0.40f,
                    palette = stormColors
                )
                drawSculptedCloud(
                    left = s * 0.08f,
                    top = s * 0.36f,
                    width = s * 0.78f,
                    height = s * 0.48f,
                    palette = cloudColors
                )
            }

            WeatherCondition.FOG -> {
                drawSculptedCloud(
                    left = s * 0.12f,
                    top = s * 0.12f,
                    width = s * 0.76f,
                    height = s * 0.44f,
                    palette = cloudColors
                )
                val fogColor = if (isLight) Color(0xFF64748B) else Color(0xFFCBD5E1)
                val barStroke = s * 0.072f
                drawLine(
                    color = fogColor.copy(alpha = 0.90f),
                    start = Offset(s * 0.18f, s * 0.67f),
                    end = Offset(s * 0.82f, s * 0.67f),
                    strokeWidth = barStroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = fogColor.copy(alpha = 0.72f),
                    start = Offset(s * 0.12f, s * 0.79f),
                    end = Offset(s * 0.76f, s * 0.79f),
                    strokeWidth = barStroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = fogColor.copy(alpha = 0.56f),
                    start = Offset(s * 0.26f, s * 0.91f),
                    end = Offset(s * 0.86f, s * 0.91f),
                    strokeWidth = barStroke,
                    cap = StrokeCap.Round
                )
            }

            WeatherCondition.DRIZZLE -> {
                // Cloud with crisp, delicate light raindrops underneath
                drawSculptedCloud(
                    left = s * 0.10f,
                    top = s * 0.10f,
                    width = s * 0.80f,
                    height = s * 0.48f,
                    palette = cloudColors
                )
                drawTeardrop(Offset(s * 0.30f, s * 0.71f), s * 0.068f, rainLight)
                drawTeardrop(Offset(s * 0.51f, s * 0.79f), s * 0.068f, rainLight)
                drawTeardrop(Offset(s * 0.71f, s * 0.71f), s * 0.068f, rainLight)
            }

            WeatherCondition.SHOWERS -> {
                if (isDay) {
                    drawRadiantSun(
                        center = Offset(s * 0.72f, s * 0.25f),
                        coreRadius = s * 0.13f,
                        rayInner = s * 0.18f,
                        rayOuter = s * 0.24f,
                        strokeW = s * 0.044f
                    )
                }
                drawSculptedCloud(
                    left = s * 0.09f,
                    top = s * 0.14f,
                    width = s * 0.76f,
                    height = s * 0.46f,
                    palette = cloudColors
                )
                drawRainStreak(Offset(s * 0.30f, s * 0.67f), s * 0.18f, s * 0.068f, rainLight)
                drawRainStreak(Offset(s * 0.50f, s * 0.71f), s * 0.20f, s * 0.068f, rainBold)
                drawRainStreak(Offset(s * 0.69f, s * 0.67f), s * 0.18f, s * 0.068f, rainLight)
            }

            WeatherCondition.RAIN -> {
                drawSculptedCloud(
                    left = s * 0.10f,
                    top = s * 0.10f,
                    width = s * 0.80f,
                    height = s * 0.48f,
                    palette = cloudColors
                )
                drawRainStreak(Offset(s * 0.30f, s * 0.66f), s * 0.20f, s * 0.072f, rainBold)
                drawRainStreak(Offset(s * 0.51f, s * 0.69f), s * 0.22f, s * 0.072f, rainLight)
                drawRainStreak(Offset(s * 0.72f, s * 0.66f), s * 0.20f, s * 0.072f, rainBold)
            }

            WeatherCondition.HEAVY_RAIN -> {
                drawSculptedCloud(
                    left = s * 0.09f,
                    top = s * 0.08f,
                    width = s * 0.82f,
                    height = s * 0.48f,
                    palette = stormColors
                )
                drawRainStreak(Offset(s * 0.24f, s * 0.64f), s * 0.23f, s * 0.070f, rainBold)
                drawRainStreak(Offset(s * 0.42f, s * 0.68f), s * 0.24f, s * 0.070f, rainLight)
                drawRainStreak(Offset(s * 0.60f, s * 0.64f), s * 0.23f, s * 0.070f, rainBold)
                drawRainStreak(Offset(s * 0.77f, s * 0.68f), s * 0.22f, s * 0.070f, rainLight)
            }

            WeatherCondition.FREEZING_RAIN -> {
                drawSculptedCloud(
                    left = s * 0.10f,
                    top = s * 0.10f,
                    width = s * 0.80f,
                    height = s * 0.48f,
                    palette = cloudColors
                )
                drawRainStreak(Offset(s * 0.30f, s * 0.66f), s * 0.20f, s * 0.068f, rainBold)
                drawSnowflakeGlyph(Offset(s * 0.54f, s * 0.78f), s * 0.095f, snowColor)
                drawRainStreak(Offset(s * 0.74f, s * 0.66f), s * 0.18f, s * 0.068f, rainLight)
            }

            WeatherCondition.SNOW -> {
                drawSculptedCloud(
                    left = s * 0.10f,
                    top = s * 0.10f,
                    width = s * 0.80f,
                    height = s * 0.48f,
                    palette = cloudColors
                )
                drawSnowflakeGlyph(Offset(s * 0.30f, s * 0.73f), s * 0.088f, snowColor)
                drawSnowflakeGlyph(Offset(s * 0.51f, s * 0.83f), s * 0.092f, snowColor)
                drawSnowflakeGlyph(Offset(s * 0.72f, s * 0.73f), s * 0.088f, snowColor)
            }

            WeatherCondition.HEAVY_SNOW -> {
                drawSculptedCloud(
                    left = s * 0.09f,
                    top = s * 0.08f,
                    width = s * 0.82f,
                    height = s * 0.46f,
                    palette = stormColors
                )
                drawSnowflakeGlyph(Offset(s * 0.25f, s * 0.69f), s * 0.082f, snowColor)
                drawSnowflakeGlyph(Offset(s * 0.44f, s * 0.83f), s * 0.088f, snowColor)
                drawSnowflakeGlyph(Offset(s * 0.63f, s * 0.69f), s * 0.082f, snowColor)
                drawSnowflakeGlyph(Offset(s * 0.78f, s * 0.83f), s * 0.082f, snowColor)
            }

            WeatherCondition.THUNDERSTORM -> {
                drawSculptedCloud(
                    left = s * 0.09f,
                    top = s * 0.08f,
                    width = s * 0.82f,
                    height = s * 0.48f,
                    palette = stormColors
                )
                drawRainStreak(Offset(s * 0.25f, s * 0.65f), s * 0.18f, s * 0.062f, rainLight)
                drawRainStreak(Offset(s * 0.76f, s * 0.65f), s * 0.18f, s * 0.062f, rainLight)

                // Vivid golden lightning bolt centered below the storm cloud
                val bolt = Path().apply {
                    moveTo(s * 0.54f, s * 0.52f)
                    lineTo(s * 0.40f, s * 0.73f)
                    lineTo(s * 0.51f, s * 0.73f)
                    lineTo(s * 0.45f, s * 0.94f)
                    lineTo(s * 0.64f, s * 0.68f)
                    lineTo(s * 0.53f, s * 0.68f)
                    close()
                }
                drawPath(
                    path = bolt,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFE55C), Color(0xFFFF9F0A)),
                        startY = s * 0.52f,
                        endY = s * 0.94f
                    )
                )
            }
        }
    }
}

/**
 * Apple Weather-inspired Sunrise & Sunset horizon glyph with warm glowing half-sun dome,
 * subtle sun rays, crisp horizon bar, and centered upward (Sunrise) or downward (Sunset) arrow.
 */
@Composable
fun SunriseSunsetGlyph(
    isSunrise: Boolean,
    size: Dp = 26.dp,
    modifier: Modifier = Modifier
) {
    val isLight = LocalSkyPalette.current.isLightSurface
    val label = if (isSunrise) "Sunrise" else "Sunset"

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = label }
    ) {
        val s = this.size.minDimension
        val cx = s * 0.50f
        val horizonY = s * 0.79f
        val sunRadius = s * 0.175f
        val arrowColor = if (isLight) Color(0xFF334155) else Color(0xFFF1F5F9)
        val horizonColor = if (isLight) Color(0xFF64748B) else Color(0xFFD8E4F2)

        // Subtle warm glow behind the half-sun above the horizon
        clipRect(left = 0f, top = 0f, right = s, bottom = horizonY) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55FFD60A), Color.Transparent),
                    center = Offset(cx, horizonY),
                    radius = sunRadius * 1.95f
                ),
                radius = sunRadius * 1.95f,
                center = Offset(cx, horizonY)
            )

            // 4 crisp golden sun rays fanning out left & right so the arrow sits cleanly centered
            val rayAnglesDeg = listOf(-164.0, -134.0, -46.0, -16.0)
            val rayInner = sunRadius * 1.32f
            val rayOuter = sunRadius * 1.72f
            rayAnglesDeg.forEach { deg ->
                val rad = deg * PI / 180.0
                drawLine(
                    color = Color(0xFFFFC107),
                    start = Offset(cx + (cos(rad) * rayInner).toFloat(), horizonY + (sin(rad) * rayInner).toFloat()),
                    end = Offset(cx + (cos(rad) * rayOuter).toFloat(), horizonY + (sin(rad) * rayOuter).toFloat()),
                    strokeWidth = s * 0.062f,
                    cap = StrokeCap.Round
                )
            }

            // Glowing golden half-sun dome resting cleanly on the horizon
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFF176), Color(0xFFFFD60A), Color(0xFFFF9500)),
                    center = Offset(cx, horizonY - sunRadius * 0.25f),
                    radius = sunRadius * 1.15f
                ),
                radius = sunRadius,
                center = Offset(cx, horizonY)
            )
        }

        // Crisp horizontal horizon bar
        drawLine(
            color = horizonColor,
            start = Offset(s * 0.14f, horizonY + s * 0.03f),
            end = Offset(s * 0.86f, horizonY + s * 0.03f),
            strokeWidth = s * 0.072f,
            cap = StrokeCap.Round
        )

        // Centered vertical directional arrow above the sun dome (Up = Sunrise, Down = Sunset)
        val arrowTopY = s * 0.14f
        val arrowBotY = s * 0.43f
        val arrowStroke = s * 0.072f
        drawLine(
            color = arrowColor,
            start = Offset(cx, arrowTopY),
            end = Offset(cx, arrowBotY),
            strokeWidth = arrowStroke,
            cap = StrokeCap.Round
        )
        val headWing = s * 0.11f
        val chevron = Path().apply {
            if (isSunrise) {
                moveTo(cx - headWing, arrowTopY + headWing)
                lineTo(cx, arrowTopY)
                lineTo(cx + headWing, arrowTopY + headWing)
            } else {
                moveTo(cx - headWing, arrowBotY - headWing)
                lineTo(cx, arrowBotY)
                lineTo(cx + headWing, arrowBotY - headWing)
            }
        }
        drawPath(
            path = chevron,
            color = arrowColor,
            style = Stroke(width = arrowStroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

private data class CloudFillPalette(
    val topColor: Color,
    val bottomColor: Color,
    val outlineColor: Color?
)

private fun cloudPalette(isLight: Boolean, stormy: Boolean): CloudFillPalette {
    return when {
        stormy && isLight -> CloudFillPalette(
            topColor = Color(0xFF7B8FA6),
            bottomColor = Color(0xFF52667D),
            outlineColor = Color(0x280F172A)
        )
        stormy && !isLight -> CloudFillPalette(
            topColor = Color(0xFFCBD5E1),
            bottomColor = Color(0xFF8A9CB2),
            outlineColor = null
        )
        isLight -> CloudFillPalette(
            topColor = Color(0xFFBFD4EC),
            bottomColor = Color(0xFF8EA7C4),
            outlineColor = Color(0x260F172A)
        )
        else -> CloudFillPalette(
            topColor = Color(0xFFFFFFFF),
            bottomColor = Color(0xFFD6E4F3),
            outlineColor = null
        )
    }
}

private fun DrawScope.drawSculptedCloud(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    palette: CloudFillPalette
) {
    // Build a seamless, unified plump cloud silhouette using Path.combine(Union)
    val baseBar = Path().apply {
        val barH = height * 0.48f
        val barTop = top + height - barH
        addRoundRect(
            RoundRect(
                left = left,
                top = barTop,
                right = left + width,
                bottom = top + height,
                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
            )
        )
    }
    val leftPuff = Path().apply {
        val r = height * 0.34f
        val cx = left + width * 0.28f
        val cy = top + height * 0.56f
        addOval(Rect(cx - r, cy - r, cx + r, cy + r))
    }
    val crownPuff = Path().apply {
        val r = height * 0.42f
        val cx = left + width * 0.52f
        val cy = top + height * 0.42f
        addOval(Rect(cx - r, cy - r, cx + r, cy + r))
    }
    val rightPuff = Path().apply {
        val r = height * 0.31f
        val cx = left + width * 0.75f
        val cy = top + height * 0.59f
        addOval(Rect(cx - r, cy - r, cx + r, cy + r))
    }

    var unified = Path.combine(PathOperation.Union, baseBar, leftPuff)
    unified = Path.combine(PathOperation.Union, unified, crownPuff)
    unified = Path.combine(PathOperation.Union, unified, rightPuff)

    drawPath(
        path = unified,
        brush = Brush.verticalGradient(
            colors = listOf(palette.topColor, palette.bottomColor),
            startY = top,
            endY = top + height
        )
    )
    palette.outlineColor?.let { border ->
        drawPath(
            path = unified,
            color = border,
            style = Stroke(width = (height * 0.045f).coerceAtLeast(1f))
        )
    }
}

private fun DrawScope.drawRadiantSun(
    center: Offset,
    coreRadius: Float,
    rayInner: Float,
    rayOuter: Float,
    strokeW: Float
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x48FFD60A), Color.Transparent),
            center = center,
            radius = rayOuter * 1.25f
        ),
        radius = rayOuter * 1.25f,
        center = center
    )
    for (i in 0 until 8) {
        val rad = (i * 45.0) * PI / 180.0
        drawLine(
            color = Color(0xFFFFC107),
            start = Offset(
                center.x + (cos(rad) * rayInner).toFloat(),
                center.y + (sin(rad) * rayInner).toFloat()
            ),
            end = Offset(
                center.x + (cos(rad) * rayOuter).toFloat(),
                center.y + (sin(rad) * rayOuter).toFloat()
            ),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF59D), Color(0xFFFFD60A), Color(0xFFFF9500)),
            center = Offset(center.x - coreRadius * 0.22f, center.y - coreRadius * 0.22f),
            radius = coreRadius * 1.25f
        ),
        radius = coreRadius,
        center = center
    )
}

private fun DrawScope.drawCrescentMoon(
    center: Offset,
    radius: Float,
    isLight: Boolean
) {
    val fullDisk = Path().apply {
        addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
    }
    val cutCx = center.x + radius * 0.44f
    val cutCy = center.y - radius * 0.24f
    val cutR = radius * 0.86f
    val cutout = Path().apply {
        addOval(Rect(cutCx - cutR, cutCy - cutR, cutCx + cutR, cutCy + cutR))
    }
    val crescent = Path.combine(PathOperation.Difference, fullDisk, cutout)

    val colors = if (isLight) {
        listOf(Color(0xFF647FB8), Color(0xFF3E5890))
    } else {
        listOf(Color(0xFFF6FAFF), Color(0xFFC4DCFF))
    }
    drawPath(
        path = crescent,
        brush = Brush.linearGradient(
            colors = colors,
            start = Offset(center.x - radius, center.y - radius),
            end = Offset(center.x + radius, center.y + radius)
        )
    )
}

private fun DrawScope.drawSparkleStar(center: Offset, r: Float, isLight: Boolean) {
    val color = if (isLight) Color(0xFF647FB8) else Color(0xFFE6F0FF)
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        quadraticTo(center.x, center.y, center.x + r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + r)
        quadraticTo(center.x, center.y, center.x - r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - r)
        close()
    }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawTeardrop(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x + radius * 0.25f, center.y - radius * 1.45f)
        cubicTo(
            center.x + radius * 0.95f, center.y - radius * 0.20f,
            center.x + radius * 0.95f, center.y + radius * 0.95f,
            center.x - radius * 0.05f, center.y + radius * 0.95f
        )
        cubicTo(
            center.x - radius * 1.00f, center.y + radius * 0.95f,
            center.x - radius * 0.95f, center.y - radius * 0.15f,
            center.x + radius * 0.25f, center.y - radius * 1.45f
        )
        close()
    }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawRainStreak(topStart: Offset, length: Float, strokeW: Float, color: Color) {
    drawLine(
        color = color,
        start = topStart,
        end = Offset(topStart.x - length * 0.34f, topStart.y + length),
        strokeWidth = strokeW,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawSnowflakeGlyph(center: Offset, radius: Float, color: Color) {
    val strokeW = (radius * 0.34f).coerceAtLeast(1.4f)
    for (i in 0 until 3) {
        val rad = (i * 60.0 + 30.0) * PI / 180.0
        val dx = (cos(rad) * radius).toFloat()
        val dy = (sin(rad) * radius).toFloat()
        drawLine(
            color = color,
            start = Offset(center.x - dx, center.y - dy),
            end = Offset(center.x + dx, center.y + dy),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawWindSymbol(s: Float, isLight: Boolean) {
    val strokeW = (s * 0.085f).coerceAtLeast(1.8f)
    val windBrush = Brush.horizontalGradient(
        colors = if (isLight) {
            listOf(Color(0xFF475569), Color(0xFF0284C7))
        } else {
            listOf(Color(0xFFE2E8F0), Color(0xFF7DD3FC))
        },
        startX = s * 0.08f,
        endX = s * 0.92f
    )
    val style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)

    // Upper curling breeze line
    val topPath = Path().apply {
        moveTo(s * 0.14f, s * 0.34f)
        lineTo(s * 0.62f, s * 0.34f)
        cubicTo(
            s * 0.74f, s * 0.34f,
            s * 0.76f, s * 0.18f,
            s * 0.64f, s * 0.18f
        )
        cubicTo(
            s * 0.56f, s * 0.18f,
            s * 0.55f, s * 0.25f,
            s * 0.59f, s * 0.27f
        )
    }
    drawPath(topPath, brush = windBrush, style = style)

    // Middle main curling gust line
    val midPath = Path().apply {
        moveTo(s * 0.10f, s * 0.52f)
        lineTo(s * 0.78f, s * 0.52f)
        cubicTo(
            s * 0.91f, s * 0.52f,
            s * 0.91f, s * 0.36f,
            s * 0.78f, s * 0.36f
        )
        cubicTo(
            s * 0.70f, s * 0.36f,
            s * 0.69f, s * 0.43f,
            s * 0.73f, s * 0.45f
        )
    }
    drawPath(midPath, brush = windBrush, style = style)

    // Lower downward curling gust line
    val botPath = Path().apply {
        moveTo(s * 0.22f, s * 0.69f)
        lineTo(s * 0.62f, s * 0.69f)
        cubicTo(
            s * 0.74f, s * 0.69f,
            s * 0.74f, s * 0.84f,
            s * 0.62f, s * 0.84f
        )
        cubicTo(
            s * 0.55f, s * 0.84f,
            s * 0.54f, s * 0.78f,
            s * 0.58f, s * 0.76f
        )
    }
    drawPath(botPath, brush = windBrush, style = style)
}
