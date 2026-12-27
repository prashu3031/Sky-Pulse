package com.example.weather.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.model.DailyForecastPoint
import com.example.weather.model.HourlyForecastPoint
import com.example.weather.model.TempUnit
import com.example.weather.model.UserPreferences
import com.example.weather.model.WeatherBundle
import com.example.weather.model.WeatherFormatter
import com.example.weather.model.WindUnit
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import com.example.weather.ui.screens.formatDayShort
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class ForecastViewMode(
    val title: String,
    val icon: ImageVector,
    val contentDescription: String
) {
    CONDITIONS("Conditions", Icons.Rounded.Cloud, "Conditions and temperature"),
    PRECIPITATION("Precipitation", Icons.Rounded.WaterDrop, "Precipitation intensity and chance"),
    WIND("Wind", Icons.Rounded.Air, "Wind speed and gusts")
}

/**
 * Apple Weather-inspired Hourly Forecast card with a 3-mode segmented pill toggle
 * (Conditions / Precipitation / Wind) in the top-right header.
 */
@Composable
fun IosHourlyModeCard(
    bundle: WeatherBundle,
    prefs: UserPreferences,
    selectedMode: ForecastViewMode,
    onSelectMode: (ForecastViewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val hours = remember(bundle.hourly, bundle.current) {
        val raw = bundle.hourly.take(24)
        if (raw.isEmpty()) {
            emptyList()
        } else {
            val cur = bundle.current
            val nowSynced = raw.first().copy(
                temperatureC = cur.temperatureC,
                feelsLikeC = cur.feelsLikeC,
                weatherCode = cur.weatherCode,
                windSpeedKmh = cur.windSpeedKmh,
                windDirectionDeg = cur.windDirectionDeg,
                isDay = cur.isDay
            )
            listOf(nowSynced) + raw.drop(1)
        }
    }

    val subtitle = when (selectedMode) {
        ForecastViewMode.CONDITIONS -> "Temperature (${prefs.tempUnit.symbol})"
        ForecastViewMode.PRECIPITATION -> "Intensity • Chance of Rain"
        ForecastViewMode.WIND -> "Speed (${prefs.windUnit.symbol}) • Gusts"
    }

    WeatherGlassCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        // Header: Mode title & subtitle on left, compact 3-icon segmented capsule toggle on right
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selectedMode.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        lineHeight = 19.sp
                    ),
                    color = palette.onSkyPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp
                    ),
                    color = palette.onSkySecondary.copy(alpha = 0.80f)
                )
            }

            Spacer(Modifier.width(8.dp))

            ForecastModeSegmentedToggle(
                selectedMode = selectedMode,
                onSelectMode = onSelectMode
            )
        }

        Spacer(Modifier.height(10.dp))

        AnimatedContent(
            targetState = selectedMode,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "hourly_mode_content"
        ) { mode ->
            when (mode) {
                ForecastViewMode.CONDITIONS -> HourlyConditionsStrip(
                    hours = hours,
                    bundle = bundle,
                    prefs = prefs
                )
                ForecastViewMode.PRECIPITATION -> HourlyPrecipitationStrip(
                    hours = hours,
                    use24Hour = prefs.use24HourTime
                )
                ForecastViewMode.WIND -> HourlyWindStrip(
                    hours = hours,
                    prefs = prefs
                )
            }
        }
    }
}

