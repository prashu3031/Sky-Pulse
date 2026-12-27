package com.example.weather.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalSkyPalette
import com.example.ui.theme.skyMoodGradientColors
import com.example.weather.model.CityLocation
import com.example.weather.model.SkyMood
import com.example.weather.model.WeatherFormatter
import com.example.weather.ui.WeatherUiState
import com.example.weather.ui.components.WeatherConditionIcon
import com.example.weather.ui.components.WeatherGlassCard
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import kotlin.math.roundToInt

@Composable
fun LocationsScreen(
    uiState: WeatherUiState,
    onSearchQueryChange: (String) -> Unit,
    onAddCity: (CityLocation) -> Unit,
    onSelectCity: (String) -> Unit,
    onRemoveCity: (String) -> Unit,
    onDetectLocation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    val prefs = uiState.preferences
    var showCompareMode by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Locations",
                            style = MaterialTheme.typography.headlineLarge,
                            color = palette.onSkyPrimary
                        )
                        Text(
                            text = "${uiState.savedLocations.size} saved cities • Worldwide Open-Meteo search",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.80f)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (showCompareMode) palette.chipActiveBg else palette.chipBg)
                            .clickable {
                                haptics.confirm()
                                showCompareMode = !showCompareMode
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("locations_compare_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.CompareArrows, contentDescription = null, tint = palette.onSkyPrimary, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (showCompareMode) "List" else "Compare",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.onSkyPrimary
                        )
                    }
                }
            }

            // Worldwide City Search Field
            item {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("city_search_input"),
                    placeholder = {
                        Text("Search any city worldwide…", color = palette.onSkySecondary.copy(alpha = 0.65f))
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.onSkySecondary)
                    },
                    trailingIcon = {
                        if (uiState.isSearching) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = palette.onSkyPrimary, strokeWidth = 2.dp)
                        } else if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = palette.onSkySecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.onSkyPrimary,
                        unfocusedTextColor = palette.onSkyPrimary,
                        focusedContainerColor = palette.cardBg,
                        unfocusedContainerColor = palette.cardBg,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.cardBorder,
                        cursorColor = palette.accent
                    )
                )
            }

            // GPS Current Location Quick Action
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.chipBg)
                        .clickable {
                            haptics.confirm()
                            onDetectLocation()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("locations_detect_gps"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.isDetectingLocation) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = palette.onSkyPrimary, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Detect My Current Location", style = MaterialTheme.typography.titleSmall, color = palette.onSkyPrimary)
                        Text(
                            text = uiState.locationBannerMessage ?: "Uses device GPS with Open-Meteo real-time telemetry",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.80f)
                        )
                    }
                }
            }

            // Search Results Dropdown Card
            if (uiState.searchResults.isNotEmpty()) {
                item {
                    WeatherGlassCard(title = "Search Results") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            uiState.searchResults.forEachIndexed { idx, result ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            haptics.confirm()
                                            onAddCity(result)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 10.dp)
                                        .testTag("search_result_$idx"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(result.name, style = MaterialTheme.typography.titleSmall, color = palette.onSkyPrimary)
                                        Text(
                                            text = result.subtitle.ifBlank { "${String.format("%.2f", result.latitude)}, ${String.format("%.2f", result.longitude)}" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.onSkySecondary.copy(alpha = 0.78f)
                                        )
                                    }
                                    Icon(Icons.Rounded.Add, contentDescription = "Add ${result.name}", tint = palette.accent)
                                }
                                if (idx < uiState.searchResults.lastIndex) {
                                    HorizontalDivider(color = palette.divider)
                                }
                            }
                        }
                    }
                }
            }

            // Multi-City Comparison View
            if (showCompareMode) {
                item {
                    WeatherGlassCard(
                        title = "Live City Comparison",
                        titleIcon = Icons.Rounded.CompareArrows
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Header row
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text("City", style = MaterialTheme.typography.labelMedium, color = palette.onSkySecondary, modifier = Modifier.weight(1.4f))
                                Text("Temp", style = MaterialTheme.typography.labelMedium, color = palette.onSkySecondary, modifier = Modifier.weight(0.8f))
                                Text("Wind", style = MaterialTheme.typography.labelMedium, color = palette.onSkySecondary, modifier = Modifier.weight(1.0f))
                                Text("Hum.", style = MaterialTheme.typography.labelMedium, color = palette.onSkySecondary, modifier = Modifier.weight(0.7f))
                                Text("AQI", style = MaterialTheme.typography.labelMedium, color = palette.onSkySecondary, modifier = Modifier.weight(0.6f))
                            }
                            HorizontalDivider(color = palette.divider)
                            uiState.savedLocations.forEach { loc ->
                                val w = uiState.weatherByLocationId[loc.id]
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            haptics.confirm()
                                            onSelectCity(loc.id)
                                        }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1.4f)) {
                                        Text(loc.name, style = MaterialTheme.typography.titleSmall, color = palette.onSkyPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = w?.current?.condition?.shortLabel ?: "Loading…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.onSkySecondary.copy(alpha = 0.78f)
                                        )
                                    }
                                    Text(
                                        text = w?.let { WeatherFormatter.formatTemp(it.current.temperatureC, prefs.tempUnit) } ?: "—",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = palette.onSkyPrimary,
                                        modifier = Modifier.weight(0.8f)
                                    )
                                    Text(
                                        text = w?.let { WeatherFormatter.formatWind(it.current.windSpeedKmh, prefs.windUnit) } ?: "—",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.onSkySecondary,
                                        modifier = Modifier.weight(1.0f)
                                    )
                                    Text(
                                        text = w?.let { "${it.current.humidityPct}%" } ?: "—",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.onSkySecondary,
                                        modifier = Modifier.weight(0.7f)
                                    )
                                    Text(
                                        text = w?.airQuality?.usAqi?.toString() ?: "—",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = palette.accent,
                                        modifier = Modifier.weight(0.6f)
                                    )
                                }
                                HorizontalDivider(color = palette.divider)
                            }
                        }
                    }
                }
            }

            // Saved City Cards (Apple Weather dynamic gradient style)
            items(uiState.savedLocations, key = { it.id }) { loc ->
                val bundle = uiState.weatherByLocationId[loc.id]
                val isSelected = loc.id == uiState.activeLocation?.id
                val mood = bundle?.current?.let { WeatherFormatter.determineSkyMood(it) } ?: SkyMood.PARTLY_CLOUDY
                val (cTop, cMid, cBot) = skyMoodGradientColors(mood)
                val shape = RoundedCornerShape(22.dp)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(cTop, cMid, cBot)
                            )
                        )
                        .border(
                            width = if (isSelected) 2.dp else 0.8.dp,
                            color = if (isSelected) palette.accent else Color.White.copy(alpha = 0.25f),
                            shape = shape
                        )
                        .clickable {
                            haptics.confirm()
                            onSelectCity(loc.id)
                        }
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                        .testTag("saved_city_${loc.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (loc.isCurrentLocation) {
                                    Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                                Text(
                                    text = loc.name,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = bundle?.let {
                                    WeatherFormatter.formatIsoClock(it.current.observationTimeIso, prefs.use24HourTime) +
                                        " • " + it.current.condition.label
                                } ?: loc.subtitle.ifBlank { "Fetching live weather…" },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.86f)
                            )
                            Spacer(Modifier.height(10.dp))
                            if (bundle != null) {
                                Text(
                                    text = "H:${WeatherFormatter.formatTemp(bundle.current.todayHighC, prefs.tempUnit)}  " +
                                        "L:${WeatherFormatter.formatTemp(bundle.current.todayLowC, prefs.tempUnit)}  •  " +
                                        "UV ${bundle.current.uvIndex.roundToInt()}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White.copy(alpha = 0.90f)
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(horizontalAlignment = Alignment.End) {
                                if (bundle != null) {
                                    Text(
                                        text = WeatherFormatter.formatTemp(bundle.current.temperatureC, prefs.tempUnit),
                                        style = MaterialTheme.typography.displayMedium,
                                        color = Color.White
                                    )
                                    WeatherConditionIcon(bundle.current.condition, bundle.current.isDay, size = 22.dp, windSpeedKmh = bundle.current.windSpeedKmh)
                                } else {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                                }
                            }
                            if (uiState.savedLocations.size > 1 && !loc.isCurrentLocation) {
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                    onClick = { onRemoveCity(loc.id) },
                                    modifier = Modifier.testTag("delete_city_${loc.id}")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove ${loc.name}", tint = Color.White.copy(alpha = 0.78f))
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
