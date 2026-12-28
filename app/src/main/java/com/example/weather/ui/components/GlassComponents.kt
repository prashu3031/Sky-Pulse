package com.example.weather.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AqiGood
import com.example.ui.theme.AqiHazardous
import com.example.ui.theme.AqiModerate
import com.example.ui.theme.AqiSensitive
import com.example.ui.theme.AqiUnhealthy
import com.example.ui.theme.AqiVeryUnhealthy
import com.example.ui.theme.LocalSkyPalette
import com.example.ui.theme.ResolvedThemeStyle
import com.example.ui.theme.TempCool
import com.example.ui.theme.TempExtreme
import com.example.ui.theme.TempFreeze
import com.example.ui.theme.TempHot
import com.example.ui.theme.TempMild
import com.example.ui.theme.TempWarm
import com.example.weather.model.Minutely15Point
import com.example.weather.model.WeatherCondition
import com.example.weather.model.WeatherFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * GPU-only tactile press spring applied to interactive cards, buttons, and pills.
 * Uses the caller's MutableInteractionSource so Material ripples continue working normally.
 */
fun Modifier.pressSpringScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.968f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.62f,
            stiffness = 520f
        ),
        label = "press_spring_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun WeatherGlassCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    titleIcon: ImageVector? = null,
    trailingHeader: (@Composable () -> Unit)? = null,
    cornerRadius: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    tintOverlay: Brush? = null,
    isHighlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalSkyPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val baseModifier = if (onClick != null) {
        modifier.pressSpringScale(interactionSource, pressedScale = 0.975f)
    } else {
        modifier
    }

    val surfaceModifier = when (palette.style) {
        ResolvedThemeStyle.LIGHT -> baseModifier
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = Color(0x1F0F2B4D),
                spotColor = Color(0x180F2B4D)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.cardBgTop, palette.cardBg)
                )
            )
            .let { if (tintOverlay != null) it.background(tintOverlay) else it }
            .border(
                width = if (isHighlighted) 1.5.dp else 1.dp,
                brush = Brush.linearGradient(
                    if (isHighlighted) listOf(palette.accent.copy(alpha = 0.72f), palette.cardBorder)
                    else listOf(palette.cardBorder, palette.cardBorderSecondary)
                ),
                shape = shape
            )

        ResolvedThemeStyle.DARK -> baseModifier
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = Color(0x3D000000),
                spotColor = Color(0x33000000)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(listOf(palette.cardBgTop, palette.cardBg))
            )
            .let { if (tintOverlay != null) it.background(tintOverlay) else it }
            .border(
                width = if (isHighlighted) 1.4.dp else 0.9.dp,
                brush = Brush.linearGradient(
                    if (isHighlighted) listOf(Color(0xB8FFFFFF), Color(0x44FFFFFF))
                    else listOf(palette.cardBorder, palette.cardBorderSecondary)
                ),
                shape = shape
            )

        ResolvedThemeStyle.LIQUID_GLASS -> baseModifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0x38FFFFFF),
                        palette.cardBg,
                        Color(0x2E071426)
                    )
                )
            )
            .let { if (tintOverlay != null) it.background(tintOverlay) else it }
            .border(
                width = if (isHighlighted) 1.4.dp else 1.1.dp,
                brush = Brush.linearGradient(
                    colors = if (isHighlighted) {
                        listOf(
                            Color(0xD8FFFFFF),
                            Color(0x70FFFFFF),
                            Color(0xB8FFFFFF)
                        )
                    } else {
                        listOf(
                            palette.cardBorder,
                            Color(0x2EFFFFFF),
                            palette.cardBorderSecondary,
                            Color(0x40FFFFFF)
                        )
                    }
                ),
                shape = shape
            )
    }

    Column(
        modifier = surfaceModifier
            .let {
                if (onClick != null) {
                    it.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onClick
                    )
                } else it
            }
            .padding(contentPadding)
    ) {
        if (title != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (titleIcon != null) {
                        Icon(
                            imageVector = titleIcon,
                            contentDescription = null,
                            tint = palette.onSkySecondary.copy(alpha = 0.88f),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.onSkySecondary.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                if (trailingHeader != null) {
                    trailingHeader()
                }
            }
        }
        content()
    }
}

/**
 * Shared circular frosted-glass top-bar icon button matching the Home screen's Locate & Refresh buttons.
 * Preserves a full 48.dp interactive touch target while rendering a sleek 36.dp glass circle.
 */
