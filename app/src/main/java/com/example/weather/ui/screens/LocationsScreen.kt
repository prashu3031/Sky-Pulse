package com.example.weather.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalContentBottomPadding
import com.example.ui.theme.LocalSkyPalette
import com.example.ui.theme.ResolvedThemeStyle
import com.example.weather.model.CityLocation
import com.example.weather.model.WeatherFormatter
import com.example.weather.ui.WeatherUiState
import com.example.weather.ui.components.CityWeatherCardBackdrop
import com.example.weather.ui.components.GlassActionPill
import com.example.weather.ui.components.WeatherConditionIcon
import com.example.weather.ui.components.WeatherGlassCard
import com.example.weather.ui.components.pressSpringScale
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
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
    var isEditing by remember { mutableStateOf(false) }
    val hasRemovableCities = uiState.savedLocations.size > 1 &&
        uiState.savedLocations.any { !it.isCurrentLocation }

    LaunchedEffect(hasRemovableCities) {
        if (!hasRemovableCities) isEditing = false
    }

    val nowMillis by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(60_000L)
            value = System.currentTimeMillis()
        }
    }

    val bottomClearance = LocalContentBottomPadding.current
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Unified top bar matching Home screen typography & capsule glass pills
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Locations",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.onSkyPrimary
                        )
                        Text(
                            text = if (isEditing) {
                                "Tap − or swipe left to remove"
                            } else {
                                "${uiState.savedLocations.size} saved cities"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.84f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (hasRemovableCities && !showCompareMode) {
                            GlassActionPill(
                                text = if (isEditing) "Done" else "Edit",
                                icon = if (isEditing) Icons.Rounded.Check else Icons.Rounded.Edit,
                                isActive = isEditing,
                                onClick = {
                                    haptics.tick()
                                    isEditing = !isEditing
                                },
                                modifier = Modifier.testTag("locations_edit_toggle")
                            )
                        }
                        if (!isEditing) {
                            GlassActionPill(
                                text = if (showCompareMode) "List" else "Compare",
                                icon = Icons.Rounded.CompareArrows,
                                isActive = showCompareMode,
                                onClick = {
                                    haptics.confirm()
                                    showCompareMode = !showCompareMode
                                },
                                modifier = Modifier.testTag("locations_compare_toggle")
                            )
                        }
                    }
                }
            }

            // Frosted capsule search bar synced to Home screen transparency & white hairline border
            item {
                val searchBorderFocused = if (palette.style == ResolvedThemeStyle.LIQUID_GLASS) {
                    Color(0xCCFFFFFF)
                } else {
                    palette.accent
                }
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("city_search_input"),
                    placeholder = {
                        Text(
                            "Search any city…",
                            color = palette.onSkySecondary.copy(alpha = 0.72f)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = palette.onSkyPrimary.copy(alpha = 0.86f)
                        )
                    },
                    trailingIcon = {
                        if (uiState.isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = palette.onSkyPrimary,
                                strokeWidth = 2.dp
                            )
                        } else if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = palette.onSkySecondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.onSkyPrimary,
                        unfocusedTextColor = palette.onSkyPrimary,
                        focusedContainerColor = palette.chipActiveBg.copy(alpha = if (palette.isLightSurface) 0.90f else 0.34f),
                        unfocusedContainerColor = palette.cardBg,
                        focusedBorderColor = searchBorderFocused,
                        unfocusedBorderColor = palette.cardBorder,
                        cursorColor = palette.onSkyPrimary
                    )
                )
            }

            // GPS Current Location Quick Action — exact same Liquid Glass card & circular icon chip as Home Insights
            item {
                WeatherGlassCard(
                    cornerRadius = 24.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    onClick = {
                        haptics.confirm()
                        onDetectLocation()
                    },
                    modifier = Modifier.testTag("locations_detect_gps")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(palette.chipBg)
                                .border(0.8.dp, palette.cardBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.isDetectingLocation) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = palette.onSkyPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.MyLocation,
                                    contentDescription = null,
                                    tint = if (palette.isLightSurface) palette.accent else palette.onSkyPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Detect My Current Location",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = palette.onSkyPrimary
                            )
                            Text(
                                text = uiState.locationBannerMessage ?: "Uses device GPS for local weather",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onSkySecondary.copy(alpha = 0.82f)
                            )
                        }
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
                                        .clip(RoundedCornerShape(14.dp))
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
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = "Add ${result.name}",
                                        tint = if (palette.isLightSurface) palette.accent else palette.onSkyPrimary
                                    )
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
                                        .clip(RoundedCornerShape(12.dp))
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
                                        color = if (palette.isLightSurface) palette.accent else palette.onSkyPrimary,
                                        modifier = Modifier.weight(0.6f)
                                    )
                                }
                                HorizontalDivider(color = palette.divider)
                            }
                        }
                    }
                }
            }

            // Saved City Cards — each city displays its own live photographic sky & local time behind unified 24.dp Liquid Glass framing
            items(uiState.savedLocations, key = { it.id }) { loc ->
                val bundle = uiState.weatherByLocationId[loc.id]
                val isSelected = loc.id == uiState.activeLocation?.id
                val cardShape = RoundedCornerShape(24.dp)
                val borderBrush = Brush.linearGradient(
                    colors = if (isSelected) {
                        listOf(
                            Color(0xE6FFFFFF),
                            Color(0x88FFFFFF),
                            Color(0xCCFFFFFF)
                        )
                    } else {
                        listOf(
                            Color(0x78FFFFFF),
                            Color(0x28FFFFFF),
                            Color(0x4CFFFFFF)
                        )
                    }
                )
                val cardTextPrimary = if (bundle != null) Color.White else palette.onSkyPrimary
                val cardTextSecondary = if (bundle != null) Color(0xF0EAF4FF) else palette.onSkySecondary.copy(alpha = 0.88f)
                val cardTextMuted = if (bundle != null) Color(0xD9E4F0FC) else palette.onSkySecondary.copy(alpha = 0.80f)
                val textShadow = if (bundle != null) {
                    Shadow(
                        color = Color(0x66061325),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 6f
                    )
                } else {
                    Shadow.None
                }

                val canDelete = uiState.savedLocations.size > 1 && !loc.isCurrentLocation
                val cardInteraction = remember(loc.id) { MutableInteractionSource() }
                val dismissState = rememberSwipeToDismissBoxState(
                    confirmValueChange = { value ->
                        if (value == SwipeToDismissBoxValue.EndToStart && canDelete) {
                            haptics.confirm()
                            onRemoveCity(loc.id)
                            true
                        } else {
                            false
                        }
                    }
                )

                val cardContent: @Composable () -> Unit = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressSpringScale(cardInteraction, pressedScale = if (isEditing) 1f else 0.972f)
                            .clip(cardShape)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.1.dp,
                                brush = borderBrush,
                                shape = cardShape
                            )
                            .clickable(
                                enabled = !isEditing,
                                interactionSource = cardInteraction,
                                indication = androidx.compose.material3.ripple()
                            ) {
                                haptics.confirm()
                                onSelectCity(loc.id)
                            }
                            .testTag("saved_city_${loc.id}")
                    ) {
                        Crossfade(
                            targetState = bundle?.current,
                            animationSpec = tween(360),
                            modifier = Modifier.matchParentSize(),
                            label = "city_card_sky_fade"
                        ) { currentForBackdrop ->
                            if (currentForBackdrop != null) {
                                CityWeatherCardBackdrop(
                                    current = currentForBackdrop,
                                    seedKey = loc.id.hashCode(),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(palette.cardBgTop, palette.cardBg)
                                            )
                                        )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Leading remove button only in Edit mode — keeps every temperature flush right!
                            AnimatedVisibility(
                                visible = isEditing && canDelete,
                                enter = expandHorizontally(
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f)
                                ) + fadeIn(tween(180)),
                                exit = shrinkHorizontally(
                                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f)
                                ) + fadeOut(tween(140))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            haptics.confirm()
                                            onRemoveCity(loc.id)
                                        },
                                        modifier = Modifier.testTag("delete_city_${loc.id}")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xE0EF4444))
                                                .border(1.dp, Color(0x88FFFFFF), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Remove,
                                                contentDescription = "Remove ${loc.name}",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(4.dp))
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (loc.isCurrentLocation) {
                                        Icon(
                                            Icons.Rounded.MyLocation,
                                            contentDescription = null,
                                            tint = cardTextPrimary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Text(
                                        text = loc.name,
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            shadow = textShadow
                                        ),
                                        color = cardTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(Color(0x4AFFFFFF))
                                                .border(0.8.dp, Color(0x99FFFFFF), CircleShape)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "Active",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = bundle?.let {
                                        WeatherFormatter.formatIsoClock(it.current.observationTimeIso, prefs.use24HourTime) +
                                            " • " + it.current.condition.label
                                    } ?: loc.subtitle.ifBlank { "Fetching live weather…" },
                                    style = MaterialTheme.typography.bodySmall.copy(shadow = textShadow),
                                    color = cardTextSecondary
                                )
                                Spacer(Modifier.height(10.dp))
                                if (bundle != null) {
                                    val isStale = WeatherFormatter.isDataStale(bundle.fetchedAtMillis, nowMillis)
                                    val dotColor = if (bundle.isFromCache || isStale) Color(0xFFF59E0B) else Color(0xFF34D399)
                                    val status = when {
                                        bundle.isFromCache -> "Cached"
                                        isStale -> "Stale"
                                        else -> "Updated"
                                    }
                                    val ageStr = WeatherFormatter.formatAgeShort(bundle.fetchedAtMillis, nowMillis)
                                    Text(
                                        text = "H:${WeatherFormatter.formatTemp(bundle.current.todayHighC, prefs.tempUnit)}  " +
                                            "L:${WeatherFormatter.formatTemp(bundle.current.todayLowC, prefs.tempUnit)}  •  " +
                                            "UV ${bundle.current.uvIndex.roundToInt()}",
                                        style = MaterialTheme.typography.labelLarge.copy(shadow = textShadow),
                                        color = cardTextPrimary.copy(alpha = 0.95f)
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Text(
                                            text = "$status $ageStr",
                                            style = MaterialTheme.typography.labelSmall.copy(shadow = textShadow),
                                            color = cardTextMuted
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.width(12.dp))

                            Column(horizontalAlignment = Alignment.End) {
                                if (bundle != null) {
                                    Text(
                                        text = WeatherFormatter.formatTemp(bundle.current.temperatureC, prefs.tempUnit),
                                        style = MaterialTheme.typography.displayMedium.copy(shadow = textShadow),
                                        color = cardTextPrimary
                                    )
                                    WeatherConditionIcon(
                                        bundle.current.condition,
                                        bundle.current.isDay,
                                        size = 22.dp,
                                        windSpeedKmh = bundle.current.windSpeedKmh
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = cardTextPrimary,
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                        }
                    }
                }

                if (canDelete) {
                    SwipeToDismissBox(
                        state = dismissState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(),
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = true,
                        backgroundContent = {
                            val iconScale by animateFloatAsState(
                                targetValue = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) 1.12f else 0.88f,
                                animationSpec = spring(dampingRatio = 0.70f, stiffness = 420f),
                                label = "swipe_delete_icon_scale"
                            )
                            val showDeleteBg = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(cardShape)
                                    .background(
                                        if (showDeleteBg) {
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    Color(0x99B91C1C),
                                                    Color(0xE6DC2626)
                                                )
                                            )
                                        } else {
                                            Brush.horizontalGradient(
                                                colors = listOf(Color.Transparent, Color.Transparent)
                                            )
                                        }
                                    )
                                    .padding(horizontal = 24.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                if (showDeleteBg) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.scale(iconScale)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove ${loc.name}",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Text(
                                            text = "Remove",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        },
                        content = { cardContent() }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                    ) {
                        cardContent()
                    }
                }
            }
        }
    }
}
