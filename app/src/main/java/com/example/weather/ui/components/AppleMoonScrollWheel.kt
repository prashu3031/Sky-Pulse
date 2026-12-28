package com.example.weather.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow

/**
 * Apple Weather-inspired transparent horizontal precision ruler scroll wheel for scrubbing
 * across the lunar cycle (-30 days to +30 days) with continuous hour-by-hour precision,
 * smooth velocity fling inertia, tactile tick/day-boundary haptics, alpha-feathered edges
 * that blend seamlessly into any sky gradient, tall midnight ticks, fine 2-hour ticks,
 * centered sky-blue pointer triangle, and uppercase day labels.
 */
@Composable
fun AppleMoonScrollWheel(
    selectedEpochMillis: Long,
    todayStartMillis: Long,
    timeZone: TimeZone,
    onEpochChanged: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val density = LocalDensity.current
    val haptics = LocalSkyPulseHaptics.current
    val textMeasurer = rememberTextMeasurer()
    val scope = rememberCoroutineScope()

    // Ruler scale: 144dp per full day (12 fine ticks per day = 2 hours per tick = 12dp per tick)
    val dayWidthPx = with(density) { 144.dp.toPx() }
    val pxPerHour = dayWidthPx / 24f
    val minHours = -30f * 24f // -30 days
    val maxHours = 30f * 24f  // +30 days

    // Hours elapsed since today's 00:00 local midnight
    val externalHours = ((selectedEpochMillis - todayStartMillis) / 3_600_000.0).toFloat()
        .coerceIn(minHours, maxHours)

    val wheelHours = remember { Animatable(externalHours) }
    var lastHapticDay by remember { mutableIntStateOf(floor(externalHours / 24f).toInt()) }
    var lastHapticTick by remember { mutableIntStateOf(floor(externalHours / 2f).toInt()) }

    // Sync external programmatic date changes (calendar tap / "Now" button) into the wheel smoothly
    LaunchedEffect(externalHours) {
        if (!wheelHours.isRunning && abs(wheelHours.value - externalHours) > 0.2f) {
            wheelHours.animateTo(externalHours)
            lastHapticDay = floor(externalHours / 24f).toInt()
            lastHapticTick = floor(externalHours / 2f).toInt()
        }
    }

    val weekdayFmt = remember(timeZone.id) {
        SimpleDateFormat("EEEE", Locale.getDefault()).apply { this.timeZone = timeZone }
    }
    val shortDateFmt = remember(timeZone.id) {
        SimpleDateFormat("EEE d", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    fun formatDayHeader(dayOffset: Int): String {
        return when (dayOffset) {
            0 -> "TODAY"
            -1 -> "YESTERDAY"
            1 -> "TOMORROW"
            in -6..6 -> {
                val ms = todayStartMillis + dayOffset * 86_400_000L + 43_200_000L
                weekdayFmt.format(Date(ms)).uppercase(Locale.getDefault())
            }
            else -> {
                val ms = todayStartMillis + dayOffset * 86_400_000L + 43_200_000L
                shortDateFmt.format(Date(ms)).uppercase(Locale.getDefault())
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(78.dp)
            .pointerInput(todayStartMillis, dayWidthPx) {
                val velocityTracker = VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
                        scope.launch { wheelHours.stop() }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        // Dragging left (-dragAmount) advances time forward just like Apple Weather's wheel
                        val deltaHours = -dragAmount / pxPerHour
                        val target = (wheelHours.value + deltaHours).coerceIn(minHours, maxHours)
                        scope.launch {
                            wheelHours.snapTo(target)
                            val curDay = floor(target / 24f).toInt()
                            val curTick = floor(target / 2f).toInt()
                            if (curDay != lastHapticDay) {
                                lastHapticDay = curDay
                                lastHapticTick = curTick
                                haptics.wheelDaySnap()
                            } else if (curTick != lastHapticTick) {
                                lastHapticTick = curTick
                                haptics.wheelDetent()
                            }
                            onEpochChanged(todayStartMillis + (target * 3_600_000L).toLong(), true)
                        }
                    },
                    onDragEnd = {
                        val velPxPerSec = velocityTracker.calculateVelocity().x
                        val velHoursPerSec = (-velPxPerSec / pxPerHour).coerceIn(-220f, 220f)
                        scope.launch {
                            wheelHours.updateBounds(lowerBound = minHours, upperBound = maxHours)
                            if (abs(velHoursPerSec) > 3f) {
                                wheelHours.animateDecay(
                                    initialVelocity = velHoursPerSec,
                                    animationSpec = exponentialDecay(frictionMultiplier = 2.1f)
                                ) {
                                    val curDay = floor(value / 24f).toInt()
                                    val curTick = floor(value / 2f).toInt()
                                    if (curDay != lastHapticDay) {
                                        lastHapticDay = curDay
                                        lastHapticTick = curTick
                                        haptics.wheelDaySnap()
                                    } else if (curTick != lastHapticTick) {
                                        lastHapticTick = curTick
                                        haptics.wheelDetent()
                                    }
                                    onEpochChanged(todayStartMillis + (value * 3_600_000L).toLong(), true)
                                }
                            }
                            haptics.wheelSettle()
                            onEpochChanged(todayStartMillis + (wheelHours.value * 3_600_000L).toLong(), false)
                        }
                    },
                    onDragCancel = {
                        onEpochChanged(todayStartMillis + (wheelHours.value * 3_600_000L).toLong(), false)
                    }
                )
            }
            .testTag("moon_scroll_wheel")
    ) {
        val majorTickColor = palette.onSkyPrimary
        val minorTickColor = palette.onSkySecondary
        val activeLabelColor = palette.onSkyPrimary
        val inactiveLabelColor = palette.onSkySecondary
        val pointerColor = if (palette.isLightSurface) palette.accent else Color(0xFF38BDF8)

        // Pre-cache measured day headers so fling/scroll frames never re-run text shaping
        val measuredActiveCache = remember(todayStartMillis, timeZone.id, activeLabelColor) {
            HashMap<Int, androidx.compose.ui.text.TextLayoutResult>()
        }
        val measuredInactiveCache = remember(todayStartMillis, timeZone.id, inactiveLabelColor) {
            HashMap<Int, androidx.compose.ui.text.TextLayoutResult>()
        }
        val activeStyle = remember(activeLabelColor) {
            TextStyle(
                color = activeLabelColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp
            )
        }
        val inactiveStyle = remember(inactiveLabelColor) {
            TextStyle(
                color = inactiveLabelColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp
            )
        }
        val triPath = remember { Path() }

        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read wheelHours strictly inside DrawScope so drag & fling decay cause ZERO recompositions
            val currentHours = wheelHours.value
            val activeDayIndex = floor(currentHours / 24f).toInt()
            val w = size.width
            val centerX = w / 2f
            val tickTop = 6.dp.toPx()
            val tickBottom = 38.dp.toPx()
            val minorTop = 9.dp.toPx()
            val minorBottom = 35.dp.toPx()
            val labelY = 46.dp.toPx()

            // Determine visible day window across viewport width
            val visibleHoursHalf = (w / 2f) / pxPerHour + 24f
            val startDay = floor((currentHours - visibleHoursHalf) / 24f).toInt().coerceAtLeast(-30)
            val endDay = floor((currentHours + visibleHoursHalf) / 24f).toInt().coerceAtMost(30)

            val ticksPerDay = 12 // 2-hour fine ticks (Apple Weather ruler density)
            val hoursPerTick = 24f / ticksPerDay

            for (day in startDay..endDay) {
                val dayStartHour = day * 24f
                for (t in 0 until ticksPerDay) {
                    val tickHour = dayStartHour + t * hoursPerTick
                    val x = centerX + (tickHour - currentHours) * pxPerHour
                    if (x < 0f || x > w) continue

                    val isMidnight = (t == 0)
                    val distFrac = (abs(x - centerX) / (w * 0.5f)).coerceIn(0f, 1f)
                    // Smooth transparent feathering at left/right edges — zero opaque overlay masks
                    val edgeAlpha = (1f - distFrac.pow(2.2f)).coerceIn(0f, 1f)
                    if (edgeAlpha < 0.02f) continue

                    if (isMidnight) {
                        drawLine(
                            color = majorTickColor.copy(alpha = 0.94f * edgeAlpha),
                            start = Offset(x, tickTop),
                            end = Offset(x, tickBottom),
                            strokeWidth = 2.1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    } else {
                        drawLine(
                            color = minorTickColor.copy(alpha = 0.50f * edgeAlpha),
                            start = Offset(x, minorTop),
                            end = Offset(x, minorBottom),
                            strokeWidth = 1.25.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Centered uppercase Day label beneath this day's span (noon = dayStartHour + 12h)
                val dayMidX = centerX + (dayStartHour + 12f - currentHours) * pxPerHour
                if (dayMidX > -70f && dayMidX < w + 70f) {
                    val distFrac = (abs(dayMidX - centerX) / (w * 0.52f)).coerceIn(0f, 1f)
                    val labelEdgeAlpha = (1f - distFrac.pow(2.4f)).coerceIn(0f, 1f)
                    if (labelEdgeAlpha > 0.04f) {
                        val isActiveDay = (day == activeDayIndex)
                        val measured = if (isActiveDay) {
                            measuredActiveCache.getOrPut(day) {
                                textMeasurer.measure(formatDayHeader(day), style = activeStyle)
                            }
                        } else {
                            measuredInactiveCache.getOrPut(day) {
                                textMeasurer.measure(formatDayHeader(day), style = inactiveStyle)
                            }
                        }
                        val labelAlpha = if (isActiveDay) {
                            0.96f * labelEdgeAlpha
                        } else {
                            0.64f * labelEdgeAlpha
                        }
                        drawText(
                            textLayoutResult = measured,
                            color = if (isActiveDay) activeLabelColor.copy(alpha = labelAlpha) else inactiveLabelColor.copy(alpha = labelAlpha),
                            topLeft = Offset(dayMidX - measured.size.width / 2f, labelY)
                        )
                    }
                }
            }

            // Fixed sky-blue downward indicator triangle pinned directly at horizontal center
            val triHalfW = 7.dp.toPx()
            val triHeight = 11.dp.toPx()
            val triTop = 4.dp.toPx()
            triPath.reset()
            triPath.moveTo(centerX - triHalfW, triTop)
            triPath.lineTo(centerX + triHalfW, triTop)
            triPath.lineTo(centerX, triTop + triHeight)
            triPath.close()
            drawPath(path = triPath, color = pointerColor)
        }
    }
}