@Composable
fun GlassCircleIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    tint: Color? = null
) {
    val palette = LocalSkyPalette.current
    val resolvedTint = tint ?: palette.onSkyPrimary
    val interactionSource = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .pressSpringScale(interactionSource, pressedScale = 0.88f)
                .size(36.dp)
                .clip(CircleShape)
                .background(palette.chipBg)
                .border(0.9.dp, palette.cardBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = resolvedTint,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = resolvedTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Shared capsule frosted-glass pill matching the Home screen's status pill and toggle controls.
 */
@Composable
fun GlassActionPill(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    leadingDotColor: Color? = null,
    isActive: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val palette = LocalSkyPalette.current
    val bgColor = if (isActive) palette.chipActiveBg else palette.chipBg
    val borderBrush = if (isActive && palette.style == ResolvedThemeStyle.LIQUID_GLASS) {
        Brush.linearGradient(listOf(Color(0xD8FFFFFF), Color(0x66FFFFFF), Color(0xA8FFFFFF)))
    } else if (isActive && palette.isLightSurface) {
        Brush.linearGradient(listOf(palette.accent.copy(alpha = 0.7f), palette.accent.copy(alpha = 0.4f)))
    } else {
        Brush.linearGradient(listOf(palette.cardBorder, palette.cardBorderSecondary, palette.cardBorder.copy(alpha = 0.55f)))
    }
    val contentColor = if (isActive) palette.onSkyPrimary else palette.onSkySecondary.copy(alpha = 0.92f)
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .let { if (onClick != null) it.pressSpringScale(interactionSource, pressedScale = 0.94f) else it }
            .heightIn(min = if (onClick != null) 38.dp else 32.dp)
            .clip(CircleShape)
            .background(bgColor)
            .border(if (isActive) 1.1.dp else 0.85.dp, borderBrush, CircleShape)
            .let {
                if (onClick != null) {
                    it.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        role = Role.Button,
                        onClick = onClick
                    )
                } else it
            }
            .padding(horizontal = 13.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (leadingDotColor != null) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(leadingDotColor)
            )
        }
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold
            ),
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
fun WeatherConditionIcon(
    condition: WeatherCondition,
    isDay: Boolean = true,
    size: Dp = 24.dp,
    windSpeedKmh: Double? = null,
    modifier: Modifier = Modifier
) {
    ModernWeatherIcon(
        condition = condition,
        isDay = isDay,
        size = size,
        windSpeedKmh = windSpeedKmh,
        modifier = modifier
    )
}

fun temperatureColor(tempC: Double): Color = when {
    tempC <= 0.0 -> TempFreeze
    tempC <= 10.0 -> TempCool
    tempC <= 19.0 -> TempMild
    tempC <= 26.0 -> TempWarm
    tempC <= 33.0 -> TempHot
    else -> TempExtreme
}

@Composable
fun TemperatureRangeBar(
    dayMinC: Double,
    dayMaxC: Double,
    globalMinC: Double,
    globalMaxC: Double,
    currentTempC: Double? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val span = (globalMaxC - globalMinC).coerceAtLeast(1.0)
    val targetStart = ((dayMinC - globalMinC) / span).toFloat().coerceIn(0f, 1f)
    val targetEnd = ((dayMaxC - globalMinC) / span).toFloat().coerceIn(targetStart + 0.06f, 1f)
    val barSpring = remember { spring<Float>(dampingRatio = 0.78f, stiffness = 280f) }
    val startFracState = animateFloatAsState(
        targetValue = targetStart,
        animationSpec = barSpring,
        label = "temp_bar_start"
    )
    val endFracState = animateFloatAsState(
        targetValue = targetEnd,
        animationSpec = barSpring,
        label = "temp_bar_end"
    )
    val curFracState = animateFloatAsState(
        targetValue = if (currentTempC != null) ((currentTempC - globalMinC) / span).toFloat().coerceIn(0.03f, 0.97f) else 0f,
        animationSpec = barSpring,
        label = "temp_bar_current"
    )
    val showCurrentDot = currentTempC != null
    val startColor = temperatureColor(dayMinC)
    val midColor = temperatureColor((dayMinC + dayMaxC) / 2.0)
    val endColor = temperatureColor(dayMaxC)
    val trackColor = palette.trackBg
    val dotOuter = if (palette.isLightSurface) Color(0xFF0E1726) else Color(0x55000000)

    Canvas(
        modifier = modifier
            .height(8.dp)
            .fillMaxWidth()
    ) {
        val barH = size.height * 0.65f
        val topY = (size.height - barH) / 2f
        val r = CornerRadius(barH / 2f, barH / 2f)

        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, topY),
            size = Size(size.width, barH),
            cornerRadius = r
        )

        val leftX = size.width * startFracState.value
        val rightX = size.width * endFracState.value
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(startColor, midColor, endColor),
                startX = leftX,
                endX = rightX.coerceAtLeast(leftX + 10f)
            ),
            topLeft = Offset(leftX, topY),
            size = Size((rightX - leftX).coerceAtLeast(barH), barH),
            cornerRadius = r
        )

        if (showCurrentDot) {
            val cx = size.width * curFracState.value
            val cy = size.height / 2f
            drawCircle(color = dotOuter, radius = size.height * 0.62f, center = Offset(cx, cy))
            drawCircle(color = Color.White, radius = size.height * 0.46f, center = Offset(cx, cy))
        }
    }
}

