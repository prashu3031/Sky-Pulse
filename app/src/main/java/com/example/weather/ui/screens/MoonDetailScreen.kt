package com.example.weather.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brightness3
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldGood
import com.example.ui.theme.LocalContentBottomPadding
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.astronomy.CompleteMoonSnapshot
import com.example.weather.astronomy.HorizonVisibilityStatus
import com.example.weather.astronomy.LunarAstronomyEngine
import com.example.weather.astronomy.LunarEclipseEvent
import com.example.weather.astronomy.LunarEclipseType
import com.example.weather.astronomy.LunarPhaseMilestone
import com.example.weather.astronomy.MoonViewingRating
import com.example.weather.astronomy.RealisticMoonSphere
import com.example.weather.ui.WeatherUiState
import com.example.weather.ui.components.AppleMoonScrollWheel
import com.example.weather.ui.components.InteractiveLunarCalendarCard
import com.example.weather.ui.components.MoonriseTimelineCard
import com.example.weather.ui.components.WeatherGlassCard
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dedicated Apple Weather-inspired Moon Phase & Astronomy screen.
 * Combines pure astronomical ephemeris calculations with live Open-Meteo cloud cover
 * for accurate Moon Visibility Forecasts, interactive monthly calendar, 24-hour altitude
 * timeline, golden/blue hours, supermoons, and upcoming lunar eclipses.
 */
