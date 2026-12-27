package com.example.weather.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.model.HourlyForecastPoint
import com.example.weather.model.TempUnit
import com.example.weather.model.WeatherFormatter
import com.example.weather.model.WindUnit
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import kotlin.math.roundToInt

enum class HourlyChartMode(val label: String) {
    TEMPERATURE("Temperature"),
    PRECIPITATION("Precipitation")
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
    val safeIdx = selectedIdx.coerceIn(0, points.lastIndex)
    val selected = points[safeIdx]

    val sunriseHour = remember(sunriseIso) { sunriseIso.substringAfter("T", "").take(2).toIntOrNull() }
    val sunsetHour = remember(sunsetIso) { sunsetIso.substringAfter("T", "").take(2).toIntOrNull() }

    Column(modifier = modifier.fillMaxWidth()) {
        // Mode switcher pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.chipBg)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("chart_mode_${mode.name.lowercase()}")
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) palette.onSkyPrimary else palette.onSkySecondary.copy(alpha = 0.78f)
                        )
                    }
                }
            }

            // Sunrise/Sunset legend hint
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    imageVector = Icons.Rounded.WbTwilight,
                    contentDescription = "Sunrise and sunset markers",
                    tint = Color(0xFFF59E0B),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "${WeatherFormatter.formatIsoClock(sunriseIso, use24Hour)} / ${WeatherFormatter.formatIsoClock(sunsetIso, use24Hour)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.onSkySecondary.copy(alpha = 0.85f)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Selected hour callout pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.chipBg)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WeatherConditionIcon(selected.condition, selected.isDay, size = 28.dp, windSpeedKmh = selected.windSpeedKmh)
                Column {
                    Text(
                        text = if (safeIdx == 0) "Now • ${selected.condition.label}"
                        else "${WeatherFormatter.formatIsoHourShort(selected.timeIso, use24Hour)} • ${selected.condition.label}",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.onSkyPrimary
                    )
                    Text(
                        text = "Feels like ${WeatherFormatter.formatTemp(selected.feelsLikeC, tempUnit, true)} • UV ${selected.uvIndex.roundToInt()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onSkySecondary.copy(alpha = 0.85f)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (chartMode == HourlyChartMode.TEMPERATURE) {
                        WeatherFormatter.formatTemp(selected.temperatureC, tempUnit, true)
                    } else {
                        "${selected.precipProbabilityPct}%"
                    },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (chartMode == HourlyChartMode.TEMPERATURE) palette.onSkyPrimary else Color(0xFF0EA5E9)
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = Color(0xFF0EA5E9), modifier = Modifier.size(12.dp))
                    Text("${selected.precipProbabilityPct}%", style = MaterialTheme.typography.labelSmall, color = palette.onSkySecondary)
                    Icon(Icons.Rounded.Air, contentDescription = null, tint = palette.onSkySecondary, modifier = Modifier.size(12.dp))
                    Text(WeatherFormatter.formatWind(selected.windSpeedKmh, windUnit), style = MaterialTheme.typography.labelSmall, color = palette.onSkySecondary)
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        val gridLineColor = palette.divider
        val selectionDotRing = if (palette.isLightSurface) palette.accent else Color.White

        // Interactive smooth curve canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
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
        ) {
            val w = size.width
            val h = size.height
            val padTop = 18f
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
                    strokeWidth = 1.2f
                )
            }

            // Sunrise & Sunset vertical markers
            points.forEachIndexed { idx, pt ->
                val hr = pt.timeIso.substringAfter("T", "").take(2).toIntOrNull()
                if (hr != null && (hr == sunriseHour || hr == sunsetHour)) {
                    val mx = idx * stepX
                    val markerColor = if (hr == sunriseHour) Color(0xFFF59E0B) else Color(0xFFFF7A59)
                    drawLine(
                        color = markerColor.copy(alpha = 0.65f),
                        start = Offset(mx, padTop),
                        end = Offset(mx, h - padBottom),
                        strokeWidth = 2.2f
                    )
                    drawCircle(color = markerColor, radius = 5f, center = Offset(mx, padTop))
                }
            }

            if (chartMode == HourlyChartMode.TEMPERATURE) {
                val temps = points.map { WeatherFormatter.convertTempNumber(it.temperatureC, tempUnit) }
                val minT = (temps.minOrNull() ?: 0.0) - 2.0
                val maxT = (temps.maxOrNull() ?: 30.0) + 2.0
                val span = (maxT - minT).coerceAtLeast(4.0)

                val coords = temps.mapIndexed { idx, t ->
                    val x = idx * stepX
                    val y = padTop + chartH * (1f - ((t - minT) / span).toFloat())
                    Offset(x, y)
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
                        colors = listOf(Color(0x55F59E0B), Color(0x280EA5E9), Color.Transparent),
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
                    color = selectionDotRing.copy(alpha = 0.55f),
                    start = Offset(sel.x, padTop),
                    end = Offset(sel.x, h - padBottom),
                    strokeWidth = 2f
                )
                drawCircle(selectionDotRing.copy(alpha = 0.35f), radius = 14f, center = sel)
                drawCircle(selectionDotRing, radius = 6.5f, center = sel)
            } else {
                val barW = (stepX * 0.52f).coerceIn(6f, 22f)
                val coords = points.mapIndexed { idx, pt ->
                    val x = idx * stepX
                    val probFrac = (pt.precipProbabilityPct / 100f).coerceIn(0.03f, 1f)
                    val topY = padTop + chartH * (1f - probFrac)
                    val isSelected = idx == safeIdx
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = if (isSelected) listOf(Color(0xFF38BDF8), Color(0xFF0284C7))
                            else listOf(Color(0xBB38BDF8), Color(0x552979FF)),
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
                drawCircle(selectionDotRing, radius = 6f, center = sel)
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
                        style = MaterialTheme.typography.labelSmall,
                        color = if (idx == safeIdx) palette.onSkyPrimary else palette.onSkySecondary.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}