@Composable
fun AqiSpectrumBar(usAqi: Int, modifier: Modifier = Modifier) {
    val dotOuter = if (LocalSkyPalette.current.isLightSurface) Color(0xFF0E1726) else Color(0x55000000)
    val fracState = animateFloatAsState(
        targetValue = (usAqi / 300f).coerceIn(0.02f, 0.98f),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 280f),
        label = "aqi_bar_frac"
    )
    Canvas(modifier = modifier.fillMaxWidth().height(8.dp)) {
        val barH = size.height * 0.7f
        val topY = (size.height - barH) / 2f
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(AqiGood, AqiModerate, AqiSensitive, AqiUnhealthy, AqiVeryUnhealthy, AqiHazardous)
            ),
            topLeft = Offset(0f, topY),
            size = Size(size.width, barH),
            cornerRadius = CornerRadius(barH / 2f, barH / 2f)
        )
        val cx = size.width * fracState.value
        drawCircle(dotOuter, radius = size.height * 0.65f, center = Offset(cx, size.height / 2f))
        drawCircle(Color.White, radius = size.height * 0.48f, center = Offset(cx, size.height / 2f))
    }
}

@Composable
fun UvSpectrumBar(uvIndex: Double, modifier: Modifier = Modifier) {
    val dotOuter = if (LocalSkyPalette.current.isLightSurface) Color(0xFF0E1726) else Color(0x55000000)
    val fracState = animateFloatAsState(
        targetValue = (uvIndex / 11.5).toFloat().coerceIn(0.02f, 0.98f),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 280f),
        label = "uv_bar_frac"
    )
    Canvas(modifier = modifier.fillMaxWidth().height(8.dp)) {
        val barH = size.height * 0.7f
        val topY = (size.height - barH) / 2f
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFF34D399), Color(0xFFFACC15), Color(0xFFFB923C), Color(0xFFEF4444), Color(0xFFA855F7))
            ),
            topLeft = Offset(0f, topY),
            size = Size(size.width, barH),
            cornerRadius = CornerRadius(barH / 2f, barH / 2f)
        )
        val cx = size.width * fracState.value
        drawCircle(dotOuter, radius = size.height * 0.65f, center = Offset(cx, size.height / 2f))
        drawCircle(Color.White, radius = size.height * 0.48f, center = Offset(cx, size.height / 2f))
    }
}

@Composable
fun WindCompassDial(
    windDirectionDeg: Int,
    windSpeedText: String,
    modifier: Modifier = Modifier,
    dialSize: Dp = 96.dp
) {
    val palette = LocalSkyPalette.current
    val tickBase = palette.onSkyPrimary
    Box(modifier = modifier.size(dialSize), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(dialSize)) {
            val radius = size.minDimension * 0.43f
            val center = Offset(size.width / 2f, size.height / 2f)

            for (deg in 0 until 360 step 15) {
                val rad = (deg - 90) * PI / 180.0
                val isCardinal = deg % 90 == 0
                val innerR = radius * if (isCardinal) 0.82f else 0.89f
                drawLine(
                    color = tickBase.copy(alpha = if (isCardinal) 0.65f else 0.22f),
                    start = Offset(center.x + (cos(rad) * innerR).toFloat(), center.y + (sin(rad) * innerR).toFloat()),
                    end = Offset(center.x + (cos(rad) * radius).toFloat(), center.y + (sin(rad) * radius).toFloat()),
                    strokeWidth = if (isCardinal) 2.5f else 1.2f,
                    cap = StrokeCap.Round
                )
            }

            val dirRad = (windDirectionDeg - 90) * PI / 180.0
            val tip = Offset(
                center.x + (cos(dirRad) * radius * 0.76f).toFloat(),
                center.y + (sin(dirRad) * radius * 0.76f).toFloat()
            )
            val tail = Offset(
                center.x - (cos(dirRad) * radius * 0.62f).toFloat(),
                center.y - (sin(dirRad) * radius * 0.62f).toFloat()
            )
            drawLine(color = palette.accent, start = tail, end = tip, strokeWidth = 3.2f, cap = StrokeCap.Round)
            drawCircle(color = palette.accent, radius = 5.5f, center = tip)
            drawCircle(color = palette.chipBg, radius = radius * 0.44f, center = center)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = windSpeedText,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.onSkyPrimary
            )
            Text(
                text = WeatherFormatter.compassDirection(windDirectionDeg),
                style = MaterialTheme.typography.labelSmall,
                color = palette.onSkySecondary
            )
        }
    }
}

