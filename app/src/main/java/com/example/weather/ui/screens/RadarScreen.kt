package com.example.weather.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalContentBottomPadding
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.astronomy.LunarAstronomyEngine
import com.example.weather.model.RadarLayer
import com.example.weather.model.WeatherFormatter
import com.example.weather.ui.WeatherUiState
import com.example.weather.ui.components.GlassActionPill
import com.example.weather.ui.components.GlassCircleIconButton
import com.example.weather.ui.components.InteractiveRadarMap
import com.example.weather.ui.components.WeatherGlassCard
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import kotlin.math.roundToInt

@Composable
fun RadarScreen(
    uiState: WeatherUiState,
    onSelectLayer: (RadarLayer) -> Unit,
    onFrameIndexChange: (Int) -> Unit,
    onReloadRadar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    val loc = uiState.activeLocation
    val bundle = uiState.activeWeather
    val prefs = uiState.preferences
    val bottomClearance = LocalContentBottomPadding.current
    var isTelemetryExpanded by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        // Dominates the screen adaptively while keeping controls & telemetry accessible via scroll
        val responsiveMapHeight = (maxHeight * 0.56f).coerceIn(380.dp, 620.dp)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = bottomClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Unified top bar matching Home screen circular frosted glass buttons & capsule pills
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Live Weather Radar",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.onSkyPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = loc?.name ?: "Active Location",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.84f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    GlassCircleIconButton(
                        onClick = onReloadRadar,
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Refresh radar feed",
                        isLoading = uiState.isRadarLoading,
                        modifier = Modifier.testTag("radar_refresh_button")
                    )
                }
            }

            // Edge-to-edge capsule layer selector pills matching Home screen frosted controls (zero clipping!)
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(RadarLayer.entries) { layer ->
                        val active = uiState.selectedRadarLayer == layer
                        val layerIcon = when (layer) {
                            RadarLayer.PRECIPITATION -> Icons.Rounded.WaterDrop
                            RadarLayer.CLOUDS -> Icons.Rounded.Cloud
                            RadarLayer.TEMPERATURE -> Icons.Rounded.Thermostat
                            RadarLayer.WIND -> Icons.Rounded.Air
                        }
                        GlassActionPill(
                            text = layer.label,
                            icon = layerIcon,
                            isActive = active,
                            onClick = {
                                if (!active) haptics.confirm()
                                onSelectLayer(layer)
                            },
                            modifier = Modifier.testTag("radar_layer_${layer.name.lowercase()}")
                        )
                    }
                }
            }

            // Dominant interactive radar map inside the exact same 24.dp Liquid Glass card as Home
            item {
                val activeTz = loc?.let {
                    LunarAstronomyEngine.resolveTimeZone(it, bundle?.current?.utcOffsetSeconds)
                } ?: java.util.TimeZone.getDefault()
                WeatherGlassCard(
                    title = "${uiState.selectedRadarLayer.label} Map",
                    titleIcon = Icons.Rounded.Radar,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    InteractiveRadarMap(
                        latitude = loc?.latitude ?: 37.7749,
                        longitude = loc?.longitude ?: -122.4194,
                        cityName = loc?.name ?: "Active Location",
                        currentWeather = bundle?.current,
                        radarTimeline = uiState.radarTimeline,
                        selectedLayer = uiState.selectedRadarLayer,
                        frameIndex = uiState.radarFrameIndex,
                        isLoading = uiState.isRadarLoading,
                        use24Hour = prefs.use24HourTime,
                        locationTimeZone = activeTz,
                        radarError = uiState.radarError,
                        onFrameIndexChange = onFrameIndexChange,
                        tempUnit = prefs.tempUnit,
                        windUnit = prefs.windUnit,
                        mapHeight = responsiveMapHeight,
                        compactControls = false,
                        activeWeather = bundle,
                        savedLocationsWeather = uiState.weatherByLocationId
                    )
                    if (uiState.radarError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = uiState.radarError,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB020)
                        )
                    }
                }
            }

            // Compact expandable Station Telemetry card matching Home screen glass style
            if (bundle != null) {
                item {
                    val cur = bundle.current
                    val ageLabel = WeatherFormatter.formatAgeShort(bundle.fetchedAtMillis)
                    val updatedText = "Updated $ageLabel"

                    WeatherGlassCard(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        onClick = {
                            haptics.tick()
                            isTelemetryExpanded = !isTelemetryExpanded
                        },
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .animateContentSize()
                            .testTag("radar_telemetry_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Layers,
                                    contentDescription = null,
                                    tint = palette.onSkySecondary.copy(alpha = 0.88f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "STATION TELEMETRY",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.onSkySecondary.copy(alpha = 0.88f)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (isTelemetryExpanded) "Less" else "Details",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.onSkySecondary.copy(alpha = 0.82f)
                                )
                                Icon(
                                    imageVector = if (isTelemetryExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (isTelemetryExpanded) "Collapse telemetry details" else "Expand telemetry details",
                                    tint = palette.onSkySecondary.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            RadarMetricTile("Cloud Cover", "${cur.cloudCoverPct}%", Modifier.weight(1f))
                            RadarMetricTile(
                                "Temperature",
                                WeatherFormatter.formatTemp(cur.temperatureC, prefs.tempUnit, true),
                                Modifier.weight(1f)
                            )
                            RadarMetricTile(
                                "Wind",
                                "${WeatherFormatter.formatWind(cur.windSpeedKmh, prefs.windUnit)} ${WeatherFormatter.compassDirection(cur.windDirectionDeg)}",
                                Modifier.weight(1.25f)
                            )
                            RadarMetricTile("Pressure", "${cur.pressureHpa.roundToInt()} hPa", Modifier.weight(1f))
                        }

                        AnimatedVisibility(
                            visible = isTelemetryExpanded,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HorizontalDivider(color = palette.divider)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    RadarMetricTile(
                                        "Feels Like",
                                        WeatherFormatter.formatTemp(cur.feelsLikeC, prefs.tempUnit, true),
                                        Modifier.weight(1f)
                                    )
                                    RadarMetricTile("Humidity", "${cur.humidityPct}%", Modifier.weight(1f))
                                    RadarMetricTile(
                                        "Dew Point",
                                        WeatherFormatter.formatTemp(cur.dewPointC, prefs.tempUnit, true),
                                        Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    RadarMetricTile(
                                        "Wind Gusts",
                                        if (cur.windGustsKmh > 0.0) {
                                            WeatherFormatter.formatWind(cur.windGustsKmh, prefs.windUnit)
                                        } else {
                                            "—"
                                        },
                                        Modifier.weight(1f)
                                    )
                                    RadarMetricTile(
                                        "Visibility",
                                        WeatherFormatter.formatVisibility(cur.visibilityKm, prefs.windUnit),
                                        Modifier.weight(1f)
                                    )
                                    RadarMetricTile(
                                        "UV Index",
                                        String.format(java.util.Locale.US, "%.1f", cur.uvIndex),
                                        Modifier.weight(1f)
                                    )
                                }
                                Text(
                                    text = updatedText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.onSkySecondary.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.onSkySecondary.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = palette.onSkyPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
