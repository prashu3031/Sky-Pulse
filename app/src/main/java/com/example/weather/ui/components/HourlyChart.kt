package com.example.weather.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.model.HourlyForecastPoint
import com.example.weather.model.TempUnit
import com.example.weather.model.WeatherFormatter
import com.example.weather.model.WindUnit
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import kotlin.math.max
import kotlin.math.roundToInt

enum class HourlyChartMode(val label: String) {
    TEMPERATURE("Temp"),
    PRECIPITATION("Precip"),
    WIND("Wind")
}

@Composable
fun InteractiveHourlyChart(
    hourly: List<HourlyForecastPoint>,
    sunriseIso: String,
    sunsetIso: String,
    tempUnit: TempUnit,
    windUnit: WindUnit,
    use24Hour: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    val points = remember(hourly) { hourly.take(24) }
    if (points.isEmpty()) return

    var chartMode by remember { mutableStateOf(HourlyChartMode.TEMPERATURE) }
    var selectedIdx by remember { mutableIntStateOf(0) }
    var isDragging by remember { mutableStateOf(false) }
    val safeIdx = selectedIdx.coerceIn(0, points.lastIndex)
    val selected = points[safeIdx]

    val animatedCursorIdx by animateFloatAsState(
        targetValue = safeIdx.toFloat(),
        animationSpec = if (isDragging) {
            spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
        } else {
            spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
        },
        label = "chart_cursor_index"
    )

    val sunriseHour = remember(sunriseIso) { sunriseIso.substringAfter("T", "").take(2).toIntOrNull() }
    val sunsetHour = remember(sunsetIso) { sunsetIso.substringAfter("T", "").take(2).toIntOrNull() }

    Column(modifier = modifier.fillMaxWidth()) {
        // Mode switcher pills + sunrise/sunset legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.chipBg)
                    .border(0.6.dp, palette.cardBorderSecondary, RoundedCornerShape(14.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                HourlyChartMode.entries.forEach { mode ->
                    val active = chartMode == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (active) palette.chipActiveBg else Color.Transparent)
                            .clickable {
                                if (!active) haptics.confirm()
                                chartMode = mode
                            }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                            .testTag("chart_mode_${mode.name.lowercase()}")
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (active) palette.onSkyPrimary else palette.onSkySecondary.copy(alpha = 0.80f),
                            maxLines = 1
                        )
                    }
                }
            }

            // Sunrise/Sunset legend hint
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WbTwilight,
                    contentDescription = "Sunrise and sunset markers",
                    tint = Color(0xFFF59E0B),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "${WeatherFormatter.formatIsoClock(sunriseIso, use24Hour)} / ${WeatherFormatter.formatIsoClock(sunsetIso, use24Hour)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.onSkySecondary.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Selected hour callout pill (always displays exact Temp, Feels-Like, Precip %, and Wind Speed)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.chipBg)
                .border(0.6.dp, palette.cardBorderSecondary, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    WeatherConditionIcon(selected.condition, selected.isDay, size = 28.dp, windSpeedKmh = selected.windSpeedKmh)
                    Column {
                        Text(
                            text = if (safeIdx == 0) "Now • ${selected.condition.label}"
                            else "${WeatherFormatter.formatIsoHourShort(selected.timeIso, use24Hour)} • ${selected.condition.label}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.onSkyPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Drag graph to inspect any hour • UV ${selected.uvIndex.roundToInt()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onSkySecondary.copy(alpha = 0.80f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                val (primaryReadout, primaryColor) = when (chartMode) {
                    HourlyChartMode.TEMPERATURE -> WeatherFormatter.formatTemp(selected.temperatureC, tempUnit, true) to palette.onSkyPrimary
                    HourlyChartMode.PRECIPITATION -> "${selected.precipProbabilityPct}%" to Color(0xFF38BDF8)
                    HourlyChartMode.WIND -> WeatherFormatter.formatWind(selected.windSpeedKmh, windUnit) to Color(0xFF2DD4BF)
                }
                Text(
                    text = primaryReadout,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = primaryColor,
                    maxLines = 1
                )
            }

            // Compact inline metrics strip for exact selected-hour readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartReadoutStat(
                    icon = Icons.Rounded.DeviceThermostat,
                    tint = Color(0xFFFBBF24),
                    text = "Temp ${WeatherFormatter.formatTemp(selected.temperatureC, tempUnit, true)}"
                )
                ChartReadoutStat(
                    icon = null,
                    tint = Color(0xFFFDBA74),
                    text = "Feels ${WeatherFormatter.formatTemp(selected.feelsLikeC, tempUnit, true)}"
                )
                ChartReadoutStat(
                    icon = Icons.Rounded.WaterDrop,
                    tint = Color(0xFF38BDF8),
                    text = "${selected.precipProbabilityPct}%"
                )
                ChartReadoutStat(
                    icon = Icons.Rounded.Air,
                    tint = Color(0xFF2DD4BF),
                    text = WeatherFormatter.formatWind(selected.windSpeedKmh, windUnit)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        val gridLineColor = palette.divider
        val selectionDotRing = if (palette.isLightSurface) palette.accent else Color.White

        // Smooth animated transition between chart types with draggable cursor
        AnimatedContent(
            targetState = chartMode,
            transitionSpec = {
                fadeIn(tween(240)) togetherWith fadeOut(tween(180))
            },
            label = "hourly_chart_mode"
        ) { activeMode ->
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .testTag("hourly_interactive_chart")
                    .pointerInput(points.size) {
                        detectTapGestures { offset ->
                            val step = size.width.toFloat() / (points.size - 1).coerceAtLeast(1)
                            val tapped = (offset.x / step).roundToInt().coerceIn(0, points.lastIndex)
                            if (tapped != selectedIdx) {
                                haptics.tick()
                                selectedIdx = tapped
                            }
                        }
                    }
                    .pointerInput(points.size) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                val step = size.width.toFloat() / (points.size - 1).coerceAtLeast(1)
                                val idx = (offset.x / step).roundToInt().coerceIn(0, points.lastIndex)
                                if (idx != selectedIdx) {
                                    haptics.tick()
                                    selectedIdx = idx
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val step = size.width.toFloat() / (points.size - 1).coerceAtLeast(1)
                                val idx = (change.position.x / step).roundToInt().coerceIn(0, points.lastIndex)
                                if (idx != selectedIdx) {
                                    haptics.tick()
                                    selectedIdx = idx
                                }
                            },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                val padTop = 20f
                val padBottom = 22f
                val chartH = h - padTop - padBottom
                val stepX = w / (points.size - 1).coerceAtLeast(1)

                // Subtle horizontal grid lines
                for (g in 0..3) {
                    val y = padTop + chartH * (g / 3f)
                    drawLine(
                        color = gridLineColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.1f
                    )
                }

                // Sunrise & Sunset vertical dashed markers
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                points.forEachIndexed { idx, pt ->
                    val hr = pt.timeIso.substringAfter("T", "").take(2).toIntOrNull()
                    if (hr != null && (hr == sunriseHour || hr == sunsetHour)) {
                        val mx = idx * stepX
                        val markerColor = if (hr == sunriseHour) Color(0xFFF59E0B) else Color(0xFFFF7A59)
                        drawLine(
                            color = markerColor.copy(alpha = 0.65f),
                            start = Offset(mx, padTop),
                            end = Offset(mx, h - padBottom),
                            strokeWidth = 2.0f,
                            pathEffect = dash
                        )
                        drawCircle(color = markerColor, radius = 5.5f, center = Offset(mx, padTop))
                        drawCircle(color = Color.White, radius = 2.2f, center = Offset(mx, padTop))
                    }
                }

                val cursorX = animatedCursorIdx.coerceIn(0f, points.lastIndex.toFloat()) * stepX

                when (activeMode) {
                    HourlyChartMode.TEMPERATURE -> {
                        val temps = points.map { WeatherFormatter.convertTempNumber(it.temperatureC, tempUnit) }
                        val feels = points.map { WeatherFormatter.convertTempNumber(it.feelsLikeC, tempUnit) }
                        val minT = (minOf(temps.minOrNull() ?: 0.0, feels.minOrNull() ?: 0.0)) - 2.0
                        val maxT = (maxOf(temps.maxOrNull() ?: 30.0, feels.maxOrNull() ?: 30.0)) + 2.0
                        val span = (maxT - minT).coerceAtLeast(4.0)

                        val coords = temps.mapIndexed { idx, t ->
                            Offset(idx * stepX, padTop + chartH * (1f - ((t - minT) / span).toFloat()))
                        }
                        val feelsCoords = feels.mapIndexed { idx, t ->
                            Offset(idx * stepX, padTop + chartH * (1f - ((t - minT) / span).toFloat()))
                        }

                        // Dashed feels-like curve overlay
                        val feelsPath = Path().apply {
                            moveTo(feelsCoords.first().x, feelsCoords.first().y)
                            for (i in 0 until feelsCoords.lastIndex) {
                                val p0 = feelsCoords[i]
                                val p1 = feelsCoords[i + 1]
                                val cx = (p0.x + p1.x) / 2f
                                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                            }
                        }
                        drawPath(
                            path = feelsPath,
                            color = Color(0xFFFDBA74).copy(alpha = 0.72f),
                            style = Stroke(width = 2.6f, cap = StrokeCap.Round, pathEffect = dash)
                        )

                        // Primary temperature spline + gradient area fill
                        val linePath = Path().apply {
                            moveTo(coords.first().x, coords.first().y)
                            for (i in 0 until coords.lastIndex) {
                                val p0 = coords[i]
                                val p1 = coords[i + 1]
                                val cx = (p0.x + p1.x) / 2f
                                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                            }
                        }
                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(coords.last().x, h - padBottom)
                            lineTo(coords.first().x, h - padBottom)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0x55F59E0B), Color(0x220EA5E9), Color.Transparent),
                                startY = padTop,
                                endY = h - padBottom
                            )
                        )
                        drawPath(
                            path = linePath,
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color(0xFF0EA5E9), Color(0xFFF59E0B), Color(0xFFFF6B4A))
                            ),
                            style = Stroke(width = 5f, cap = StrokeCap.Round)
                        )

                        val sel = coords[safeIdx]
                        drawLine(
                            color = selectionDotRing.copy(alpha = 0.58f),
                            start = Offset(cursorX, padTop),
                            end = Offset(cursorX, h - padBottom),
                            strokeWidth = 2f
                        )
                        drawCircle(selectionDotRing.copy(alpha = 0.30f), radius = 15f, center = Offset(cursorX, sel.y))
                        drawCircle(selectionDotRing, radius = 6.5f, center = Offset(cursorX, sel.y))
                        drawCircle(Color(0xFFF59E0B), radius = 3.2f, center = Offset(cursorX, sel.y))
                    }

                    HourlyChartMode.PRECIPITATION -> {
                        val barW = (stepX * 0.56f).coerceIn(6f, 22f)
                        val coords = points.mapIndexed { idx, pt ->
                            val x = idx * stepX
                            val probFrac = (pt.precipProbabilityPct / 100f).coerceIn(0.04f, 1f)
                            val topY = padTop + chartH * (1f - probFrac)
                            val isSelected = idx == safeIdx
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = if (isSelected) listOf(Color(0xFF38BDF8), Color(0xFF0284C7))
                                    else listOf(Color(0xBB38BDF8), Color(0x4D2979FF)),
                                    startY = topY,
                                    endY = h - padBottom
                                ),
                                topLeft = Offset((x - barW / 2f).coerceAtLeast(0f), topY),
                                size = Size(barW, (h - padBottom - topY).coerceAtLeast(4f)),
                                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                            )
                            Offset(x, topY)
                        }
                        val sel = coords[safeIdx]
                        drawLine(
                            color = selectionDotRing.copy(alpha = 0.45f),
                            start = Offset(cursorX, padTop),
                            end = Offset(cursorX, h - padBottom),
                            strokeWidth = 2f
                        )
                        drawCircle(selectionDotRing.copy(alpha = 0.32f), radius = 13f, center = Offset(cursorX, sel.y))
                        drawCircle(selectionDotRing, radius = 6f, center = Offset(cursorX, sel.y))
                    }

                    HourlyChartMode.WIND -> {
                        val factor = if (windUnit == WindUnit.MPH) 0.621371 else 1.0
                        val speeds = points.map { it.windSpeedKmh * factor }
                        val maxSpd = max(18.0, (speeds.maxOrNull() ?: 12.0) * 1.25)
                        val coords = speeds.mapIndexed { idx, s ->
                            val frac = (s / maxSpd).toFloat().coerceIn(0.04f, 1f)
                            Offset(idx * stepX, padTop + chartH * (1f - frac))
                        }

                        val linePath = Path().apply {
                            moveTo(coords.first().x, coords.first().y)
                            for (i in 0 until coords.lastIndex) {
                                val p0 = coords[i]
                                val p1 = coords[i + 1]
                                val cx = (p0.x + p1.x) / 2f
                                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                            }
                        }
                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(coords.last().x, h - padBottom)
                            lineTo(coords.first().x, h - padBottom)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0x552DD4BF), Color(0x180EA5E9), Color.Transparent),
                                startY = padTop,
                                endY = h - padBottom
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = Color(0xFF2DD4BF),
                            style = Stroke(width = 4.6f, cap = StrokeCap.Round)
                        )

                        val sel = coords[safeIdx]
                        drawLine(
                            color = selectionDotRing.copy(alpha = 0.55f),
                            start = Offset(cursorX, padTop),
                            end = Offset(cursorX, h - padBottom),
                            strokeWidth = 2f
                        )
                        drawCircle(selectionDotRing.copy(alpha = 0.30f), radius = 14f, center = Offset(cursorX, sel.y))
                        drawCircle(selectionDotRing, radius = 6.5f, center = Offset(cursorX, sel.y))
                        drawCircle(Color(0xFF2DD4BF), radius = 3.2f, center = Offset(cursorX, sel.y))
                    }
                }
            }
        }

        // X-axis time ticks (every 4 hours)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf(0, 4, 8, 12, 16, 20, 23).forEach { idx ->
                val pt = points.getOrNull(idx)
                if (pt != null) {
                    Text(
                        text = if (idx == 0) "Now" else WeatherFormatter.formatIsoHourShort(pt.timeIso, use24Hour),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (idx == safeIdx) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (idx == safeIdx) palette.onSkyPrimary else palette.onSkySecondary.copy(alpha = 0.76f)
                    )
                }
            }
        }

        if (chartMode == HourlyChartMode.TEMPERATURE) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartLegendDot(Color(0xFFF59E0B), "Actual temp")
                ChartLegendDot(Color(0xFFFDBA74), "Feels like (dashed)")
                ChartLegendDot(Color(0xFFFF7A59), "Sunrise / Sunset")
            }
        }
    }
}

@Composable
private fun ChartReadoutStat(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    tint: Color,
    text: String
) {
    val palette = LocalSkyPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
        } else {
            Box(Modifier.size(6.dp).clip(CircleShape).background(tint))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = palette.onSkySecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    val palette = LocalSkyPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.onSkySecondary.copy(alpha = 0.78f),
            maxLines = 1
        )
    }
}