@Composable
fun SolarPathArc(
    nowIso: String,
    sunriseIso: String,
    sunsetIso: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val nowMin = WeatherFormatter.isoToMinutesOfDay(nowIso) ?: 720
    val riseMin = WeatherFormatter.isoToMinutesOfDay(sunriseIso) ?: 390
    val setMin = WeatherFormatter.isoToMinutesOfDay(sunsetIso) ?: 1110
    val daylightSpan = (setMin - riseMin).coerceAtLeast(1)
    val sunProgress = ((nowMin - riseMin).toFloat() / daylightSpan.toFloat()).coerceIn(0f, 1f)
    val isDaylight = nowMin in riseMin..setMin
    val horizonColor = palette.onSkySecondary.copy(alpha = 0.30f)

    Canvas(modifier = modifier.fillMaxWidth().height(54.dp)) {
        val w = size.width
        val h = size.height
        val horizonY = h * 0.74f

        drawLine(
            color = horizonColor,
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = 1.6f
        )

        val path = Path()
        val steps = 40
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = w * 0.06f + t * w * 0.88f
            val y = horizonY - sin(t * PI).toFloat() * (h * 0.58f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFFF59E0B), Color(0xFFFFD166), Color(0xFFFF7A59))
            ),
            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
        )

        val sx = w * 0.06f + sunProgress * w * 0.88f
        val sy = if (isDaylight) horizonY - sin(sunProgress * PI).toFloat() * (h * 0.58f) else horizonY + 6f
        drawCircle(
            color = if (isDaylight) Color(0x55F59E0B) else Color(0x446495ED),
            radius = 12f,
            center = Offset(sx, sy)
        )
        drawCircle(
            color = if (isDaylight) Color(0xFFF59E0B) else Color(0xFF6495ED),
            radius = 6f,
            center = Offset(sx, sy)
        )
    }
}

@Composable
fun NextHourPrecipitationMiniChart(
    minutely15: List<Minutely15Point>,
    use24Hour: Boolean,
    currentPrecipitationMm: Double = 0.0,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val points = minutely15.take(6)
    if (points.isEmpty()) {
        Text(
            text = "15-minute precipitation forecast data is currently unavailable for this location.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.onSkySecondary
        )
        return
    }
    val maxMm = (points.maxOfOrNull { it.precipitationMm } ?: 0.0).coerceAtLeast(1.5)
    val totalNextHour = points.take(4).sumOf { it.precipitationMm }

    Column(modifier = modifier.fillMaxWidth()) {
        val statusText = when {
            totalNextHour > 0.05 ->
                "Model forecast: ${String.format("%.1f", totalNextHour)} mm expected over the next 60 min"
            currentPrecipitationMm >= 0.1 ->
                "Light rain nearby; tapering off over the next hour"
            else ->
                "No precipitation forecast in the next 60 minutes"
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = palette.onSkySecondary
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(54.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            points.forEachIndexed { idx, pt ->
                val heightFrac = (pt.precipitationMm / maxMm).toFloat().coerceIn(0.08f, 1f)
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height((34.dp * heightFrac).coerceAtLeast(4.dp))
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(
                                if (pt.precipitationMm > 0.05) Color(0xFF0EA5E9)
                                else palette.trackBg
                            )
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (idx == 0) "Now" else "+${idx * 15}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.onSkySecondary.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
fun WeatherLoadingSkeleton(modifier: Modifier = Modifier) {
    val palette = LocalSkyPalette.current
    val shimmerBase = if (palette.isLightSurface) Color(0xFFCBD8E8) else Color.White
    val infinite = rememberInfiniteTransition(label = "skeleton_shimmer")
    val alpha by infinite.animateFloat(
        initialValue = 0.18f,
        targetValue = 0.36f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Reverse),
        label = "shimmer_alpha"
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(Modifier.width(160.dp).height(26.dp).clip(RoundedCornerShape(13.dp)).background(shimmerBase.copy(alpha = alpha)))
        Box(Modifier.width(120.dp).height(78.dp).clip(RoundedCornerShape(24.dp)).background(shimmerBase.copy(alpha = alpha)))
        Box(Modifier.width(210.dp).height(18.dp).clip(RoundedCornerShape(9.dp)).background(shimmerBase.copy(alpha = alpha)))
        Spacer(Modifier.height(12.dp))
        repeat(3) {
            Box(Modifier.fillMaxWidth().height(if (it == 0) 130.dp else 104.dp).clip(RoundedCornerShape(22.dp)).background(shimmerBase.copy(alpha = alpha)))
        }
    }
}