@Composable
fun MoonDetailScreen(
    uiState: WeatherUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    val bundle = uiState.activeWeather
    val location = bundle?.location ?: uiState.savedLocations.firstOrNull()
    val prefs = uiState.preferences

    if (location == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Select a city to view Moon & Astronomy data.", color = palette.onSkyPrimary)
        }
        return
    }

    val tz = remember(location.id, location.timezone, bundle?.current?.utcOffsetSeconds) {
        LunarAstronomyEngine.resolveTimeZone(location, bundle?.current?.utcOffsetSeconds)
    }

    val nowCal = remember(tz.id) { Calendar.getInstance(tz) }
    val todayYear = nowCal.get(Calendar.YEAR)
    val todayMonth = nowCal.get(Calendar.MONTH)
    val todayDay = nowCal.get(Calendar.DAY_OF_MONTH)
    val nowMinutes = (nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)).toFloat()
    val todayStartMillis = remember(tz.id, todayYear, todayMonth, todayDay) {
        Calendar.getInstance(tz).apply {
            clear()
            set(todayYear, todayMonth, todayDay, 0, 0, 0)
        }.timeInMillis
    }

    var selectedYear by remember(location.id) { mutableIntStateOf(todayYear) }
    var selectedMonth by remember(location.id) { mutableIntStateOf(todayMonth) }
    var selectedDay by remember(location.id) { mutableIntStateOf(todayDay) }
    var scrubbedMinutes by remember(location.id) { mutableFloatStateOf(nowMinutes) }
    var isScrubbing by remember(location.id) { mutableStateOf(false) }

    val isToday = selectedYear == todayYear && selectedMonth == todayMonth && selectedDay == todayDay

    val selectedEpochMillis = remember(selectedYear, selectedMonth, selectedDay, scrubbedMinutes, tz.id) {
        val totalMins = scrubbedMinutes.roundToInt().coerceIn(0, 1439)
        Calendar.getInstance(tz).apply {
            clear()
            set(selectedYear, selectedMonth, selectedDay, totalMins / 60, totalMins % 60, 0)
        }.timeInMillis
    }

    val sharedSnapshot = uiState.activeMoonSnapshot
    val isUnscrubbedToday = isToday && kotlin.math.abs(scrubbedMinutes - nowMinutes) <= 1f && !isScrubbing
    // Quantize heavy ephemeris recomputes to 30-min buckets while actively scrubbing the wheel
    val snapshotEpochMillis = if (isScrubbing) {
        (selectedEpochMillis / 1_800_000L) * 1_800_000L
    } else {
        selectedEpochMillis
    }
    val snapshot: CompleteMoonSnapshot = if (sharedSnapshot != null && isUnscrubbedToday) {
        sharedSnapshot
    } else {
        remember(
            location.id,
            snapshotEpochMillis,
            bundle?.fetchedAtMillis,
            prefs.use24HourTime
        ) {
            LunarAstronomyEngine.computeCompleteSnapshot(
                location = location,
                epochMillis = snapshotEpochMillis,
                weatherBundle = bundle,
                use24HourTime = prefs.use24HourTime
            )
        }
    }

    val monthlyDays = remember(selectedYear, selectedMonth, location.id, tz.id) {
        LunarAstronomyEngine.computeMonthlyLunarCalendar(
            year = selectedYear,
            monthZeroBased = selectedMonth,
            location = location,
            timeZone = tz
        )
    }

    // Helper to apply an epoch timestamp directly into selectedYear/Month/Day/Minutes
    fun selectEpoch(epochMs: Long) {
        val c = Calendar.getInstance(tz).apply { timeInMillis = epochMs }
        selectedYear = c.get(Calendar.YEAR)
        selectedMonth = c.get(Calendar.MONTH)
        selectedDay = c.get(Calendar.DAY_OF_MONTH)
        scrubbedMinutes = (c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)).toFloat()
    }

    val inst = snapshot.instant
    val dayEvents = snapshot.dayEvents
    val solar = snapshot.solar
    val vis = snapshot.visibilityForecast
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val selectedDateLabel = remember(selectedEpochMillis, tz.id, prefs.use24HourTime) {
        val pattern = if (prefs.use24HourTime) "EEEE, MMM d 'at' HH:mm" else "EEEE, MMM d 'at' h:mm a"
        SimpleDateFormat(pattern, Locale.getDefault()).apply { timeZone = tz }.format(Date(selectedEpochMillis))
    }

    val bottomClearance = LocalContentBottomPadding.current
    val selectedDateIso = remember(selectedYear, selectedMonth, selectedDay) {
        String.format(Locale.US, "%04d-%02d-%02d", selectedYear, selectedMonth + 1, selectedDay)
    }
    val cloudHoursForDay = remember(bundle?.hourly, selectedDateIso) {
        bundle?.hourly?.filter { it.timeIso.startsWith(selectedDateIso) }.orEmpty()
    }

    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val moonParallaxSpanPx = with(density) { 290.dp.toPx() }
    val heroScrollProgress by remember(moonParallaxSpanPx) {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex >= 2 -> 1f
                listState.firstVisibleItemIndex == 1 -> {
                    (listState.firstVisibleItemScrollOffset / moonParallaxSpanPx).coerceIn(0f, 1f)
                }
                else -> {
                    ((listState.firstVisibleItemScrollOffset * 0.4f) / moonParallaxSpanPx).coerceIn(0f, 1f)
                }
            }
        }
    }
    val heroRawScrollPx by remember {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex >= 2 -> moonParallaxSpanPx
                listState.firstVisibleItemIndex == 1 -> listState.firstVisibleItemScrollOffset.toFloat()
                else -> listState.firstVisibleItemScrollOffset * 0.32f
            }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomClearance),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Top Navigation Header
            item(key = "moon_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(palette.chipBg)
                                .testTag("moon_detail_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to Weather Dashboard",
                                tint = palette.onSkyPrimary
                            )
                        }
                        Column {
                            Text(
                                text = "Moon & Astronomy",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = palette.onSkyPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${location.name} • ${tz.getDisplayName(tz.inDaylightTime(Date(selectedEpochMillis)), java.util.TimeZone.SHORT)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.onSkySecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!isToday || kotlin.math.abs(scrubbedMinutes - nowMinutes) > 15f) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.chipActiveBg)
                                .border(0.8.dp, palette.accent, RoundedCornerShape(16.dp))
                                .clickable {
                                    haptics.confirm()
                                    val fresh = Calendar.getInstance(tz)
                                    selectedYear = fresh.get(Calendar.YEAR)
                                    selectedMonth = fresh.get(Calendar.MONTH)
                                    selectedDay = fresh.get(Calendar.DAY_OF_MONTH)
                                    scrubbedMinutes = (fresh.get(Calendar.HOUR_OF_DAY) * 60 + fresh.get(Calendar.MINUTE)).toFloat()
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("moon_reset_today")
                        ) {
                            Text(
                                text = "Today",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.onSkyPrimary
                            )
                        }
                    }
                }
            }

            // 2. Frameless Photorealistic Floating 3D Moon + Transparent Lunar Timeline Wheel
            item(key = "moon_hero") {
                Box(
                    modifier = Modifier.graphicsLayer {
                        val p = heroScrollProgress
                        translationY = heroRawScrollPx * 0.24f
                        val scale = 1f - (p * 0.12f)
                        scaleX = scale
                        scaleY = scale
                        alpha = (1f - p * 1.12f).coerceIn(0f, 1f)
                    }
                ) {
                    MoonFloatingHeroSection(
                        snapshot = snapshot,
                        selectedEpochMillis = selectedEpochMillis,
                        todayStartMillis = todayStartMillis,
                        selectedDateLabel = selectedDateLabel,
                        isScrubbing = isScrubbing,
                        numFmt = numFmt,
                        onWheelEpochChanged = { newEpoch, activeDrag ->
                            isScrubbing = activeDrag
                            selectEpoch(newEpoch)
                        }
                    )
                }
            }

            // 3. Moon Visibility Forecast Card (Ephemeris + Live Cloud Cover)
            item(key = "moon_visibility") {
                val ratingColor = when (vis.rating) {
                    MoonViewingRating.EXCELLENT -> EmeraldGood
                    MoonViewingRating.GOOD -> Color(0xFF38BDF8)
                    MoonViewingRating.FAIR -> AmberWarning
                    MoonViewingRating.POOR, MoonViewingRating.BELOW_HORIZON -> palette.onSkySecondary
                }
                WeatherGlassCard(
                    title = "Moon Visibility Forecast",
                    titleIcon = Icons.Rounded.AutoAwesome,
                    trailingHeader = {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(ratingColor.copy(alpha = 0.22f))
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = vis.rating.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = ratingColor
                            )
                        }
                    }
                ) {
                    Text(
                        text = vis.headline,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.onSkyPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = vis.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onSkySecondary
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmallDataTile(
                            label = "Best Window",
                            value = vis.bestWindowText ?: "Not Tonight",
                            modifier = Modifier.weight(1.35f)
                        )
                        SmallDataTile(
                            label = "Clouds",
                            value = "${vis.averageCloudCoverPct}%",
                            modifier = Modifier.weight(0.8f)
                        )
                        SmallDataTile(
                            label = "Peak Alt",
                            value = "${vis.peakMoonAltitudeDeg.roundToInt()}°",
                            modifier = Modifier.weight(0.85f)
                        )
                    }
                    if (cloudHoursForDay.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        MoonCloudCoverStrip(
                            hours = cloudHoursForDay,
                            selectedMinuteOfDay = scrubbedMinutes.roundToInt(),
                            use24Hour = prefs.use24HourTime
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (vis.usedLiveWeather) {
                            "Combines lunar position with live cloud cover & visibility."
                        } else {
                            "Based on lunar position. Hourly cloud cover applies within the forecast window."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.onSkySecondary.copy(alpha = 0.74f)
                    )
                }
            }

            // 4. Current Lunar Telemetry Grid (Altitude, Azimuth, Distance, Rise/Set)
            item {
                val riseStr = when {
                    dayEvents.moonriseMillis != null -> LunarAstronomyEngine.formatTime(dayEvents.moonriseMillis, tz, prefs.use24HourTime)
                    dayEvents.horizonStatus == HorizonVisibilityStatus.ALWAYS_ABOVE -> "Circumpolar"
                    dayEvents.horizonStatus == HorizonVisibilityStatus.ALWAYS_BELOW -> "Below Horizon"
                    else -> "None today"
                }
                val setStr = when {
                    dayEvents.moonsetMillis != null -> LunarAstronomyEngine.formatTime(dayEvents.moonsetMillis, tz, prefs.use24HourTime)
                    dayEvents.horizonStatus == HorizonVisibilityStatus.ALWAYS_ABOVE -> "Always Up"
                    dayEvents.horizonStatus == HorizonVisibilityStatus.ALWAYS_BELOW -> "Below Horizon"
                    else -> "None today"
                }

                WeatherGlassCard(
                    title = "Current Lunar Telemetry",
                    titleIcon = Icons.Rounded.Explore
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailMetricRow("Phase", inst.phaseType.label)
                        HorizontalDivider(color = palette.divider)
                        DetailMetricRow("Illumination", "${inst.illuminationPct}% (${if (inst.isWaxing) "Waxing" else "Waning"})")
                        HorizontalDivider(color = palette.divider)
                        DetailMetricRow("Lunar Age", String.format(Locale.US, "%.2f days / 29.53 d", inst.lunarAgeDays))
                        HorizontalDivider(color = palette.divider)
                        DetailMetricRow(
                            "Earth–Moon Distance",
                            "${numFmt.format(inst.distanceKm.roundToInt())} km (${numFmt.format(inst.distanceMiles.roundToInt())} mi)"
                        )
                        HorizontalDivider(color = palette.divider)
                        DetailMetricRow("Moonrise / Moonset", "$riseStr  •  $setStr")
                        HorizontalDivider(color = palette.divider)
                        DetailMetricRow(
                            "Altitude & Azimuth",
                            "${String.format(Locale.US, "%.1f°", inst.altitudeDeg)}  •  ${inst.azimuthDeg.roundToInt()}° ${inst.compassDirection}"
                        )
                    }
                }
            }

            // 5. Moonrise & Moonset 24-Hour Altitude Curve Timeline (interactive scrubbing!)
            item {
                MoonriseTimelineCard(
                    dayEvents = dayEvents,
                    selectedInstant = inst,
                    selectedHourFraction = scrubbedMinutes / 60.0,
                    timeZone = tz,
                    use24Hour = prefs.use24HourTime,
                    onHourSelected = { hourFrac ->
                        isScrubbing = true
                        scrubbedMinutes = (hourFrac * 60.0).toFloat().coerceIn(0f, 1439f)
                    }
                )
            }

            // 6. Interactive Monthly Lunar Calendar
            item {
                InteractiveLunarCalendarCard(
                    year = selectedYear,
                    monthZeroBased = selectedMonth,
                    days = monthlyDays,
                    selectedDayOfMonth = selectedDay,
                    latitudeDeg = location.latitude,
                    timeZone = tz,
                    onPreviousMonth = {
                        val c = Calendar.getInstance(tz).apply {
                            clear()
                            set(selectedYear, selectedMonth, 1)
                            add(Calendar.MONTH, -1)
                        }
                        selectedYear = c.get(Calendar.YEAR)
                        selectedMonth = c.get(Calendar.MONTH)
                        selectedDay = selectedDay.coerceAtMost(c.getActualMaximum(Calendar.DAY_OF_MONTH))
                    },
                    onNextMonth = {
                        val c = Calendar.getInstance(tz).apply {
                            clear()
                            set(selectedYear, selectedMonth, 1)
                            add(Calendar.MONTH, 1)
                        }
                        selectedYear = c.get(Calendar.YEAR)
                        selectedMonth = c.get(Calendar.MONTH)
                        selectedDay = selectedDay.coerceAtMost(c.getActualMaximum(Calendar.DAY_OF_MONTH))
                    },
                    onSelectDay = { calDay ->
                        isScrubbing = false
                        selectedYear = calDay.year
                        selectedMonth = calDay.monthZeroBased
                        selectedDay = calDay.dayOfMonth
                    }
                )
            }

            // 7. Upcoming Lunar Phase Milestones
            item {
                val events = listOf(
                    snapshot.nextFullMoon,
                    snapshot.nextNewMoon,
                    snapshot.nextFirstQuarter,
                    snapshot.nextLastQuarter
                ).sortedBy { it.epochMillis }

                WeatherGlassCard(
                    title = "Upcoming Lunar Events",
                    titleIcon = Icons.Rounded.NightsStay
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        events.forEachIndexed { idx, milestone ->
                            UpcomingMilestoneRow(
                                milestone = milestone,
                                timeZone = tz,
                                use24Hour = prefs.use24HourTime,
                                latitudeDeg = location.latitude
                            )
                            if (idx < events.lastIndex) {
                                HorizontalDivider(color = palette.divider)
                            }
                        }
                    }
                }
            }

            // 8. Solar Twilight: Sunrise, Sunset, Golden Hour & Blue Hour
            item {
                val fmt: (Long?) -> String = { ms -> LunarAstronomyEngine.formatTime(ms, tz, prefs.use24HourTime, "—") }
                WeatherGlassCard(
                    title = "Solar & Twilight Photography",
                    titleIcon = Icons.Rounded.WbTwilight
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailMetricRow(
                            "Sunrise / Sunset",
                            when (solar.polarState) {
                                HorizonVisibilityStatus.ALWAYS_ABOVE -> "Midnight Sun (24h)"
                                HorizonVisibilityStatus.ALWAYS_BELOW -> "Polar Night (0h)"
                                HorizonVisibilityStatus.NORMAL -> "${fmt(solar.sunriseMillis)}  •  ${fmt(solar.sunsetMillis)}"
                            }
                        )
                        HorizontalDivider(color = palette.divider)
                        DetailMetricRow(
                            "Daylight Duration",
                            LunarAstronomyEngine.formatDurationMinutes(solar.daylightMinutes)
                        )
                        HorizontalDivider(color = palette.divider)
                        DetailMetricRow(
                            "Morning Blue Hour",
                            if (solar.morningBlueHourStart != null && solar.morningBlueHourEnd != null) {
                                "${fmt(solar.morningBlueHourStart)} – ${fmt(solar.morningBlueHourEnd)}"
                            } else "N/A at this latitude"
                        )
                        HorizontalDivider(color = palette.divider)
                        DetailMetricRow(
                            "Morning Golden Hour",
                            if (solar.morningGoldenHourStart != null && solar.morningGoldenHourEnd != null) {
                                "${fmt(solar.morningGoldenHourStart)} – ${fmt(solar.morningGoldenHourEnd)}"
                            } else "N/A at this latitude"
                        )
                        HorizontalDivider(color = palette.divider)
                        DetailMetricRow(
                            "Evening Golden Hour",
                            if (solar.eveningGoldenHourStart != null && solar.eveningGoldenHourEnd != null) {
                                "${fmt(solar.eveningGoldenHourStart)} – ${fmt(solar.eveningGoldenHourEnd)}"
                            } else "N/A at this latitude"
                        )
                        HorizontalDivider(color = palette.divider)
                        DetailMetricRow(
                            "Evening Blue Hour",
                            if (solar.eveningBlueHourStart != null && solar.eveningBlueHourEnd != null) {
                                "${fmt(solar.eveningBlueHourStart)} – ${fmt(solar.eveningBlueHourEnd)}"
                            } else "N/A at this latitude"
                        )
                    }
                }
            }

            // 9. Upcoming Supermoons & Lunar Eclipses
            item {
                WeatherGlassCard(
                    title = "Supermoons & Lunar Eclipses",
                    titleIcon = Icons.Rounded.Brightness3
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "UPCOMING SUPERMOONS (PERIGEE FULL MOONS)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AmberWarning
                        )
                        if (snapshot.upcomingSupermoons.isEmpty()) {
                            Text(
                                text = "No perigee supermoons within the next 12 months.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onSkySecondary
                            )
                        } else {
                            snapshot.upcomingSupermoons.forEach { sm ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = LunarAstronomyEngine.formatDateTimeMedium(sm.epochMillis, tz, prefs.use24HourTime),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.onSkyPrimary
                                    )
                                    Text(
                                        text = "${numFmt.format(sm.distanceKm.roundToInt())} km",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AmberWarning
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = palette.divider)

                        Text(
                            text = "UPCOMING LUNAR ECLIPSES",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFFF87171)
                        )
                        if (snapshot.upcomingEclipses.isEmpty()) {
                            Text(
                                text = "No lunar eclipses in the scanned ephemeris window.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onSkySecondary
                            )
                        } else {
                            snapshot.upcomingEclipses.forEach { eclipse ->
                                EclipseRow(eclipse = eclipse, timeZone = tz, use24Hour = prefs.use24HourTime)
                            }
                        }

                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Astronomical dates & local times calculated for ${location.name} (${String.format(Locale.US, "%.2f°, %.2f°", location.latitude, location.longitude)}).",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onSkySecondary.copy(alpha = 0.70f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoonCloudCoverStrip(
    hours: List<com.example.weather.model.HourlyForecastPoint>,
    selectedMinuteOfDay: Int,
    use24Hour: Boolean
) {
    val palette = LocalSkyPalette.current
    val sampled = remember(hours) {
        if (hours.size <= 12) hours
        else hours.filterIndexed { idx, _ -> idx % 2 == 0 }.take(12)
    }
    val selectedHour = (selectedMinuteOfDay / 60).coerceIn(0, 23)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.chipBg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "HOURLY CLOUD COVER",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = palette.onSkySecondary.copy(alpha = 0.85f)
            )
            Text(
                text = "Lower bars = clearer sky",
                style = MaterialTheme.typography.labelSmall,
                color = palette.onSkySecondary.copy(alpha = 0.72f)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            sampled.forEach { pt ->
                val hr = pt.timeIso.substringAfter("T", "0").substringBefore(":").toIntOrNull() ?: -1
                val isCurrent = hr == selectedHour || (hr + 1 == selectedHour && hours.size > 12)
                val coverFrac = (pt.cloudCoverPct / 100f).coerceIn(0.08f, 1f)
                val barColor = when {
                    pt.cloudCoverPct <= 20 -> EmeraldGood.copy(alpha = if (isCurrent) 1f else 0.78f)
                    pt.cloudCoverPct <= 55 -> Color(0xFF60A5FA).copy(alpha = if (isCurrent) 1f else 0.76f)
                    else -> Color(0xFF94A3B8).copy(alpha = if (isCurrent) 1f else 0.72f)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .height((32.dp * coverFrac).coerceAtLeast(4.dp))
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(barColor)
                            .border(
                                width = if (isCurrent) 1.dp else 0.dp,
                                color = if (isCurrent) palette.onSkyPrimary else Color.Transparent,
                                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                            )
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = hr.takeIf { it >= 0 }?.let {
                            if (use24Hour) String.format(Locale.US, "%02d", it)
                            else when {
                                it == 0 -> "12a"
                                it < 12 -> "${it}a"
                                it == 12 -> "12p"
                                else -> "${it - 12}p"
                            }
                        } ?: "",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (isCurrent) palette.onSkyPrimary else palette.onSkySecondary.copy(alpha = 0.72f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun MoonFloatingHeroSection(
    snapshot: CompleteMoonSnapshot,
    selectedEpochMillis: Long,
    todayStartMillis: Long,
    selectedDateLabel: String,
    isScrubbing: Boolean,
    numFmt: NumberFormat,
    onWheelEpochChanged: (Long, Boolean) -> Unit
) {
    val palette = LocalSkyPalette.current
    val inst = snapshot.instant
    val tz = snapshot.timeZone

    // Real astronomical parallactic sky tilt as the user scrubs hours & days
    val visualRotationDeg = (inst.parallacticAngleDeg * 0.28).toFloat().coerceIn(-22f, 22f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Large, frameless photorealistic 3D Moon floating directly in the atmospheric sky
        RealisticMoonSphere(
            phaseAngleDeg = inst.phaseAngleDeg,
            latitudeDeg = snapshot.location.latitude,
            size = 272.dp,
            renderPx = 384,
            showStarryBackdrop = false,
            showAtmosphericGlow = true,
            subtleFloatMotion = true,
            rotationDeg = visualRotationDeg,
            animateTransitions = !isScrubbing,
            contentDescription = "${inst.phaseType.label} — ${inst.illuminationPct}% illuminated"
        )

        Spacer(Modifier.height(6.dp))

        // Phase Name directly below the Moon
        Text(
            text = inst.phaseType.label,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = palette.onSkyPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(Modifier.height(4.dp))

        // Selected Date & Time
        Text(
            text = selectedDateLabel,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Normal),
            color = palette.onSkySecondary.copy(alpha = 0.88f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(Modifier.height(14.dp))

        // Transparent, alpha-feathered Apple Weather-style horizontal ruler timeline
        AppleMoonScrollWheel(
            selectedEpochMillis = selectedEpochMillis,
            todayStartMillis = todayStartMillis,
            timeZone = tz,
            onEpochChanged = onWheelEpochChanged
        )

        Spacer(Modifier.height(6.dp))

        // Illumination, Lunar Age, and Earth–Moon Distance cleanly at the bottom
        Text(
            text = "${inst.illuminationPct}% Illuminated  •  Day ${String.format(Locale.US, "%.1f", inst.lunarAgeDays)}  •  ${numFmt.format(inst.distanceKm.roundToInt())} km",
            style = MaterialTheme.typography.labelMedium,
            color = palette.onSkySecondary.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}

@Composable
private fun SmallDataTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.chipBg)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.onSkySecondary.copy(alpha = 0.78f),
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = palette.onSkyPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DetailMetricRow(label: String, value: String) {
    val palette = LocalSkyPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.onSkySecondary.copy(alpha = 0.85f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.onSkyPrimary,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun UpcomingMilestoneRow(
    milestone: LunarPhaseMilestone,
    timeZone: java.util.TimeZone,
    use24Hour: Boolean,
    latitudeDeg: Double
) {
    val palette = LocalSkyPalette.current
    val phaseDeg = when (milestone.phaseType) {
        com.example.weather.astronomy.MoonPhaseType.NEW_MOON -> 0.0
        com.example.weather.astronomy.MoonPhaseType.FIRST_QUARTER -> 90.0
        com.example.weather.astronomy.MoonPhaseType.FULL_MOON -> 180.0
        com.example.weather.astronomy.MoonPhaseType.LAST_QUARTER -> 270.0
        else -> 180.0
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RealisticMoonSphere(
            phaseAngleDeg = phaseDeg,
            latitudeDeg = latitudeDeg,
            size = 34.dp,
            renderPx = 76,
            contentDescription = milestone.phaseType.label
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = milestone.phaseType.label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.onSkyPrimary
                )
                if (milestone.isSupermoon) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AmberWarning.copy(alpha = 0.22f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Supermoon",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AmberWarning
                        )
                    }
                }
            }
            Text(
                text = LunarAstronomyEngine.formatDateTimeMedium(milestone.epochMillis, timeZone, use24Hour),
                style = MaterialTheme.typography.bodySmall,
                color = palette.onSkySecondary
            )
        }
        Text(
            text = LunarAstronomyEngine.formatDaysCountdown(milestone.daysFromNow),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.accent
        )
    }
}

@Composable
private fun EclipseRow(
    eclipse: LunarEclipseEvent,
    timeZone: java.util.TimeZone,
    use24Hour: Boolean
) {
    val palette = LocalSkyPalette.current
    val badgeColor = when (eclipse.type) {
        LunarEclipseType.TOTAL -> Color(0xFFF87171)
        LunarEclipseType.PARTIAL -> AmberWarning
        LunarEclipseType.PENUMBRAL -> Color(0xFF93C5FD)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = eclipse.type.label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.onSkyPrimary
            )
            Text(
                text = LunarAstronomyEngine.formatDateTimeMedium(eclipse.peakEpochMillis, timeZone, use24Hour),
                style = MaterialTheme.typography.bodySmall,
                color = palette.onSkySecondary
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(badgeColor.copy(alpha = 0.20f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = when (eclipse.type) {
                    LunarEclipseType.TOTAL -> "Blood Moon"
                    LunarEclipseType.PARTIAL -> "Partial"
                    LunarEclipseType.PENUMBRAL -> "Penumbral"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = badgeColor
            )
        }
    }
}
