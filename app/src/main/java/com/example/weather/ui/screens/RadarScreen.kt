package com.example.weather.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.astronomy.LunarAstronomyEngine
import com.example.weather.model.RadarLayer
import com.example.weather.model.WeatherFormatter
import com.example.weather.ui.WeatherUiState
import com.example.weather.ui.components.InteractiveRadarMap
import com.example.weather.ui.components.NextHourPrecipitationMiniChart
import com.example.weather.ui.components.WeatherGlassCard
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import kotlin.math.roundToInt

@Composable
fun RadarScreen(
    uiState: WeatherUiState,
    onSelectLayer: (RadarLayer) -> Unit,
    onTogglePlay: () -> Unit,
    onFrameIndexChange: (Int) -> Unit,
    onReloadRadar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    val loc = uiState.activeLocation
    val bundle = uiState.activeWeather
    val prefs = uiState.preferences

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Live Weather Radar",
                            style = MaterialTheme.typography.headlineLarge,
                            color = palette.onSkyPrimary
                        )
                        Text(
                            text = "${loc?.name ?: "Active Location"} • RainViewer Live Tiles & Open-Meteo Telemetry",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.80f)
                        )
                    }
                    IconButton(
                        onClick = onReloadRadar,
                        modifier = Modifier.testTag("radar_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh radar feed", tint = palette.onSkyPrimary)
                    }
                }
            }

            // Layer selector pills
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RadarLayer.entries) { layer ->
                        val active = uiState.selectedRadarLayer == layer
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (active) palette.chipActiveBg
                                    else palette.chipBg
                                )
                                .clickable {
                                    if (!active) haptics.confirm()
                                    onSelectLayer(layer)
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("radar_layer_${layer.name.lowercase()}")
                        ) {
                            Text(
                                text = layer.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) palette.onSkyPrimary else palette.onSkySecondary.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            }

            // Main interactive map card
            item {
                val activeTz = loc?.let {
                    LunarAstronomyEngine.resolveTimeZone(it, bundle?.current?.utcOffsetSeconds)
                } ?: java.util.TimeZone.getDefault()
                WeatherGlassCard(
                    title = "${uiState.selectedRadarLayer.label} Map",
                    titleIcon = Icons.Rounded.Radar
                ) {
                    InteractiveRadarMap(
                        latitude = loc?.latitude ?: 37.7749,
                        longitude = loc?.longitude ?: -122.4194,
                        cityName = loc?.name ?: "Active Location",
                        currentWeather = bundle?.current,
                        radarTimeline = uiState.radarTimeline,
                        selectedLayer = uiState.selectedRadarLayer,
                        frameIndex = uiState.radarFrameIndex,
                        isPlaying = uiState.isRadarPlaying,
                        isLoading = uiState.isRadarLoading,
                        use24Hour = prefs.use24HourTime,
                        locationTimeZone = activeTz,
                        radarError = uiState.radarError,
                        onTogglePlay = onTogglePlay,
                        onFrameIndexChange = onFrameIndexChange,
                        tempUnit = prefs.tempUnit,
                        windUnit = prefs.windUnit,
                        mapHeight = 360.dp,
                        compactControls = false
                    )
                    if (uiState.radarError != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = uiState.radarError,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB020)
                        )
                    }
                }
            }

            // Next 60-minute precipitation forecast card (explicitly labeled as model forecast, not radar extrapolation)
            if (bundle != null) {
                item {
                    WeatherGlassCard(
                        title = "Next 60-Min Model Forecast",
                        titleIcon = Icons.Rounded.WaterDrop
                    ) {
                        NextHourPrecipitationMiniChart(
                            minutely15 = bundle.minutely15,
                            use24Hour = prefs.use24HourTime,
                            currentPrecipitationMm = bundle.current.precipitationMm
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Source: Open-Meteo 15-min numerical forecast (separate from live RainViewer radar imagery above).",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onSkySecondary.copy(alpha = 0.78f)
                        )
                    }
                }
            }

            // Live Layer Readout Summary
            if (bundle != null) {
                item {
                    val cur = bundle.current
                    WeatherGlassCard(
                        title = "Station Telemetry Overlay",
                        titleIcon = Icons.Rounded.Layers
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            RadarMetricTile("Cloud Cover", "${cur.cloudCoverPct}%")
                            RadarMetricTile("Temperature", WeatherFormatter.formatTemp(cur.temperatureC, prefs.tempUnit, true))
                            RadarMetricTile(
                                "Wind Vector",
                                "${WeatherFormatter.formatWind(cur.windSpeedKmh, prefs.windUnit)} ${WeatherFormatter.compassDirection(cur.windDirectionDeg)}"
                            )
                            RadarMetricTile("Pressure", "${cur.pressureHpa.roundToInt()} hPa")
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(28.dp)) }
        }
    }
}

@Composable
private fun RadarMetricTile(label: String, value: String) {
    val palette = LocalSkyPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = palette.onSkySecondary.copy(alpha = 0.74f))
        Spacer(Modifier.height(3.dp))
        Text(value, style = MaterialTheme.typography.labelLarge, color = palette.onSkyPrimary)
    }
}
