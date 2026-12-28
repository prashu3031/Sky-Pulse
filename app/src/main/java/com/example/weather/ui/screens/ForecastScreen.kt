package com.example.weather.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalContentBottomPadding
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.model.WeatherFormatter
import com.example.weather.ui.WeatherUiState
import com.example.weather.ui.components.GlassActionPill
import com.example.weather.ui.components.InteractiveHourlyChart
import com.example.weather.ui.components.TemperatureRangeBar
import com.example.weather.ui.components.WeatherConditionIcon
import com.example.weather.ui.components.WeatherGlassCard
import com.example.weather.ui.components.WeatherLoadingSkeleton
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForecastScreen(
    uiState: WeatherUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    val bundle = uiState.activeWeather
    val prefs = uiState.preferences

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (bundle == null) {
            if (uiState.isLoading) WeatherLoadingSkeleton()
            else ErrorStateCard(uiState.errorMessage ?: "No forecast data", onRetry = onRefresh, modifier = Modifier.padding(24.dp))
            return@Box
        }

        val nowMillis by produceState(initialValue = System.currentTimeMillis(), bundle.fetchedAtMillis) {
            while (true) {
                delay(60_000L)
                value = System.currentTimeMillis()
            }
        }
        val globalMin = remember(bundle.daily) { bundle.daily.minOfOrNull { it.tempMinC } ?: bundle.current.todayLowC }
        val globalMax = remember(bundle.daily) { bundle.daily.maxOfOrNull { it.tempMaxC } ?: bundle.current.todayHighC }
        var expandedDayIso by remember(bundle.location.id) { mutableStateOf<String?>(bundle.daily.firstOrNull()?.dateIso) }

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
        val bottomClearance = LocalContentBottomPadding.current
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomClearance),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header aligned with Home/Radar/Locations glass top bar
            item {
                val isStale = WeatherFormatter.isDataStale(bundle.fetchedAtMillis, nowMillis)
                val freshLabel = when {
                    bundle.isFromCache -> "Cached"
                    isStale -> "Stale"
                    else -> "Live"
                }
                val ageLabel = WeatherFormatter.formatAgeShort(bundle.fetchedAtMillis, nowMillis)
                val dotColor = if (bundle.isFromCache || isStale) Color(0xFFF59E0B) else Color(0xFF34D399)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${bundle.location.name} Forecast",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.onSkyPrimary
                    )
                    GlassActionPill(
                        text = "$freshLabel • Updated $ageLabel",
                        leadingDotColor = dotColor
                    )
                }
            }

            // Interactive Hourly Temperature & Precipitation Curve Chart
            item {
                WeatherGlassCard(
                    title = "Interactive Hourly Graph (24h)",
                    titleIcon = Icons.Rounded.ShowChart
                ) {
                    InteractiveHourlyChart(
                        hourly = bundle.hourly,
                        sunriseIso = bundle.current.sunriseIso,
                        sunsetIso = bundle.current.sunsetIso,
                        tempUnit = prefs.tempUnit,
                        windUnit = prefs.windUnit,
                        use24Hour = prefs.use24HourTime
                    )
                }
            }

            // 48-Hour Detailed Scrollable Strip
            item {
                val hourlyRowState = rememberLazyListState()
                LaunchedEffect(hourlyRowState) {
                    var lastIdx = hourlyRowState.firstVisibleItemIndex
                    snapshotFlow {
                        hourlyRowState.firstVisibleItemIndex to hourlyRowState.isScrollInProgress
                    }.distinctUntilChanged().collect { (idx, scrolling) ->
                        if (scrolling && idx != lastIdx) {
                            haptics.tick()
                        }
                        lastIdx = idx
                    }
                }
                WeatherGlassCard(
                    title = "48-Hour Timeline",
                    titleIcon = Icons.Rounded.Schedule
                ) {
                    LazyRow(
                        state = hourlyRowState,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(bundle.hourly.take(48)) { idx, pt ->
                            val prevTemp = bundle.hourly.getOrNull(idx - 1)?.temperatureC
                            val deltaStr = if (prevTemp != null) {
                                val diff = WeatherFormatter.convertTempNumber(pt.temperatureC, prefs.tempUnit).roundToInt() -
                                    WeatherFormatter.convertTempNumber(prevTemp, prefs.tempUnit).roundToInt()
                                when {
                                    diff > 0 -> "+$diff°"
                                    diff < 0 -> "$diff°"
                                    else -> "—"
                                }
                            } else "Now"

                            Column(
                                modifier = Modifier
                                    .width(78.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (idx == 0) palette.chipActiveBg else palette.chipBg)
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = if (idx == 0) "Now" else WeatherFormatter.formatIsoHourShort(pt.timeIso, prefs.use24HourTime),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.onSkyPrimary
                                )
                                WeatherConditionIcon(pt.condition, pt.isDay, size = 24.dp, windSpeedKmh = pt.windSpeedKmh)
                                Text(
                                    text = WeatherFormatter.formatTemp(pt.temperatureC, prefs.tempUnit),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = palette.onSkyPrimary
                                )
                                Text(
                                    text = deltaStr,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.onSkySecondary.copy(alpha = 0.72f)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = Color(0xFF5CE1E6), modifier = Modifier.size(11.dp))
                                    Text(
                                        text = "${pt.precipProbabilityPct}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF67E8F9)
                                    )
                                }
                                Text(
                                    text = WeatherFormatter.formatWind(pt.windSpeedKmh, prefs.windUnit),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.onSkySecondary.copy(alpha = 0.76f)
                                )
                            }
                        }
                    }
                }
            }

            // Full Interactive 10-Day Forecast with Apple Weather range bars & expandable details
            item {
                WeatherGlassCard(
                    title = "10-Day Forecast",
                    titleIcon = Icons.Rounded.CalendarMonth,
                    trailingHeader = {
                        Text(
                            text = "Tap a day for details",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onSkySecondary.copy(alpha = 0.72f)
                        )
                    }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        bundle.daily.forEachIndexed { idx, day ->
                            val isToday = idx == 0
                            val isExpanded = expandedDayIso == day.dateIso
                            val rowBg = if (isToday) palette.chipBg else Color.Transparent

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(rowBg)
                                    .clickable {
                                        haptics.confirm()
                                        expandedDayIso = if (isExpanded) null else day.dateIso
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp)
                                    .testTag("daily_row_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.width(74.dp)) {
                                        Text(
                                            text = if (isToday) "Today" else formatDayShort(day.dateIso),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold
                                            ),
                                            color = palette.onSkyPrimary
                                        )
                                        Text(
                                            text = day.dateIso.substring(5),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.onSkySecondary.copy(alpha = 0.72f)
                                        )
                                    }

                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.width(42.dp)
                                    ) {
                                        WeatherConditionIcon(day.condition, isDay = true, size = 22.dp, windSpeedKmh = day.windSpeedMaxKmh)
                                        if (day.precipProbabilityMaxPct >= 15) {
                                            Text(
                                                text = "${day.precipProbabilityMaxPct}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF67E8F9)
                                            )
                                        }
                                    }

                                    Text(
                                        text = WeatherFormatter.formatTemp(day.tempMinC, prefs.tempUnit),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.onSkySecondary.copy(alpha = 0.78f),
                                        modifier = Modifier.width(34.dp),
                                        textAlign = TextAlign.End
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    TemperatureRangeBar(
                                        dayMinC = day.tempMinC,
                                        dayMaxC = day.tempMaxC,
                                        globalMinC = globalMin,
                                        globalMaxC = globalMax,
                                        currentTempC = if (isToday) bundle.current.temperatureC else null,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = WeatherFormatter.formatTemp(day.tempMaxC, prefs.tempUnit),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = palette.onSkyPrimary,
                                        modifier = Modifier.width(34.dp)
                                    )
                                    val chevronRotation by animateFloatAsState(
                                        targetValue = if (isExpanded) 180f else 0f,
                                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                                        label = "forecast_chevron_rotation"
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ExpandMore,
                                        contentDescription = if (isExpanded) "Collapse day details" else "Expand day details",
                                        tint = palette.onSkySecondary.copy(alpha = 0.75f),
                                        modifier = Modifier
                                            .size(18.dp)
                                            .graphicsLayer { rotationZ = chevronRotation }
                                    )
                                }

                                AnimatedVisibility(
                                    visible = isExpanded,
                                    enter = expandVertically(
                                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f)
                                    ) + fadeIn(animationSpec = tween(220)),
                                    exit = shrinkVertically(
                                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f)
                                    ) + fadeOut(animationSpec = tween(170))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 10.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(palette.chipBg)
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "${formatDayAndDate(day.dateIso)} — ${day.summary}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.onSkyPrimary
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            DayDetailStat(
                                                icon = Icons.Rounded.WaterDrop,
                                                label = "Rain",
                                                value = "${day.precipProbabilityMaxPct}% (${String.format("%.1f", day.precipSumMm)} mm)"
                                            )
                                            DayDetailStat(
                                                icon = Icons.Rounded.Air,
                                                label = "Max Wind",
                                                value = WeatherFormatter.formatWind(day.windSpeedMaxKmh, prefs.windUnit)
                                            )
                                            DayDetailStat(
                                                icon = Icons.Rounded.WbSunny,
                                                label = "Peak UV",
                                                value = "${day.uvIndexMax.roundToInt()}"
                                            )
                                        }
                                        val daylightHrs = (day.daylightDurationSec / 3600.0)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Icon(Icons.Rounded.WbTwilight, contentDescription = null, tint = Color(0xFFFFD166), modifier = Modifier.size(14.dp))
                                                Text(
                                                    text = "Sunrise ${WeatherFormatter.formatIsoClock(day.sunriseIso, prefs.use24HourTime)} • Sunset ${WeatherFormatter.formatIsoClock(day.sunsetIso, prefs.use24HourTime)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = palette.onSkySecondary
                                                )
                                            }
                                            Text(
                                                text = String.format("%.1fh light", daylightHrs),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = palette.accent
                                            )
                                        }
                                    }
                                }
                            }

                            if (idx < bundle.daily.lastIndex) {
                                HorizontalDivider(color = palette.divider)
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun DayDetailStat(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    val palette = LocalSkyPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(13.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = palette.onSkySecondary.copy(alpha = 0.78f))
        }
        Text(value, style = MaterialTheme.typography.labelLarge, color = palette.onSkyPrimary)
    }
}
