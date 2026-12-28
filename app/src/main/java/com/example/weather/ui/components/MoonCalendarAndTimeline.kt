package com.example.weather.ui.components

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.astronomy.HorizonVisibilityStatus
import com.example.weather.astronomy.LunarAstronomyEngine
import com.example.weather.astronomy.LunarCalendarDay
import com.example.weather.astronomy.MoonDayEvents
import com.example.weather.astronomy.MoonInstantData
import com.example.weather.astronomy.MoonPhaseType
import com.example.weather.astronomy.RealisticMoonSphere
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Interactive Moonrise & Moonset 24-hour altitude curve timeline card.
 * Shows the horizon line, shaded above-horizon visibility arc, moonrise/moonset/transit markers,
 * and the glowing selected/current time indicator dot.
 */
@Composable
fun MoonriseTimelineCard(
    dayEvents: MoonDayEvents,
    selectedInstant: MoonInstantData,
    selectedHourFraction: Double, // 0.0..24.0
    timeZone: TimeZone,
    use24Hour: Boolean,
    onHourSelected: ((Double) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    val samples = dayEvents.samples

    val riseLabel = when {
        dayEvents.moonriseMillis != null -> LunarAstronomyEngine.formatTime(dayEvents.moonriseMillis, timeZone, use24Hour)
        dayEvents.horizonStatus == HorizonVisibilityStatus.ALWAYS_ABOVE -> "Circumpolar"
        dayEvents.horizonStatus == HorizonVisibilityStatus.ALWAYS_BELOW -> "Below Horizon"
        else -> "No Rise Today"
    }
    val setLabel = when {
        dayEvents.moonsetMillis != null -> LunarAstronomyEngine.formatTime(dayEvents.moonsetMillis, timeZone, use24Hour)
        dayEvents.horizonStatus == HorizonVisibilityStatus.ALWAYS_ABOVE -> "Always Up"
        dayEvents.horizonStatus == HorizonVisibilityStatus.ALWAYS_BELOW -> "Below Horizon"
        else -> "No Set Today"
    }
    val peakLabel = dayEvents.transitMillis?.let {
        "${dayEvents.peakAltitudeDeg.roundToInt()}° at ${LunarAstronomyEngine.formatTime(it, timeZone, use24Hour)}"
    } ?: "${dayEvents.peakAltitudeDeg.roundToInt()}°"

    WeatherGlassCard(
        title = "Moonrise & Moonset Timeline",
        titleIcon = Icons.Rounded.Timeline,
        trailingHeader = {
            Text(
                text = if (selectedInstant.isAboveHorizon) {
                    "Alt ${selectedInstant.altitudeDeg.roundToInt()}° • ${selectedInstant.compassDirection}"
                } else {
                    "Below Horizon (${selectedInstant.altitudeDeg.roundToInt()}°)"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (selectedInstant.isAboveHorizon) palette.accent else palette.onSkySecondary
            )
        },
        modifier = modifier.fillMaxWidth()
    ) {
        // Horizon & Altitude Curve Canvas
        val curveAboveColor = if (palette.isLightSurface) Color(0xFF0284C7) else Color(0xFF93C5FD)
        val curveBelowColor = palette.onSkySecondary.copy(alpha = 0.35f)
        val horizonColor = palette.onSkySecondary.copy(alpha = 0.42f)

        val dragModifier = if (onHourSelected != null) {
            var lastQuarterHour = (selectedHourFraction * 4.0).roundToInt()
            Modifier
                .pointerInput(dayEvents.dateMillisStartOfDay) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        haptics.tick()
                        onHourSelected(frac * 23.98)
                    }
                }
                .pointerInput(dayEvents.dateMillisStartOfDay) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val hr = frac * 23.98
                        val step = (hr * 4.0).roundToInt()
                        if (step != lastQuarterHour) {
                            lastQuarterHour = step
                            haptics.tick()
                        }
                        onHourSelected(hr)
                    }
                }
        } else Modifier

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .padding(vertical = 4.dp)
                .then(dragModifier)
                .testTag("moonrise_timeline_canvas")
        ) {
            if (samples.size < 2) return@Canvas
            val w = size.width
            val h = size.height
            val padY = 12f
            val minAlt = -75.0
            val maxAlt = 75.0
            val span = maxAlt - minAlt

            fun altToY(alt: Double): Float {
                val frac = ((alt.coerceIn(minAlt, maxAlt) - minAlt) / span).toFloat()
                return (h - padY) - frac * (h - padY * 2f)
            }

            val horizonY = altToY(0.0)

            // Subtle night/above-horizon tint band
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(curveAboveColor.copy(alpha = 0.14f), Color.Transparent),
                    startY = 0f,
                    endY = horizonY
                ),
                size = androidx.compose.ui.geometry.Size(w, horizonY)
            )

            // Dashed Horizon (0°) reference line
            drawLine(
                color = horizonColor,
                start = Offset(0f, horizonY),
                end = Offset(w, horizonY),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            )

            val pts = samples.map { s ->
                val x = ((s.hourOfDay / 24.0).toFloat().coerceIn(0f, 1f)) * w
                Offset(x, altToY(s.altitudeDeg))
            }

            // Shaded visibility area wherever the Moon is above the horizon
            val aboveFillPath = Path().apply {
                moveTo(pts.first().x, horizonY)
                pts.forEach { pt ->
                    lineTo(pt.x, pt.y.coerceAtMost(horizonY))
                }
                lineTo(pts.last().x, horizonY)
                close()
            }
            drawPath(
                path = aboveFillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(curveAboveColor.copy(alpha = 0.36f), curveAboveColor.copy(alpha = 0.04f)),
                    startY = padY,
                    endY = horizonY
                )
            )

            // Full smooth curve (drawn segment-by-segment so above-horizon glows bright & below is muted)
            for (i in 0 until pts.lastIndex) {
                val p0 = pts[i]
                val p1 = pts[i + 1]
                val midAlt = (samples[i].altitudeDeg + samples[i + 1].altitudeDeg) / 2.0
                drawLine(
                    color = if (midAlt >= 0.0) curveAboveColor else curveBelowColor,
                    start = p0,
                    end = p1,
                    strokeWidth = if (midAlt >= 0.0) 4.5f else 2.8f,
                    cap = StrokeCap.Round
                )
            }

            // Moonrise & Moonset horizon crossing markers
            dayEvents.moonriseMillis?.let { riseMs ->
                val hrs = ((riseMs - dayEvents.dateMillisStartOfDay) / 3_600_000.0).toFloat().coerceIn(0f, 24f)
                val rx = (hrs / 24f) * w
                drawCircle(color = AmberWarning, radius = 6.5f, center = Offset(rx, horizonY))
                drawCircle(color = Color.White, radius = 3.2f, center = Offset(rx, horizonY))
            }
            dayEvents.moonsetMillis?.let { setMs ->
                val hrs = ((setMs - dayEvents.dateMillisStartOfDay) / 3_600_000.0).toFloat().coerceIn(0f, 24f)
                val sx = (hrs / 24f) * w
                drawCircle(color = Color(0xFFA78BFA), radius = 6.5f, center = Offset(sx, horizonY))
                drawCircle(color = Color.White, radius = 3.2f, center = Offset(sx, horizonY))
            }

            // Current / scrubbed time vertical indicator + glowing moon marker
            val selX = ((selectedHourFraction / 24.0).toFloat().coerceIn(0f, 1f)) * w
            val selY = altToY(selectedInstant.altitudeDeg)
            drawLine(
                color = palette.onSkyPrimary.copy(alpha = 0.32f),
                start = Offset(selX, padY),
                end = Offset(selX, h - padY),
                strokeWidth = 1.8f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
            )
            drawCircle(
                color = curveAboveColor.copy(alpha = 0.32f),
                radius = 14f,
                center = Offset(selX, selY)
            )
            drawCircle(
                color = Color.White,
                radius = 7f,
                center = Offset(selX, selY)
            )
            drawCircle(
                color = if (selectedInstant.isAboveHorizon) Color(0xFF0EA5E9) else Color(0xFF64748B),
                radius = 4f,
                center = Offset(selX, selY)
            )
        }

        // X-axis clock ticks
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val ticks = if (use24Hour) listOf("00:00", "06:00", "12:00", "18:00", "24:00")
            else listOf("12 AM", "6 AM", "12 PM", "6 PM", "12 AM")
            ticks.forEach { t ->
                Text(
                    text = t,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.onSkySecondary.copy(alpha = 0.72f)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Summary pills for Moonrise / Peak Transit / Moonset
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TimelineMetricPill("Moonrise", riseLabel, AmberWarning, Modifier.weight(1f))
            TimelineMetricPill("Peak Alt", peakLabel, Color(0xFF38BDF8), Modifier.weight(1f))
            TimelineMetricPill("Moonset", setLabel, Color(0xFFA78BFA), Modifier.weight(1f))
        }
        if (onHourSelected != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Tap or drag the altitude curve to scrub time of day",
                style = MaterialTheme.typography.labelSmall,
                color = palette.onSkySecondary.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun TimelineMetricPill(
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
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Interactive monthly Lunar Calendar showing every date of the month with a miniature
 * photorealistic Moon phase sphere, clear Full/New/First/Last Quarter markers, month switcher,
 * and tap-to-inspect any date.
 */
@Composable
fun InteractiveLunarCalendarCard(
    year: Int,
    monthZeroBased: Int,
    days: List<LunarCalendarDay>,
    selectedDayOfMonth: Int,
    latitudeDeg: Double,
    timeZone: TimeZone,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (LunarCalendarDay) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current

    val monthTitle = remember(year, monthZeroBased, timeZone.id) {
        val c = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, monthZeroBased, 1)
        }
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).apply { this.timeZone = timeZone }.format(c.time)
    }

    val leadingEmptySlots = remember(year, monthZeroBased, timeZone.id) {
        val c = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, monthZeroBased, 1)
        }
        // Sunday = 1 -> 0 leading empty cells
        (c.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
    }

    WeatherGlassCard(
        title = "Lunar Calendar",
        titleIcon = Icons.Rounded.CalendarMonth,
        modifier = modifier.fillMaxWidth()
    ) {
        // Month navigation bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = {
                    haptics.milestone()
                    onPreviousMonth()
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("lunar_calendar_prev_month")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Previous month",
                    tint = palette.onSkyPrimary
                )
            }
            Text(
                text = monthTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.onSkyPrimary
            )
            IconButton(
                onClick = {
                    haptics.milestone()
                    onNextMonth()
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("lunar_calendar_next_month")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Next month",
                    tint = palette.onSkyPrimary
                )
            }
        }

        // Weekday headers
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { dow ->
                Text(
                    text = dow,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.onSkySecondary.copy(alpha = 0.76f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Calendar grid rows (6 max weeks)
        val totalSlots = leadingEmptySlots + days.size
        val rowCount = (totalSlots + 6) / 7

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (r in 0 until rowCount) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (c in 0 until 7) {
                        val slotIndex = r * 7 + c
                        val dayIndex = slotIndex - leadingEmptySlots
                        val calDay = days.getOrNull(dayIndex)
                        if (calDay == null) {
                            Spacer(modifier = Modifier.weight(1f))
                        } else {
                            val isSelected = calDay.dayOfMonth == selectedDayOfMonth
                            val majorBadge = when (calDay.majorPhaseLabel) {
                                MoonPhaseType.FULL_MOON -> if (calDay.isSupermoon) "Super" else "Full"
                                MoonPhaseType.NEW_MOON -> "New"
                                MoonPhaseType.FIRST_QUARTER -> "1st"
                                MoonPhaseType.LAST_QUARTER -> "Last"
                                else -> null
                            }
                            val badgeColor = when (calDay.majorPhaseLabel) {
                                MoonPhaseType.FULL_MOON -> AmberWarning
                                MoonPhaseType.NEW_MOON -> Color(0xFF94A3B8)
                                MoonPhaseType.FIRST_QUARTER, MoonPhaseType.LAST_QUARTER -> Color(0xFF38BDF8)
                                else -> Color.Transparent
                            }

                            val cellShape = RoundedCornerShape(12.dp)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(cellShape)
                                    .background(
                                        when {
                                            isSelected -> palette.chipActiveBg
                                            calDay.isToday -> palette.chipBg
                                            else -> Color.Transparent
                                        }
                                    )
                                    .border(
                                        width = when {
                                            isSelected -> 1.5.dp
                                            calDay.isToday -> 1.dp
                                            else -> 0.dp
                                        },
                                        color = when {
                                            isSelected -> palette.accent
                                            calDay.isToday -> palette.cardBorder
                                            else -> Color.Transparent
                                        },
                                        shape = cellShape
                                    )
                                    .clickable {
                                        haptics.confirm()
                                        onSelectDay(calDay)
                                    }
                                    .padding(vertical = 6.dp, horizontal = 2.dp)
                                    .testTag("lunar_cal_day_${calDay.dayOfMonth}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${calDay.dayOfMonth}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected || calDay.isToday) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected || calDay.isToday) palette.onSkyPrimary else palette.onSkySecondary,
                                    maxLines = 1
                                )
                                RealisticMoonSphere(
                                    phaseAngleDeg = calDay.phaseAngleDeg,
                                    latitudeDeg = latitudeDeg,
                                    size = 24.dp,
                                    renderPx = 56,
                                    animateTransitions = false,
                                    contentDescription = "Day ${calDay.dayOfMonth} ${calDay.phaseType.label}"
                                )
                                Text(
                                    text = majorBadge ?: "${calDay.illuminationPct}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontWeight = if (majorBadge != null) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (majorBadge != null) badgeColor else palette.onSkySecondary.copy(alpha = 0.65f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Compact legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalendarLegendItem("Full", AmberWarning)
            CalendarLegendItem("New", Color(0xFF94A3B8))
            CalendarLegendItem("1st / Last Qtr", Color(0xFF38BDF8))
            CalendarLegendItem("Tap any date", palette.accent)
        }
    }
}

@Composable
private fun CalendarLegendItem(label: String, color: Color) {
    val palette = LocalSkyPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.onSkySecondary.copy(alpha = 0.80f)
        )
    }
}
