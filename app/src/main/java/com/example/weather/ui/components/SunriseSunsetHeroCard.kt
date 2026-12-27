package com.example.weather.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.astronomy.HorizonVisibilityStatus
import com.example.weather.astronomy.LunarAstronomyEngine
import com.example.weather.model.UserPreferences
import com.example.weather.model.WeatherBundle
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Interactive Apple Weather-inspired Sunrise & Sunset Homepage Card.
 * Renders the true 24-hour astronomical solar altitude curve for the selected location,
 * dynamic daytime / golden-hour / night atmospheric gradients, glowing animated Sun indicator,
 * sunrise & sunset times, remaining daylight, total daylight duration, next event countdown,
 * polar day/night handling, and touch-scrubbing with synchronized haptic feedback.
 */
@Composable
fun SunriseSunsetHeroCard(
    bundle: WeatherBundle,
    prefs: UserPreferences,
    sharedSolar: com.example.weather.astronomy.SolarAstronomyData? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    val location = bundle.location

    val tz = remember(location.id, location.timezone, bundle.current.utcOffsetSeconds) {
        LunarAstronomyEngine.resolveTimeZone(location, bundle.current.utcOffsetSeconds)
    }

    // Tick every 60s so Sun position, remaining daylight, and countdown stay live automatically
    var liveNowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(location.id) {
        while (true) {
            liveNowMillis = System.currentTimeMillis()
            delay(60_000L)
        }
    }

    val dayStartMillis = remember(liveNowMillis, tz.id) {
        Calendar.getInstance(tz).apply {
            timeInMillis = liveNowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val liveMinuteOfDay = remember(liveNowMillis, dayStartMillis) {
        ((liveNowMillis - dayStartMillis) / 60_000L).toFloat().coerceIn(0f, 1439f)
    }

    var isScrubbed by remember(location.id) { mutableStateOf(false) }
    var scrubbedMinute by remember(location.id) { mutableFloatStateOf(liveMinuteOfDay) }
    val activeMinute = if (isScrubbed) scrubbedMinute else liveMinuteOfDay
    val activeEpochMillis = remember(dayStartMillis, activeMinute, tz.id) {
        val mins = activeMinute.roundToInt().coerceIn(0, 1439)
        val c = Calendar.getInstance(tz).apply {
            timeInMillis = dayStartMillis
            set(Calendar.HOUR_OF_DAY, mins / 60)
            set(Calendar.MINUTE, mins % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        c.timeInMillis
    }

    val solar = sharedSolar ?: remember(location.id, dayStartMillis, tz.id) {
        LunarAstronomyEngine.computeSolarAstronomy(
            epochMillis = dayStartMillis + 43_200_000L,
            latDeg = location.latitude,
            lonDeg = location.longitude,
            timeZone = tz
        )
    }

    val tomorrowSolar = remember(location.id, dayStartMillis, tz.id) {
        val nextDay = Calendar.getInstance(tz).apply {
            timeInMillis = dayStartMillis
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 12)
        }.timeInMillis
        LunarAstronomyEngine.computeSolarAstronomy(
            epochMillis = nextDay,
            latDeg = location.latitude,
            lonDeg = location.longitude,
            timeZone = tz
        )
    }

    val trajectory = remember(location.id, dayStartMillis, tz.id) {
        LunarAstronomyEngine.computeSolarDayTrajectory(
            epochMillis = dayStartMillis + 43_200_000L,
            latDeg = location.latitude,
            lonDeg = location.longitude,
            timeZone = tz
        )
    }

    val sunNow = remember(location.id, activeEpochMillis) {
        LunarAstronomyEngine.computeSunInstant(
            epochMillis = activeEpochMillis,
            latDeg = location.latitude,
            lonDeg = location.longitude
        )
    }

    // Subtle breathing glow on the Sun disc
    val infiniteTransition = rememberInfiniteTransition(label = "sun_corona_pulse")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.16f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sun_pulse"
    )

    val sunriseStr = when {
        solar.sunriseMillis != null -> LunarAstronomyEngine.formatTime(solar.sunriseMillis, tz, prefs.use24HourTime)
        solar.polarState == HorizonVisibilityStatus.ALWAYS_ABOVE -> "Midnight Sun"
        solar.polarState == HorizonVisibilityStatus.ALWAYS_BELOW -> "Polar Night"
        else -> "—"
    }
    val sunsetStr = when {
        solar.sunsetMillis != null -> LunarAstronomyEngine.formatTime(solar.sunsetMillis, tz, prefs.use24HourTime)
        solar.polarState == HorizonVisibilityStatus.ALWAYS_ABOVE -> "No Sunset"
        solar.polarState == HorizonVisibilityStatus.ALWAYS_BELOW -> "No Sunrise"
        else -> "—"
    }

    // Remaining daylight & next Sunrise/Sunset countdown
    val (countdownLabel, remainingDaylightText) = remember(
        activeEpochMillis, solar, tomorrowSolar
    ) {
        when (solar.polarState) {
            HorizonVisibilityStatus.ALWAYS_ABOVE -> "24h Midnight Sun" to "24h 0m"
            HorizonVisibilityStatus.ALWAYS_BELOW -> "Polar Night" to "0h 0m"
            HorizonVisibilityStatus.NORMAL -> {
                val rise = solar.sunriseMillis
                val set = solar.sunsetMillis
                when {
                    rise != null && activeEpochMillis < rise -> {
                        val minsUntilRise = ((rise - activeEpochMillis) / 60_000L).toInt().coerceAtLeast(1)
                        val totalDay = LunarAstronomyEngine.formatDurationMinutes(solar.daylightMinutes)
                        "Sunrise in ${LunarAstronomyEngine.formatDurationMinutes(minsUntilRise)}" to totalDay
                    }
                    rise != null && set != null && activeEpochMillis in rise..set -> {
                        val minsLeft = ((set - activeEpochMillis) / 60_000L).toInt().coerceAtLeast(0)
                        val dur = LunarAstronomyEngine.formatDurationMinutes(minsLeft)
                        "Sunset in $dur" to dur
                    }
                    else -> {
                        val nextRise = tomorrowSolar.sunriseMillis
                        val label = if (nextRise != null && nextRise > activeEpochMillis) {
                            val minsUntil = ((nextRise - activeEpochMillis) / 60_000L).toInt().coerceAtLeast(1)
                            "Sunrise in ${LunarAstronomyEngine.formatDurationMinutes(minsUntil)}"
                        } else {
                            "After Sunset"
                        }
                        label to "Ended"
                    }
                }
            }
        }
    }

    val totalDaylightText = LunarAstronomyEngine.formatDurationMinutes(solar.daylightMinutes)
    val sunPositionText = if (sunNow.isDaytime) {
        "${sunNow.altitudeDeg.roundToInt()}° ${sunNow.compassDirection}"
    } else {
        "Below (${sunNow.altitudeDeg.roundToInt()}°)"
    }

    // Dynamic atmospheric sky stage colors matching Daytime / Sunset-Golden Hour / Night
    val isSunsetOrGolden = sunNow.isGoldenHour
    val isDaytime = sunNow.isDaytime && !isSunsetOrGolden
    val stageColors = when {
        isSunsetOrGolden -> listOf(Color(0xFF4C1D57), Color(0xFFC2410C), Color(0xFFF59E0B))
        isDaytime -> listOf(Color(0xFF1D4ED8), Color(0xFF38BDF8), Color(0xFFFBBF24))
        else -> listOf(Color(0xFF0B1026), Color(0xFF1E1B4B), Color(0xFF312E81))
    }
    val arcDayBrush = if (isSunsetOrGolden) {
        Brush.horizontalGradient(listOf(Color(0xFFFB923C), Color(0xFFF43F5E), Color(0xFFFDE047), Color(0xFFFB923C)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFFFB923C), Color(0xFFFDE047), Color(0xFFF59E0B)))
    }
    val sunCoreColor = when {
        isSunsetOrGolden -> Color(0xFFFF9F43)
        isDaytime -> Color(0xFFFFE066)
        else -> Color(0xFF93C5FD)
    }

    // Haptic step trackers for dragging across the solar arc
    var lastHalfHourStep by remember { mutableIntStateOf((activeMinute / 30f).roundToInt()) }
    var lastSolarZone by remember { mutableIntStateOf(if (sunNow.isDaytime) 1 else 0) }

    WeatherGlassCard(
        title = "Sunrise & Sunset",
        titleIcon = if (sunNow.isDaytime) Icons.Rounded.WbSunny else Icons.Rounded.WbTwilight,
        trailingHeader = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isScrubbed) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.chipActiveBg)
                            .clickable {
                                haptics.confirm()
                                isScrubbed = false
                                scrubbedMinute = liveMinuteOfDay
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("sunrise_card_reset_now")
                    ) {
                        Text(
                            text = "Now",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.onSkyPrimary
                        )
                    }
                }
                Text(
                    text = countdownLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isSunsetOrGolden) Color(0xFFFB923C) else palette.accent,
                    maxLines = 1
                )
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_sunrise_sunset_card")
    ) {
        // Top Sunrise & Sunset Time Columns
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Text(
                    text = "SUNRISE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.onSkySecondary.copy(alpha = 0.78f)
                )
                Text(
                    text = sunriseStr,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.onSkyPrimary,
                    maxLines = 1
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (isScrubbed) "EXPLORING" else "LOCAL TIME",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.onSkySecondary.copy(alpha = 0.74f)
                )
                Text(
                    text = LunarAstronomyEngine.formatTime(activeEpochMillis, tz, prefs.use24HourTime),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.accent,
                    maxLines = 1
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "SUNSET",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.onSkySecondary.copy(alpha = 0.78f)
                )
                Text(
                    text = sunsetStr,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.onSkyPrimary,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Interactive Curved Solar Trajectory Stage (draggable across 24 hours!)
        val stageShape = RoundedCornerShape(18.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(142.dp)
                .clip(stageShape)
                .background(Brush.verticalGradient(stageColors))
                .border(0.8.dp, Color(0x38FFFFFF), stageShape)
                .pointerInput(dayStartMillis, solar) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            isScrubbed = true
                            scrubbedMinute = frac * 1435f
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val newMin = frac * 1435f
                            scrubbedMinute = newMin

                            val step30 = (newMin / 30f).roundToInt()
                            if (step30 != lastHalfHourStep) {
                                lastHalfHourStep = step30
                                haptics.tick()
                            }
                            val candidateMs = dayStartMillis + (newMin.roundToInt() * 60_000L)
                            val newZone = when {
                                solar.sunriseMillis != null && solar.sunsetMillis != null &&
                                    candidateMs in solar.sunriseMillis..solar.sunsetMillis -> 1
                                else -> 0
                            }
                            if (newZone != lastSolarZone) {
                                lastSolarZone = newZone
                                haptics.milestone()
                            }
                        }
                    )
                }
                .testTag("sunrise_arc_scrubber")
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                if (trajectory.size < 2) return@Canvas
                val w = size.width
                val h = size.height
                val padX = 14.dp.toPx()
                val usableW = (w - padX * 2f).coerceAtLeast(1f)
                val padTop = 18.dp.toPx()
                val padBottom = 26.dp.toPx()

                val minAlt = (trajectory.minOf { it.altitudeDeg }).coerceAtMost(-20.0)
                val maxAlt = (trajectory.maxOf { it.altitudeDeg }).coerceAtLeast(20.0)
                val altRange = max(40.0, maxAlt - minAlt)

                fun altToY(alt: Double): Float {
                    val frac = ((alt - minAlt) / altRange).toFloat().coerceIn(0f, 1f)
                    return (h - padBottom) - frac * (h - padTop - padBottom)
                }

                fun hourToX(hr: Double): Float {
                    return padX + ((hr / 24.0).toFloat().coerceIn(0f, 1f)) * usableW
                }

                val horizonY = altToY(0.0)

                // Dark translucent night region below the horizon line
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x55080D1F), Color(0xAA060917)),
                        startY = horizonY,
                        endY = h
                    ),
                    topLeft = Offset(0f, horizonY),
                    size = Size(w, (h - horizonY).coerceAtLeast(0f))
                )

                val pts = trajectory.map { s -> Offset(hourToX(s.hourOfDay), altToY(s.altitudeDeg)) }

                // Warm glowing daylight dome fill above the horizon
                val abovePath = Path().apply {
                    moveTo(pts.first().x, horizonY)
                    pts.forEach { pt ->
                        lineTo(pt.x, pt.y.coerceAtMost(horizonY))
                    }
                    lineTo(pts.last().x, horizonY)
                    close()
                }
                drawPath(
                    path = abovePath,
                    brush = Brush.verticalGradient(
                        colors = if (isSunsetOrGolden) {
                            listOf(Color(0x70FDE047), Color(0x45FB923C), Color(0x0AFFFFFF))
                        } else {
                            listOf(Color(0x66FDE047), Color(0x30F59E0B), Color(0x08FFFFFF))
                        },
                        startY = padTop,
                        endY = horizonY
                    )
                )

                // Dashed Horizon (0°) line
                drawLine(
                    color = Color.White.copy(alpha = 0.52f),
                    start = Offset(padX, horizonY),
                    end = Offset(w - padX, horizonY),
                    strokeWidth = 1.6f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )

                // Draw solar trajectory curve segment-by-segment (glowing golden above horizon, indigo below)
                for (i in 0 until pts.lastIndex) {
                    val p0 = pts[i]
                    val p1 = pts[i + 1]
                    val midAlt = (trajectory[i].altitudeDeg + trajectory[i + 1].altitudeDeg) * 0.5
                    if (midAlt >= 0.0) {
                        drawLine(
                            brush = arcDayBrush,
                            start = p0,
                            end = p1,
                            strokeWidth = 4.6f,
                            cap = StrokeCap.Round
                        )
                    } else {
                        drawLine(
                            color = Color(0xFF93C5FD).copy(alpha = 0.42f),
                            start = p0,
                            end = p1,
                            strokeWidth = 2.8f,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Sunrise horizon node
                solar.sunriseMillis?.let { riseMs ->
                    val riseHr = ((riseMs - dayStartMillis) / 3_600_000.0).coerceIn(0.0, 24.0)
                    val rx = hourToX(riseHr)
                    drawCircle(color = Color(0xFFFDE047), radius = 6.5f, center = Offset(rx, horizonY))
                    drawCircle(color = Color.White, radius = 3.2f, center = Offset(rx, horizonY))
                }

                // Sunset horizon node
                solar.sunsetMillis?.let { setMs ->
                    val setHr = ((setMs - dayStartMillis) / 3_600_000.0).coerceIn(0.0, 24.0)
                    val sx = hourToX(setHr)
                    drawCircle(color = Color(0xFFFB7185), radius = 6.5f, center = Offset(sx, horizonY))
                    drawCircle(color = Color.White, radius = 3.2f, center = Offset(sx, horizonY))
                }

                // Current / scrubbed time marker vertical line + animated glowing Sun orb
                val sunHr = activeMinute / 60.0
                val sunX = hourToX(sunHr)
                val sunY = altToY(sunNow.altitudeDeg)

                drawLine(
                    color = Color.White.copy(alpha = 0.34f),
                    start = Offset(sunX, padTop * 0.6f),
                    end = Offset(sunX, h - padBottom * 0.6f),
                    strokeWidth = 1.6f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                )

                val haloRadius = (if (sunNow.isDaytime) 24f else 17f) * glowPulse
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            sunCoreColor.copy(alpha = if (sunNow.isDaytime) 0.72f else 0.40f),
                            sunCoreColor.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = Offset(sunX, sunY),
                        radius = haloRadius
                    ),
                    radius = haloRadius,
                    center = Offset(sunX, sunY)
                )
                drawCircle(
                    color = Color.White,
                    radius = if (sunNow.isDaytime) 8.5f else 6.5f,
                    center = Offset(sunX, sunY)
                )
                drawCircle(
                    color = sunCoreColor,
                    radius = if (sunNow.isDaytime) 6.2f else 4.2f,
                    center = Offset(sunX, sunY)
                )
            }

            // Bottom subtle clock ticks overlaid cleanly inside stage
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val ticks = if (prefs.use24HourTime) listOf("00:00", "06:00", "12:00", "18:00", "24:00")
                else listOf("12 AM", "6 AM", "12 PM", "6 PM", "12 AM")
                ticks.forEach { t ->
                    Text(
                        text = t,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.74f)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Bottom 3-Column Metrics: Sun Position • Remaining Daylight • Total Daylight
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SolarSummaryPill(
                label = "Sun Position",
                value = sunPositionText,
                dotColor = sunCoreColor,
                modifier = Modifier.weight(1f)
            )
            SolarSummaryPill(
                label = "Remaining",
                value = remainingDaylightText,
                dotColor = Color(0xFFFB923C),
                modifier = Modifier.weight(1f)
            )
            SolarSummaryPill(
                label = "Daylight",
                value = totalDaylightText,
                dotColor = Color(0xFFFDE047),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SolarSummaryPill(
    label: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.chipBg)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.onSkySecondary.copy(alpha = 0.80f),
                maxLines = 1
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.onSkyPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