@Composable
private fun ForecastModeSegmentedToggle(
    selectedMode: ForecastViewMode,
    onSelectMode: (ForecastViewMode) -> Unit
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    val pillShape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(pillShape)
            .background(palette.chipBg)
            .border(0.6.dp, palette.cardBorder, pillShape)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ForecastViewMode.entries.forEach { mode ->
            val active = mode == selectedMode
            val itemShape = RoundedCornerShape(50)
            Box(
                modifier = Modifier
                    .size(width = 38.dp, height = 32.dp)
                    .clip(itemShape)
                    .background(if (active) palette.chipActiveBg else Color.Transparent)
                    .clickable {
                        if (!active) haptics.confirm()
                        onSelectMode(mode)
                    }
                    .testTag("forecast_mode_${mode.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = mode.icon,
                    contentDescription = mode.contentDescription,
                    tint = if (active) palette.onSkyPrimary else palette.onSkySecondary.copy(alpha = 0.78f),
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
private fun HorizontalScrollHaptics(
    scrollState: ScrollState,
    itemStepDp: Dp
) {
    val haptics = LocalSkyPulseHaptics.current
    val stepPx = with(LocalDensity.current) { itemStepDp.toPx().coerceAtLeast(1f) }
    LaunchedEffect(scrollState, stepPx) {
        var lastIndex = (scrollState.value / stepPx).toInt()
        snapshotFlow {
            (scrollState.value / stepPx).toInt() to scrollState.isScrollInProgress
        }.distinctUntilChanged().collect { (idx, scrolling) ->
            if (scrolling && idx != lastIndex) {
                haptics.tick()
            }
            lastIndex = idx
        }
    }
}

private sealed class HourlyConditionsSlot {
    data class HourSlot(val isNow: Boolean, val point: HourlyForecastPoint) : HourlyConditionsSlot()
    data class SolarEventSlot(val timeIso: String, val isSunrise: Boolean) : HourlyConditionsSlot()
}

/**
 * Parses an Open-Meteo local ISO timestamp ("yyyy-MM-dd'T'HH:mm") into a comparable
 * minute-precision scalar in UTC so local times for the same city sort accurately.
 */
private fun parseIsoLocalMinutes(iso: String): Long? {
    val clean = iso.trim()
    if (clean.length < 16 || !clean.contains("T")) return null
    val datePart = clean.substringBefore("T")
    val timePart = clean.substringAfter("T")
    val dParts = datePart.split("-")
    val tParts = timePart.split(":")
    if (dParts.size < 3 || tParts.size < 2) return null
    val y = dParts[0].toIntOrNull() ?: return null
    val m = dParts[1].toIntOrNull() ?: return null
    val d = dParts[2].toIntOrNull() ?: return null
    val hr = tParts[0].toIntOrNull() ?: return null
    val min = tParts[1].take(2).toIntOrNull() ?: return null
    val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(y, m - 1, d, hr, min, 0)
    }
    return cal.timeInMillis / 60_000L
}

private fun buildConditionsTimelineSlots(
    hours: List<HourlyForecastPoint>,
    bundle: WeatherBundle
): List<HourlyConditionsSlot> {
    if (hours.isEmpty()) return emptyList()

    val solarEvents = buildList {
        bundle.daily.take(3).forEach { day ->
            if (day.sunriseIso.isNotBlank()) add(HourlyConditionsSlot.SolarEventSlot(day.sunriseIso, isSunrise = true))
            if (day.sunsetIso.isNotBlank()) add(HourlyConditionsSlot.SolarEventSlot(day.sunsetIso, isSunrise = false))
        }
        if (isEmpty()) {
            if (bundle.current.sunriseIso.isNotBlank()) {
                add(HourlyConditionsSlot.SolarEventSlot(bundle.current.sunriseIso, isSunrise = true))
            }
            if (bundle.current.sunsetIso.isNotBlank()) {
                add(HourlyConditionsSlot.SolarEventSlot(bundle.current.sunsetIso, isSunrise = false))
            }
        }
    }
        .distinctBy { it.timeIso }
        .mapNotNull { ev -> parseIsoLocalMinutes(ev.timeIso)?.let { mins -> mins to ev } }
        .sortedBy { it.first }

    val obsMins = parseIsoLocalMinutes(bundle.current.observationTimeIso)
    val result = mutableListOf<HourlyConditionsSlot>()

    for (i in hours.indices) {
        val curPt = hours[i]
        result.add(HourlyConditionsSlot.HourSlot(isNow = (i == 0), point = curPt))

        val curMins = parseIsoLocalMinutes(curPt.timeIso) ?: continue
        val nextMins = hours.getOrNull(i + 1)?.let { parseIsoLocalMinutes(it.timeIso) } ?: (curMins + 60L)
        val lowerBound = if (i == 0 && obsMins != null && obsMins > curMins) obsMins else curMins

        solarEvents.forEach { (evMins, ev) ->
            val inWindow = if (i == 0) {
                evMins > lowerBound && evMins < nextMins
            } else {
                evMins >= curMins && evMins < nextMins
            }
            if (inWindow) {
                result.add(ev)
            }
        }
    }
    return result
}

@Composable
private fun HourlyConditionsStrip(
    hours: List<HourlyForecastPoint>,
    bundle: WeatherBundle,
    prefs: UserPreferences
) {
    val palette = LocalSkyPalette.current
    val scrollState = rememberScrollState()
    val slots = remember(hours, bundle.daily, bundle.current.observationTimeIso) {
        buildConditionsTimelineSlots(hours, bundle)
    }
    HorizontalScrollHaptics(scrollState = scrollState, itemStepDp = 48.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        slots.forEach { slot ->
            when (slot) {
                is HourlyConditionsSlot.HourSlot -> {
                    Column(
                        modifier = Modifier.width(44.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (slot.isNow) "Now" else formatCompactHour(slot.point.timeIso, prefs.use24HourTime),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                letterSpacing = 0.sp,
                                fontWeight = if (slot.isNow) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = palette.onSkyPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                        WeatherConditionIcon(slot.point.condition, slot.point.isDay, size = 24.dp, windSpeedKmh = slot.point.windSpeedKmh)
                        Text(
                            text = WeatherFormatter.formatTemp(slot.point.temperatureC, prefs.tempUnit),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.onSkyPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                is HourlyConditionsSlot.SolarEventSlot -> {
                    Column(
                        modifier = Modifier
                            .width(60.dp)
                            .testTag(if (slot.isSunrise) "hourly_sunrise_slot" else "hourly_sunset_slot"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = WeatherFormatter.formatIsoClock(slot.timeIso, prefs.use24HourTime),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                letterSpacing = 0.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.onSkyPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                        SunriseSunsetGlyph(isSunrise = slot.isSunrise, size = 24.dp)
                        Text(
                            text = if (slot.isSunrise) "Sunrise" else "Sunset",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.onSkyPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HourlyPrecipitationStrip(
    hours: List<HourlyForecastPoint>,
    use24Hour: Boolean
) {
    val palette = LocalSkyPalette.current
    val scrollState = rememberScrollState()
    HorizontalScrollHaptics(scrollState = scrollState, itemStepDp = 48.dp)
    val slotFillBase = if (palette.isLightSurface) Color(0x160E1726) else Color(0x2EFFFFFF)
    val dashLineColor = if (palette.isLightSurface) Color(0x360E1726) else Color(0x52FFFFFF)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
    ) {
        val colWidth = 48.dp
        val totalWidth = colWidth * max(hours.size, 1)

        Box(modifier = Modifier.width(totalWidth)) {
            Row {
                hours.forEachIndexed { idx, hr ->
                    val intensityFrac = when {
                        hr.precipitationMm > 0.0 -> (hr.precipitationMm / 6.0).toFloat().coerceIn(0.18f, 1f)
                        hr.precipProbabilityPct >= 30 -> (hr.precipProbabilityPct / 140f).coerceIn(0.10f, 0.55f)
                        else -> 0f
                    }
                    Column(
                        modifier = Modifier.width(colWidth),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (idx == 0) "Now" else formatCompactHour(hr.timeIso, use24Hour),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                letterSpacing = 0.sp,
                                fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = palette.onSkyPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(Modifier.height(6.dp))
                        // Vertical rounded precipitation intensity bar with 3 dotted tiers
                        Canvas(
                            modifier = Modifier
                                .size(width = 28.dp, height = 46.dp)
                                .clip(RoundedCornerShape(8.dp))
                        ) {
                            val w = size.width
                            val h = size.height
                            drawRoundRect(
                                color = slotFillBase,
                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                            )
                            if (intensityFrac > 0f) {
                                val barH = h * intensityFrac
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(Color(0xFF38BDF8), Color(0xFF0284C7))
                                    ),
                                    topLeft = Offset(0f, h - barH),
                                    size = Size(w, barH),
                                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                                )
                            }
                            val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                            for (lineIdx in 1..3) {
                                val y = h * (lineIdx / 4f)
                                drawLine(
                                    color = dashLineColor,
                                    start = Offset(4f, y),
                                    end = Offset(w - 4f, y),
                                    strokeWidth = 1.6f,
                                    pathEffect = dash
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${hr.precipProbabilityPct}%",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                letterSpacing = 0.sp,
                                fontWeight = if (hr.precipProbabilityPct >= 20) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (hr.precipProbabilityPct >= 20) Color(0xFF38BDF8) else palette.onSkySecondary.copy(alpha = 0.72f),
                            maxLines = 1
                        )
                    }
                }
            }

            // Continuous horizontal dotted baseline right above the percentage row
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 69.dp)
                    .height(2.dp)
            ) {
                drawLine(
                    color = dashLineColor,
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )
            }
        }
    }
}

@Composable
private fun HourlyWindStrip(
    hours: List<HourlyForecastPoint>,
    prefs: UserPreferences
) {
    val palette = LocalSkyPalette.current
    val scrollState = rememberScrollState()
    HorizontalScrollHaptics(scrollState = scrollState, itemStepDp = 50.dp)
    val unitLabel = prefs.windUnit.symbol
    val colWidth = 50.dp
    val totalWidth = colWidth * max(hours.size, 1)
    val dividerColor = if (palette.isLightSurface) Color(0x2A0E1726) else Color(0x38FFFFFF)

    val speeds = remember(hours, prefs.windUnit) {
        hours.map { hr ->
            if (prefs.windUnit == WindUnit.MPH) hr.windSpeedKmh * 0.621371 else hr.windSpeedKmh
        }
    }
    val maxScale = remember(speeds) { max(20.0, (speeds.maxOrNull() ?: 15.0) * 1.35) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
    ) {
        Box(
            modifier = Modifier
                .width(totalWidth)
                .height(94.dp)
        ) {
            // Vertical dotted column dividers + continuous cyan-teal wind curve & gust area along bottom
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val colPx = if (hours.isNotEmpty()) w / hours.size else w
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                for (i in 1 until hours.size) {
                    val x = colPx * i
                    drawLine(
                        color = dividerColor,
                        start = Offset(x, 6f),
                        end = Offset(x, h - 4f),
                        strokeWidth = 1.6f,
                        pathEffect = dash
                    )
                }

                if (speeds.size >= 2) {
                    val chartTop = h * 0.66f
                    val chartBottom = h * 0.94f
                    val chartRange = (chartBottom - chartTop).coerceAtLeast(10f)

                    val pts = speeds.mapIndexed { idx, spd ->
                        val x = colPx * idx + colPx / 2f
                        val frac = (spd / maxScale).toFloat().coerceIn(0.05f, 1f)
                        val y = chartBottom - frac * chartRange
                        Offset(x, y)
                    }

                    // Translucent gust band slightly above wind line
                    val areaPath = Path().apply {
                        moveTo(0f, chartBottom)
                        lineTo(pts.first().x, (pts.first().y - 10f).coerceAtLeast(chartTop - 10f))
                        for (i in 0 until pts.lastIndex) {
                            val p0 = pts[i]
                            val p1 = pts[i + 1]
                            val cx = (p0.x + p1.x) / 2f
                            cubicTo(
                                cx, (p0.y - 10f).coerceAtLeast(chartTop - 10f),
                                cx, (p1.y - 10f).coerceAtLeast(chartTop - 10f),
                                p1.x, (p1.y - 10f).coerceAtLeast(chartTop - 10f)
                            )
                        }
                        lineTo(w, chartBottom)
                        close()
                    }
                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0x552DD4BF), Color(0x142DD4BF)),
                            startY = chartTop - 10f,
                            endY = chartBottom
                        )
                    )

                    // Smooth solid cyan-teal wind speed curve
                    val linePath = Path().apply {
                        moveTo(pts.first().x, pts.first().y)
                        for (i in 0 until pts.lastIndex) {
                            val p0 = pts[i]
                            val p1 = pts[i + 1]
                            val cx = (p0.x + p1.x) / 2f
                            cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                        }
                    }
                    drawPath(
                        path = linePath,
                        color = Color(0xFF2DD4BF),
                        style = Stroke(width = 4.2f, cap = StrokeCap.Round)
                    )

                    // Current hour live dot marker on "Now"
                    val nowPt = pts.first()
                    drawCircle(color = Color.White, radius = 6.5f, center = nowPt)
                    drawCircle(color = Color(0xFF0F2942), radius = 3.6f, center = nowPt)
                }
            }

            // Hour labels + wind speeds overlaid cleanly at top
            Row(modifier = Modifier.fillMaxWidth()) {
                hours.forEachIndexed { idx, hr ->
                    val spdVal = speeds.getOrNull(idx)?.roundToInt() ?: 0
                    Column(
                        modifier = Modifier
                            .width(colWidth)
                            .padding(top = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (idx == 0) "Now" else formatCompactHour(hr.timeIso, prefs.use24HourTime),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                letterSpacing = 0.sp,
                                fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = palette.onSkyPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "$spdVal",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.onSkyPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = unitLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 0.sp
                            ),
                            color = palette.onSkySecondary.copy(alpha = 0.80f),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Apple Weather-inspired 10-Day Forecast card synchronized with the 3-mode toggle:
 * - CONDITIONS: Icon, low temp, gradient temperature range bar, high temp
 * - PRECIPITATION: 12 mini time-of-day rain capsules, daily total amount, rain chance %
 * - WIND: Mini daily wind sparkline curve + speed range
 */
@Composable
fun IosDailyModeCard(
    bundle: WeatherBundle,
    prefs: UserPreferences,
    selectedMode: ForecastViewMode,
    onOpenFullForecast: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val cur = bundle.current
    val globalMin = remember(bundle.daily) { bundle.daily.minOfOrNull { it.tempMinC } ?: cur.todayLowC }
    val globalMax = remember(bundle.daily) { bundle.daily.maxOfOrNull { it.tempMaxC } ?: cur.todayHighC }

    val currentSlotIndex = remember(cur.observationTimeIso) {
        val hourStr = cur.observationTimeIso.substringAfter("T", "12:00").substringBefore(":")
        val hour = hourStr.toIntOrNull() ?: Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        (hour / 2).coerceIn(0, 11)
    }

    WeatherGlassCard(
        onClick = onOpenFullForecast,
        modifier = modifier
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            bundle.daily.forEachIndexed { idx, day ->
                val dayLabel = if (idx == 0) "Today" else formatDayShort(day.dateIso)
                when (selectedMode) {
                    ForecastViewMode.CONDITIONS -> DailyConditionRow(
                        dayLabel = dayLabel,
                        day = day,
                        globalMin = globalMin,
                        globalMax = globalMax,
                        currentTempC = if (idx == 0) cur.temperatureC else null,
                        tempUnit = prefs.tempUnit
                    )
                    ForecastViewMode.PRECIPITATION -> DailyPrecipitationRow(
                        dayLabel = dayLabel,
                        day = day,
                        hourlyForDay = bundle.hourly.filter { it.timeIso.startsWith(day.dateIso) },
                        isToday = idx == 0,
                        currentSlotIndex = currentSlotIndex,
                        useImperialInches = prefs.windUnit == WindUnit.MPH
                    )
                    ForecastViewMode.WIND -> DailyWindRow(
                        dayLabel = dayLabel,
                        day = day,
                        hourlyForDay = bundle.hourly.filter { it.timeIso.startsWith(day.dateIso) },
                        isToday = idx == 0,
                        currentSlotIndex = currentSlotIndex,
                        windUnit = prefs.windUnit
                    )
                }
                if (idx < bundle.daily.lastIndex) {
                    HorizontalDivider(color = palette.divider)
                }
            }
        }
    }
}

@Composable
private fun DailyConditionRow(
    dayLabel: String,
    day: DailyForecastPoint,
    globalMin: Double,
    globalMax: Double,
    currentTempC: Double?,
    tempUnit: TempUnit
) {
    val palette = LocalSkyPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = dayLabel,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.onSkyPrimary,
            modifier = Modifier.width(58.dp)
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(42.dp)
        ) {
            WeatherConditionIcon(day.condition, isDay = true, size = 20.dp, windSpeedKmh = day.windSpeedMaxKmh)
            if (day.precipProbabilityMaxPct >= 20) {
                Text(
                    text = "${day.precipProbabilityMaxPct}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF38BDF8)
                )
            }
        }
        Text(
            text = WeatherFormatter.formatTemp(day.tempMinC, tempUnit),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.onSkySecondary.copy(alpha = 0.78f),
            modifier = Modifier.width(38.dp),
            textAlign = TextAlign.End
        )
        Spacer(Modifier.width(10.dp))
        TemperatureRangeBar(
            dayMinC = day.tempMinC,
            dayMaxC = day.tempMaxC,
            globalMinC = globalMin,
            globalMaxC = globalMax,
            currentTempC = currentTempC,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = WeatherFormatter.formatTemp(day.tempMaxC, tempUnit),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.onSkyPrimary,
            modifier = Modifier.width(38.dp),
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun DailyPrecipitationRow(
    dayLabel: String,
    day: DailyForecastPoint,
    hourlyForDay: List<HourlyForecastPoint>,
    isToday: Boolean,
    currentSlotIndex: Int,
    useImperialInches: Boolean
) {
    val palette = LocalSkyPalette.current
    val emptyPillColor = if (palette.isLightSurface) Color(0x200E1726) else Color(0x36081224)

    // 12 two-hour slots across the day derived from real hourly data when available, or daily summary profile
    val slotIntensities = remember(day, hourlyForDay) {
        List(12) { slot ->
            val h1 = slot * 2
            val matching = hourlyForDay.filter { pt ->
                val hr = pt.timeIso.substringAfter("T", "00").substringBefore(":").toIntOrNull() ?: -1
                hr == h1 || hr == h1 + 1
            }
            if (matching.isNotEmpty()) {
                val maxMm = matching.maxOf { it.precipitationMm }
                val maxProb = matching.maxOf { it.precipProbabilityPct }
                when {
                    maxMm > 0.0 -> (maxMm / 4.0).toFloat().coerceIn(0.25f, 1f)
                    maxProb >= 25 -> (maxProb / 130f).coerceIn(0.18f, 0.7f)
                    else -> 0f
                }
            } else {
                // Beyond 48h hourly window: distribute real daily precip probability smoothly
                if (day.precipProbabilityMaxPct >= 25) {
                    val peakSlot = 6 + (abs(day.dateIso.hashCode()) % 4)
                    val dist = abs(slot - peakSlot)
                    if (dist <= 2) ((day.precipProbabilityMaxPct / 100f) * (1f - dist * 0.25f)).coerceIn(0.2f, 1f) else 0f
                } else 0f
            }
        }
    }

    val amountText = if (useImperialInches) {
        val inches = day.precipSumMm / 25.4
        if (inches < 0.05) "0\"" else String.format(Locale.US, "%.1f\"", inches)
    } else {
        if (day.precipSumMm < 0.4) "0 mm" else "${day.precipSumMm.roundToInt()} mm"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = dayLabel,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.onSkyPrimary,
            modifier = Modifier.width(58.dp)
        )

        // 12 mini vertical precipitation capsules (iOS Weather style)
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(22.dp)
        ) {
            val count = 12
            val gap = 4.dp.toPx()
            val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(4f)
            val corner = CornerRadius(barW / 2f, barW / 2f)
            for (i in 0 until count) {
                val x = i * (barW + gap)
                val fill = slotIntensities[i]
                drawRoundRect(
                    color = emptyPillColor,
                    topLeft = Offset(x, 0f),
                    size = Size(barW, size.height),
                    cornerRadius = corner
                )
                if (fill > 0f) {
                    val fillH = (size.height * fill).coerceAtLeast(barW)
                    drawRoundRect(
                        color = Color(0xFF38BDF8),
                        topLeft = Offset(x, size.height - fillH),
                        size = Size(barW, fillH),
                        cornerRadius = corner
                    )
                }
                if (isToday && i == currentSlotIndex) {
                    drawRoundRect(
                        color = palette.onSkyPrimary,
                        topLeft = Offset(x, 0f),
                        size = Size(barW, size.height),
                        cornerRadius = corner,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Text(
            text = amountText,
            style = MaterialTheme.typography.bodyMedium,
            color = if (day.precipSumMm >= 0.4) palette.onSkyPrimary else palette.onSkySecondary.copy(alpha = 0.72f),
            modifier = Modifier.width(44.dp),
            textAlign = TextAlign.End
        )

        Spacer(Modifier.width(8.dp))

        Row(
            modifier = Modifier.width(46.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (day.precipProbabilityMaxPct >= 20) {
                Icon(
                    imageVector = Icons.Rounded.WaterDrop,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(2.dp))
            }
            Text(
                text = "${day.precipProbabilityMaxPct}%",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (day.precipProbabilityMaxPct >= 20) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (day.precipProbabilityMaxPct >= 20) Color(0xFF38BDF8) else palette.onSkySecondary.copy(alpha = 0.72f),
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun DailyWindRow(
    dayLabel: String,
    day: DailyForecastPoint,
    hourlyForDay: List<HourlyForecastPoint>,
    isToday: Boolean,
    currentSlotIndex: Int,
    windUnit: WindUnit
) {
    val palette = LocalSkyPalette.current
    val trackBg = if (palette.isLightSurface) Color(0x160E1726) else Color(0x2E0A1628)

    val (minSpd, maxSpd, curvePoints) = remember(day, hourlyForDay, windUnit) {
        val factor = if (windUnit == WindUnit.MPH) 0.621371 else 1.0
        if (hourlyForDay.size >= 4) {
            val spds = hourlyForDay.map { it.windSpeedKmh * factor }
            val mn = spds.minOrNull()?.roundToInt() ?: 0
            val mx = max(mn + 1, spds.maxOrNull()?.roundToInt() ?: (day.windSpeedMaxKmh * factor).roundToInt())
            // Sample 8 points across the day for smooth mini sparkline
            val sampled = List(8) { idx ->
                val srcIdx = ((idx / 7f) * (spds.lastIndex)).roundToInt().coerceIn(0, spds.lastIndex)
                spds[srcIdx]
            }
            Triple(mn, mx, sampled)
        } else {
            val mx = (day.windSpeedMaxKmh * factor).roundToInt().coerceAtLeast(3)
            val mn = (mx * 0.25).roundToInt().coerceAtLeast(1)
            val wave = listOf(0.35, 0.42, 0.58, 0.85, 1.0, 0.78, 0.52, 0.40).map { f ->
                mn + (mx - mn) * f
            }
            Triple(mn, mx, wave)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = dayLabel,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.onSkyPrimary,
            modifier = Modifier.width(58.dp)
        )

        // Mini daily wind speed curve sparkline box (iOS Weather style)
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(24.dp)
                .clip(RoundedCornerShape(6.dp))
        ) {
            val w = size.width
            val h = size.height
            drawRoundRect(
                color = trackBg,
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
            // Subtle midday highlight band in center
            drawRect(
                color = Color.White.copy(alpha = if (palette.isLightSurface) 0.25f else 0.08f),
                topLeft = Offset(w * 0.28f, 0f),
                size = Size(w * 0.44f, h)
            )
            val peak = max(22.0, (curvePoints.maxOrNull() ?: 15.0) * 1.25)
            val pts = curvePoints.mapIndexed { i, v ->
                val x = (i.toFloat() / (curvePoints.lastIndex.coerceAtLeast(1))) * w
                val frac = (v / peak).toFloat().coerceIn(0.12f, 0.92f)
                val y = h - frac * (h * 0.80f) - 2f
                Offset(x, y)
            }
            if (pts.size >= 2) {
                val fillPath = Path().apply {
                    moveTo(0f, h)
                    lineTo(pts.first().x, (pts.first().y - 4f).coerceAtLeast(2f))
                    for (i in 0 until pts.lastIndex) {
                        val p0 = pts[i]
                        val p1 = pts[i + 1]
                        val cx = (p0.x + p1.x) / 2f
                        cubicTo(cx, p0.y - 4f, cx, p1.y - 4f, p1.x, p1.y - 4f)
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(fillPath, color = Color(0x452DD4BF))

                val strokePath = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 0 until pts.lastIndex) {
                        val p0 = pts[i]
                        val p1 = pts[i + 1]
                        val cx = (p0.x + p1.x) / 2f
                        cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                    }
                }
                drawPath(strokePath, color = Color(0xFF2DD4BF), style = Stroke(width = 3f, cap = StrokeCap.Round))

                if (isToday) {
                    val idx = ((currentSlotIndex / 11f) * pts.lastIndex).roundToInt().coerceIn(0, pts.lastIndex)
                    val dot = pts[idx]
                    drawCircle(color = Color.White, radius = 4.5f, center = dot)
                    drawCircle(color = Color(0xFF0F2942), radius = 2.2f, center = dot)
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Text(
            text = "$minSpd - $maxSpd ${windUnit.symbol}",
            style = MaterialTheme.typography.titleSmall,
            color = palette.onSkyPrimary,
            modifier = Modifier.width(86.dp),
            textAlign = TextAlign.End,
            maxLines = 1
        )
    }
}

private fun formatCompactHour(iso: String, use24Hour: Boolean): String {
    return WeatherFormatter.formatIsoHourShort(iso, use24Hour).replace(" ", "")
}
