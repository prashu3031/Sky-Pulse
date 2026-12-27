package com.example.weather.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldGood
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.astronomy.CompleteMoonSnapshot
import com.example.weather.astronomy.HorizonVisibilityStatus
import com.example.weather.astronomy.LunarAstronomyEngine
import com.example.weather.astronomy.MoonViewingRating
import com.example.weather.astronomy.RealisticMoonSphere
import com.example.weather.model.UserPreferences
import com.example.weather.model.WeatherBundle
import java.util.Locale

/**
 * Apple Weather-inspired Moon & Astronomy Overview Card placed on the main Home dashboard.
 * Tapping anywhere on the card navigates to the dedicated Moon & Astronomy detail screen.
 */
@Composable
fun MoonOverviewCard(
    bundle: WeatherBundle,
    prefs: UserPreferences,
    sharedSnapshot: CompleteMoonSnapshot? = null,
    onOpenMoonDetail: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current

    // Single Source of Truth: consume the ViewModel-managed CompleteMoonSnapshot so Home and
    // MoonDetailScreen always display identical moonrise, moonset, illumination, age, and visibility.
    val snapshot: CompleteMoonSnapshot = sharedSnapshot ?: remember(
        bundle.location.id,
        bundle.location.latitude,
        bundle.location.longitude,
        bundle.fetchedAtMillis,
        prefs.use24HourTime
    ) {
        LunarAstronomyEngine.computeCompleteSnapshot(
            location = bundle.location,
            epochMillis = bundle.fetchedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
            weatherBundle = bundle,
            use24HourTime = prefs.use24HourTime
        )
    }

    val inst = snapshot.instant
    val day = snapshot.dayEvents
    val tz = snapshot.timeZone
    val vis = snapshot.visibilityForecast

    val riseText = when {
        day.moonriseMillis != null -> LunarAstronomyEngine.formatTime(day.moonriseMillis, tz, prefs.use24HourTime)
        day.horizonStatus == HorizonVisibilityStatus.ALWAYS_ABOVE -> "All Day"
        day.horizonStatus == HorizonVisibilityStatus.ALWAYS_BELOW -> "Below"
        else -> "None"
    }
    val setText = when {
        day.moonsetMillis != null -> LunarAstronomyEngine.formatTime(day.moonsetMillis, tz, prefs.use24HourTime)
        day.horizonStatus == HorizonVisibilityStatus.ALWAYS_ABOVE -> "All Day"
        day.horizonStatus == HorizonVisibilityStatus.ALWAYS_BELOW -> "Below"
        else -> "None"
    }
    val nextFullCountdown = LunarAstronomyEngine.formatDaysCountdown(snapshot.nextFullMoon.daysFromNow)
    val nextNewDate = LunarAstronomyEngine.formatDateShort(snapshot.nextNewMoon.epochMillis, tz)
    val lunarAgeText = String.format(Locale.US, "%.1f days", inst.lunarAgeDays)

    val ratingColor = when (vis.rating) {
        MoonViewingRating.EXCELLENT -> EmeraldGood
        MoonViewingRating.GOOD -> Color(0xFF38BDF8)
        MoonViewingRating.FAIR -> AmberWarning
        MoonViewingRating.POOR, MoonViewingRating.BELOW_HORIZON -> palette.onSkySecondary
    }

    WeatherGlassCard(
        title = inst.phaseType.label,
        titleIcon = Icons.Rounded.NightsStay,
        trailingHeader = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Details",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.accent
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Open detailed Moon and Astronomy screen",
                    tint = palette.accent,
                    modifier = Modifier.size(16.dp)
                )
            }
        },
        onClick = onOpenMoonDetail,
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_moon_overview_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Left: Crisp key-value lunar metrics (Apple Weather style)
            Column(
                modifier = Modifier.weight(1.25f),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                MoonStatRow("Illumination", "${inst.illuminationPct}%")
                HorizontalDivider(color = palette.divider)
                MoonStatRow("Moonrise", riseText)
                HorizontalDivider(color = palette.divider)
                MoonStatRow("Moonset", setText)
                HorizontalDivider(color = palette.divider)
                MoonStatRow("Next Full Moon", nextFullCountdown)
                HorizontalDivider(color = palette.divider)
                MoonStatRow("Next New Moon", nextNewDate)
                HorizontalDivider(color = palette.divider)
                MoonStatRow("Lunar Age", lunarAgeText)
            }

            // Right: Frameless photorealistic 3D Moon floating seamlessly inside the card
            val visualTiltDeg = (inst.parallacticAngleDeg * 0.28).toFloat().coerceIn(-22f, 22f)
            RealisticMoonSphere(
                phaseAngleDeg = inst.phaseAngleDeg,
                latitudeDeg = bundle.location.latitude,
                size = 114.dp,
                renderPx = 280,
                showStarryBackdrop = false,
                showAtmosphericGlow = true,
                subtleFloatMotion = true,
                rotationDeg = visualTiltDeg,
                contentDescription = "${inst.phaseType.label}, ${inst.illuminationPct}% illuminated"
            )
        }

        Spacer(Modifier.height(12.dp))

        // Compact Moon Visibility Forecast banner combining live clouds + astronomical orbit
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.chipBg)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(ratingColor.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = ratingColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Moon Visibility • ${vis.rating.label}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = ratingColor,
                        maxLines = 1
                    )
                }
                Text(
                    text = vis.bestWindowText?.let { "${vis.headline} Best: $it" } ?: vis.headline,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onSkySecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MoonStatRow(label: String, value: String) {
    val palette = LocalSkyPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = palette.onSkySecondary.copy(alpha = 0.85f),
            maxLines = 1
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.onSkyPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
