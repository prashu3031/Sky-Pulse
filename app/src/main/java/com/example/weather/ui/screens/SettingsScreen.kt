package com.example.weather.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalContentBottomPadding
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.model.AppThemeMode
import com.example.weather.model.NotificationPreferences
import com.example.weather.model.TempUnit
import com.example.weather.model.WeatherFormatter
import com.example.weather.model.WidgetAppearanceMode
import com.example.weather.model.WidgetPreferences
import com.example.weather.model.WidgetShapeStyle
import com.example.weather.model.WidgetTempUnitOverride
import com.example.weather.model.WindUnit
import com.example.weather.ui.WeatherUiState
import com.example.weather.ui.components.WeatherConditionIcon
import com.example.weather.ui.components.WeatherGlassCard
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import kotlin.math.roundToInt

enum class NativeWidgetSizeOption(val label: String, val dimensions: String) {
    COMPACT("Compact", "2×1"),
    SMALL("Small", "2×2"),
    MEDIUM("Medium", "4×2"),
    DUAL_SMALL("Dual °F/°C", "2×2"),
    DUAL_MEDIUM("Dual °F/°C", "4×2"),
    LARGE("Large", "4×3"),
    EXTRA_LARGE("Extra-Large", "4×4"),
    MOON_SMALL("Moon Small", "2×2"),
    MOON_MEDIUM("Moon Medium", "4×2"),
    MOON_LARGE("Moon Large", "4×3")
}

@Composable
fun SettingsScreen(
    uiState: WeatherUiState,
    onSetTempUnit: (TempUnit) -> Unit,
    onSetWindUnit: (WindUnit) -> Unit,
    onSetUse24Hour: (Boolean) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetHapticFeedbackEnabled: (Boolean) -> Unit,
    onSetAnimatedWeatherEnabled: (Boolean) -> Unit,
    onSetAutoDetectLocation: (Boolean) -> Unit,
    onSetDefaultLocation: (String?) -> Unit,
    onSetRefreshInterval: (Int) -> Unit,
    onUpdateNotifications: ((NotificationPreferences) -> NotificationPreferences) -> Unit,
    onUpdateWidgetPreferences: ((WidgetPreferences) -> WidgetPreferences) -> Unit,
    onPinNativeWidget: (NativeWidgetSizeOption) -> Unit,
    onSyncWidgetsNow: () -> Unit,
    onNavigateToLocations: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onTestLiveNotificationCheck: () -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    val prefs = uiState.preferences
    val notif = prefs.notifications
    val wp = prefs.widgetPreferences

    val bottomClearance = LocalContentBottomPadding.current
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomClearance),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = palette.onSkyPrimary
                    )
                    Text(
                        text = "Appearance, units, alerts & native home-screen widgets",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onSkySecondary.copy(alpha = 0.84f)
                    )
                }
            }

            // 1. APPEARANCE (4 visual theme preview cards + live preview)
            item {
                WeatherGlassCard(title = "Appearance", titleIcon = Icons.Rounded.Palette) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Live Theme Preview Banner
                        val activeWeather = uiState.activeWeather
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.chipBg)
                                .border(0.8.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "LIVE PREVIEW • ${prefs.themeMode.label.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.accent
                                )
                                Text(
                                    text = prefs.themeMode.tagline,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.onSkySecondary
                                )
                            }
                            if (activeWeather != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    WeatherConditionIcon(activeWeather.current.condition, activeWeather.current.isDay, size = 22.dp, windSpeedKmh = activeWeather.current.windSpeedKmh)
                                    Text(
                                        text = WeatherFormatter.formatTemp(activeWeather.current.temperatureC, prefs.tempUnit),
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = palette.onSkyPrimary
                                    )
                                }
                            }
                        }

                        // 2x2 Visual Theme Selector Grid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ThemePreviewCard(
                                mode = AppThemeMode.LIGHT,
                                selected = prefs.themeMode == AppThemeMode.LIGHT,
                                onClick = { onSetThemeMode(AppThemeMode.LIGHT) },
                                modifier = Modifier.weight(1f)
                            )
                            ThemePreviewCard(
                                mode = AppThemeMode.DARK,
                                selected = prefs.themeMode == AppThemeMode.DARK,
                                onClick = { onSetThemeMode(AppThemeMode.DARK) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ThemePreviewCard(
                                mode = AppThemeMode.SYSTEM,
                                selected = prefs.themeMode == AppThemeMode.SYSTEM,
                                onClick = { onSetThemeMode(AppThemeMode.SYSTEM) },
                                modifier = Modifier.weight(1f)
                            )
                            ThemePreviewCard(
                                mode = AppThemeMode.LIQUID_GLASS,
                                selected = prefs.themeMode == AppThemeMode.LIQUID_GLASS,
                                onClick = { onSetThemeMode(AppThemeMode.LIQUID_GLASS) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 2. TEMPERATURE
            item {
                WeatherGlassCard(title = "Temperature", titleIcon = Icons.Rounded.DeviceThermostat) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SegmentedRow(
                            label = "Temperature Unit",
                            options = listOf(
                                "Fahrenheit (°F)" to (prefs.tempUnit == TempUnit.FAHRENHEIT),
                                "Celsius (°C)" to (prefs.tempUnit == TempUnit.CELSIUS)
                            ),
                            onSelect = { idx -> onSetTempUnit(if (idx == 0) TempUnit.FAHRENHEIT else TempUnit.CELSIUS) },
                            tagPrefix = "unit_temp"
                        )
                        Text(
                            text = "Updates the app and immediately syncs home-screen widgets set to Follow App Unit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.80f)
                        )
                    }
                }
            }

            // 3. WIND SPEED
            item {
                WeatherGlassCard(title = "Wind Speed", titleIcon = Icons.Rounded.Air) {
                    SegmentedRow(
                        label = "Wind Unit",
                        options = listOf(
                            "mph" to (prefs.windUnit == WindUnit.MPH),
                            "km/h" to (prefs.windUnit == WindUnit.KMH)
                        ),
                        onSelect = { idx -> onSetWindUnit(if (idx == 0) WindUnit.MPH else WindUnit.KMH) },
                        tagPrefix = "unit_wind"
                    )
                }
            }

            // 4. TIME FORMAT
            item {
                WeatherGlassCard(title = "Time Format", titleIcon = Icons.Rounded.Schedule) {
                    SegmentedRow(
                        label = "Clock Format",
                        options = listOf(
                            "12-Hour" to !prefs.use24HourTime,
                            "24-Hour" to prefs.use24HourTime
                        ),
                        onSelect = { idx -> onSetUse24Hour(idx == 1) },
                        tagPrefix = "unit_clock"
                    )
                }
            }

            // 4b. TACTILE & VISUAL EFFECTS
            item {
                WeatherGlassCard(title = "Tactile & Visual Effects", titleIcon = Icons.Rounded.Vibration) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingToggleRow(
                            title = "Haptic Feedback",
                            subtitle = "Subtle tactile clicks on scroll wheels, hourly strips, lunar calendar & unit pickers",
                            checked = prefs.hapticFeedbackEnabled,
                            onCheckedChange = { enabled ->
                                onSetHapticFeedbackEnabled(enabled)
                                if (enabled) {
                                    haptics.enabled = true
                                    haptics.confirm()
                                }
                            },
                            switchTestTag = "settings_haptic_toggle"
                        )
                        HorizontalDivider(color = palette.divider)
                        SettingToggleRow(
                            title = "Animated Weather Effects",
                            subtitle = "Show subtle rain, snow, clouds, and sky transitions on the Home screen",
                            checked = prefs.animatedWeatherEnabled,
                            onCheckedChange = { enabled ->
                                haptics.confirm()
                                onSetAnimatedWeatherEnabled(enabled)
                            },
                            switchTestTag = "settings_animated_weather_toggle"
                        )
                    }
                }
            }

            // 5. LOCATION
            item {
                WeatherGlassCard(title = "Location", titleIcon = Icons.Rounded.LocationOn) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingToggleRow(
                            title = "Automatic Location Detection",
                            subtitle = "Use device GPS for live local weather",
                            checked = prefs.autoDetectLocation,
                            onCheckedChange = onSetAutoDetectLocation
                        )
                        HorizontalDivider(color = palette.divider)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Default Location", style = MaterialTheme.typography.titleSmall, color = palette.onSkyPrimary)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                uiState.savedLocations.forEach { city ->
                                    val selected = prefs.defaultLocationId == city.id
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) palette.chipActiveBg else palette.chipBg)
                                            .clickable {
                                                haptics.confirm()
                                                onSetDefaultLocation(city.id)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            city.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.onSkyPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = palette.divider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.chipBg)
                                .clickable(onClick = onNavigateToLocations)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Saved Locations (${uiState.savedLocations.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.onSkyPrimary
                            )
                            Text("Manage ›", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                        }
                    }
                }
            }

            // 6. NOTIFICATIONS
            item {
                WeatherGlassCard(title = "Notifications", titleIcon = Icons.Rounded.NotificationsActive) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingToggleRow("Rain Alerts", "Alert when rain approaches within 30 minutes", notif.rainSoonEnabled) { checked ->
                            onUpdateNotifications { it.copy(rainSoonEnabled = checked, heavyRainEnabled = checked) }
                        }
                        SettingToggleRow("Severe Weather Alerts", "Thunderstorms, tornadoes, floods & winter storms", notif.severeAlertsEnabled) { checked ->
                            onUpdateNotifications { it.copy(severeAlertsEnabled = checked) }
                        }
                        val dropText = if (prefs.tempUnit == TempUnit.FAHRENHEIT) {
                            "${(notif.tempDropThresholdC * 9.0 / 5.0).roundToInt()}°F"
                        } else {
                            "${notif.tempDropThresholdC}°C"
                        }
                        val heatText = com.example.weather.model.WeatherFormatter.formatTemp(
                            notif.heatThresholdC.toDouble(),
                            prefs.tempUnit,
                            includeUnit = true
                        )
                        SettingToggleRow(
                            "Temperature Alerts",
                            "Drop ≥ $dropText or heat ≥ $heatText",
                            notif.tempDropEnabled
                        ) { checked ->
                            onUpdateNotifications { it.copy(tempDropEnabled = checked, extremeHeatEnabled = checked) }
                        }
                        if (notif.tempDropEnabled) {
                            Slider(
                                value = notif.tempDropThresholdC.toFloat(),
                                onValueChange = { v ->
                                    val nextVal = v.roundToInt()
                                    if (nextVal != notif.tempDropThresholdC) {
                                        haptics.tick()
                                        onUpdateNotifications { it.copy(tempDropThresholdC = nextVal) }
                                    }
                                },
                                valueRange = 2f..12f,
                                colors = SliderDefaults.colors(
                                    thumbColor = palette.accent,
                                    activeTrackColor = palette.accent,
                                    inactiveTrackColor = palette.trackBg
                                )
                            )
                        }
                        SettingToggleRow("Daily Weather Summary", "Morning high/low and sky outlook", notif.dailyMorningSummaryEnabled) { checked ->
                            onUpdateNotifications { it.copy(dailyMorningSummaryEnabled = checked) }
                        }
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = {
                                onRequestNotificationPermission()
                                onTestLiveNotificationCheck()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.accent,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("settings_test_alert_btn")
                        ) {
                            Text("Run Live Alert Check", fontWeight = FontWeight.SemiBold)
                        }
                        if (uiState.notificationStatusMessage != null) {
                            Text(
                                text = uiState.notificationStatusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.accent
                            )
                        }
                    }
                }
            }

            // 7. WIDGET PREFERENCES (Native Android Home-Screen Widgets)
            item {
                WeatherGlassCard(title = "Widget Preferences", titleIcon = Icons.Rounded.Widgets) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Configure your native Android home-screen widgets. Each placed widget can also override its own city, °F/°C unit, and theme when added or reconfigured.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.86f)
                        )

                        // Default Widget Location
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Default Widget Location", style = MaterialTheme.typography.titleSmall, color = palette.onSkyPrimary)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val followCurrent = wp.defaultLocationId == null
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (followCurrent) palette.chipActiveBg else palette.chipBg)
                                        .clickable {
                                            haptics.confirm()
                                            onUpdateWidgetPreferences { it.copy(defaultLocationId = null) }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("widget_loc_current")
                                ) {
                                    Text("Active City", style = MaterialTheme.typography.labelSmall, color = palette.onSkyPrimary)
                                }
                                uiState.savedLocations.forEach { city ->
                                    val selected = wp.defaultLocationId == city.id
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) palette.chipActiveBg else palette.chipBg)
                                            .clickable {
                                                haptics.confirm()
                                                onUpdateWidgetPreferences { it.copy(defaultLocationId = city.id) }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(city.name, style = MaterialTheme.typography.labelSmall, color = palette.onSkyPrimary, maxLines = 1)
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = palette.divider)

                        // Default Widget Temp Unit (App / °F / °C / Both °F & °C)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Default Widget Temperature Unit", style = MaterialTheme.typography.titleSmall, color = palette.onSkyPrimary)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                WidgetTempUnitOverride.entries.forEach { opt ->
                                    val active = wp.defaultTempUnit == opt
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) palette.chipActiveBg else palette.chipBg)
                                            .border(
                                                width = if (active) 1.4.dp else 0.6.dp,
                                                color = if (active) palette.accent else palette.cardBorder,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable {
                                                haptics.confirm()
                                                onUpdateWidgetPreferences { it.copy(defaultTempUnit = opt) }
                                            }
                                            .padding(vertical = 8.dp, horizontal = 4.dp)
                                            .testTag("widget_unit_${opt.name.lowercase()}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = when (opt) {
                                                WidgetTempUnitOverride.FOLLOW_APP -> "App"
                                                WidgetTempUnitOverride.FAHRENHEIT -> "°F"
                                                WidgetTempUnitOverride.CELSIUS -> "°C"
                                                WidgetTempUnitOverride.BOTH -> "°F & °C"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.onSkyPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = palette.divider)

                        // Widget Shape Style (One UI Oval, Soft Squircle, Classic, Circle/Pebble)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Widget Shape", style = MaterialTheme.typography.titleSmall, color = palette.onSkyPrimary)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                WidgetShapeStyle.entries.forEach { style ->
                                    val active = wp.shapeStyle == style
                                    val previewRadius = when (style) {
                                        WidgetShapeStyle.ONE_UI_OVAL -> 16.dp
                                        WidgetShapeStyle.SQUIRCLE -> 10.dp
                                        WidgetShapeStyle.ROUNDED -> 5.dp
                                        WidgetShapeStyle.CIRCLE_PEBBLE -> 50.dp
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (active) palette.chipActiveBg else palette.chipBg)
                                            .border(
                                                width = if (active) 1.5.dp else 0.7.dp,
                                                color = if (active) palette.accent else palette.cardBorder,
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                            .clickable {
                                                haptics.confirm()
                                                onUpdateWidgetPreferences { it.copy(shapeStyle = style) }
                                            }
                                            .padding(vertical = 8.dp, horizontal = 4.dp)
                                            .testTag("widget_shape_${style.name.lowercase()}"),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        // Mini tactile silhouette preview of the selected shape
                                        Box(
                                            modifier = Modifier
                                                .size(
                                                    width = if (style == WidgetShapeStyle.CIRCLE_PEBBLE) 26.dp else 36.dp,
                                                    height = 24.dp
                                                )
                                                .clip(RoundedCornerShape(previewRadius))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(Color(0xFF1D74DA), Color(0xFF54A8F8))
                                                    )
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = Color.White.copy(alpha = 0.65f),
                                                    shape = RoundedCornerShape(previewRadius)
                                                )
                                        )
                                        Text(
                                            text = when (style) {
                                                WidgetShapeStyle.ONE_UI_OVAL -> "Oval"
                                                WidgetShapeStyle.SQUIRCLE -> "Squircle"
                                                WidgetShapeStyle.ROUNDED -> "Classic"
                                                WidgetShapeStyle.CIRCLE_PEBBLE -> "Pebble"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.onSkyPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = palette.divider)

                        // Widget Appearance Preference
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Widget Appearance", style = MaterialTheme.typography.titleSmall, color = palette.onSkyPrimary)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                WidgetAppearanceMode.entries.forEach { mode ->
                                    val active = wp.appearanceMode == mode
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (active) palette.chipActiveBg else palette.chipBg)
                                            .border(
                                                width = if (active) 1.4.dp else 0.6.dp,
                                                color = if (active) palette.accent else palette.cardBorder,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable {
                                                haptics.confirm()
                                                onUpdateWidgetPreferences { it.copy(appearanceMode = mode) }
                                            }
                                            .padding(vertical = 8.dp, horizontal = 4.dp)
                                            .testTag("widget_theme_${mode.name.lowercase()}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = when (mode) {
                                                WidgetAppearanceMode.FOLLOW_APP -> "App"
                                                WidgetAppearanceMode.LIQUID_GLASS -> "Glass"
                                                WidgetAppearanceMode.LIGHT -> "Light"
                                                WidgetAppearanceMode.DARK -> "Dark"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.onSkyPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = palette.divider)

                        // Background Refresh Cadence (Android WorkManager)
                        SegmentedRow(
                            label = "Widget Auto-Refresh",
                            options = listOf(15, 30, 60).map { "${it}m" to (wp.refreshIntervalMinutes == it) },
                            onSelect = { idx ->
                                val mins = listOf(15, 30, 60)[idx]
                                onUpdateWidgetPreferences { it.copy(refreshIntervalMinutes = mins) }
                                onSetRefreshInterval(mins)
                            },
                            tagPrefix = "widget_refresh"
                        )
                        Text(
                            text = "Background refreshes run via Android WorkManager (minimum OS cadence: 15 min) and fall back cleanly to cached weather offline.",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onSkySecondary.copy(alpha = 0.78f)
                        )

                        HorizontalDivider(color = palette.divider)

                        // Add Native Home-Screen Widget Pin Actions
                        Text("Add to Device Home Screen", style = MaterialTheme.typography.titleSmall, color = palette.onSkyPrimary)
                        NativeWidgetSizeOption.entries.chunked(2).forEach { rowOptions ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowOptions.forEach { opt ->
                                    PinWidgetChip(opt, onClick = { onPinNativeWidget(opt) }, modifier = Modifier.weight(1f))
                                }
                                if (rowOptions.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.chipBg)
                                .clickable(onClick = onSyncWidgetsNow)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("settings_sync_widgets_now"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sync Home-Screen Widgets Now", style = MaterialTheme.typography.labelLarge, color = palette.onSkyPrimary)
                        }
                        if (uiState.widgetSyncStatus != null) {
                            Text(
                                text = uiState.widgetSyncStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.accent
                            )
                        }
                    }
                }
            }

            // Data Sources Reference (single place for all weather, radar, map & astronomy sources)
            item {
                WeatherGlassCard(
                    title = "Data Sources",
                    titleIcon = Icons.Rounded.Public,
                    modifier = Modifier.testTag("settings_data_sources_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Reference list of data providers used across the app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.80f)
                        )
                        DataSourceRow(
                            category = "Weather & Forecast",
                            source = "Open-Meteo",
                            detail = "Current conditions, hourly & 10-day forecasts, wind, UV, and regional map grids"
                        )
                        HorizontalDivider(color = palette.divider)
                        DataSourceRow(
                            category = "Air Quality",
                            source = "Open-Meteo Air Quality",
                            detail = "US AQI index and pollutant concentrations"
                        )
                        HorizontalDivider(color = palette.divider)
                        DataSourceRow(
                            category = "Alerts & Station Observations",
                            source = "NOAA / National Weather Service",
                            detail = "Official US severe alerts and nearby station observations"
                        )
                        HorizontalDivider(color = palette.divider)
                        DataSourceRow(
                            category = "Live Precipitation Radar",
                            source = "RainViewer",
                            detail = "Composite Doppler radar mosaic and playback timeline"
                        )
                        HorizontalDivider(color = palette.divider)
                        DataSourceRow(
                            category = "City Search & Geocoding",
                            source = "Open-Meteo Geocoding",
                            detail = "Location lookup, coordinates, and timezones"
                        )
                        HorizontalDivider(color = palette.divider)
                        DataSourceRow(
                            category = "Map Tiles",
                            source = "OpenStreetMap",
                            detail = "Base cartography for the interactive radar map"
                        )
                        HorizontalDivider(color = palette.divider)
                        DataSourceRow(
                            category = "Moon & Astronomy",
                            source = "Meeus / ELP-2000 Ephemeris",
                            detail = "On-device lunar phase, illumination, rise/set, and eclipse calculations"
                        )
                    }
                }
            }

            // Cache Controls
            item {
                WeatherGlassCard(title = "Cache", titleIcon = Icons.Rounded.DeleteSweep) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Clear locally cached weather and radar data to force a fresh refresh.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.82f)
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.chipBg)
                                .clickable(onClick = onClearCache)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("settings_clear_cache_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = palette.onSkyPrimary)
                            Text("Clear Cache & Refetch Live Data", style = MaterialTheme.typography.labelLarge, color = palette.onSkyPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DataSourceRow(
    category: String,
    source: String,
    detail: String
) {
    val palette = LocalSkyPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = category,
                style = MaterialTheme.typography.titleSmall,
                color = palette.onSkyPrimary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = source,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.onSkySecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = palette.onSkySecondary.copy(alpha = 0.76f)
        )
    }
}

@Composable
private fun ThemePreviewCard(
    mode: AppThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) palette.chipActiveBg else palette.chipBg)
            .border(
                width = if (selected) 2.dp else 0.9.dp,
                color = if (selected) palette.accent else palette.cardBorder,
                shape = shape
            )
            .clickable {
                haptics.confirm()
                onClick()
            }
            .padding(10.dp)
            .testTag("theme_preview_${mode.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Mini Visual Mockup showing each theme's true identity
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(12.dp))
        ) {
            when (mode) {
                AppThemeMode.LIGHT -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(Color(0xFFDDEEFF), Color(0xFFF6FAFF))))
                            .padding(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .align(Alignment.BottomCenter)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                                .border(0.8.dp, Color(0xFFD6E2F0), RoundedCornerShape(8.dp))
                        )
                        Text("72°", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0E1726))
                    }
                }
                AppThemeMode.DARK -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(Color(0xFF0C121D), Color(0xFF05070B))))
                            .padding(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .align(Alignment.BottomCenter)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF161E2C))
                                .border(0.8.dp, Color(0xFF283448), RoundedCornerShape(8.dp))
                        )
                        Text("72°", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
                    }
                }
                AppThemeMode.SYSTEM -> {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(Brush.verticalGradient(listOf(Color(0xFFDDEEFF), Color.White)))
                                .padding(6.dp)
                        ) {
                            Text("Aa", style = MaterialTheme.typography.labelLarge, color = Color(0xFF0E1726))
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(Brush.verticalGradient(listOf(Color(0xFF111827), Color(0xFF05070B))))
                                .padding(6.dp),
                            contentAlignment = Alignment.TopEnd
                        ) {
                            Text("Aa", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        }
                    }
                }
                AppThemeMode.LIQUID_GLASS -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.linearGradient(listOf(Color(0xFF1462C4), Color(0xFF2E8AE6), Color(0xFF7B5BF2))))
                            .padding(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .background(Color(0x77FFE082))
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .align(Alignment.BottomCenter)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color(0x45FFFFFF))
                                .border(1.dp, Color(0x88FFFFFF), RoundedCornerShape(9.dp))
                        )
                        Text("72°", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = mode.label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.onSkyPrimary
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "${mode.label} selected",
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun PinWidgetChip(
    option: NativeWidgetSizeOption,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.chipBg)
            .border(0.8.dp, palette.cardBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("pin_widget_${option.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(Icons.Rounded.AddToHomeScreen, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
        Column {
            Text(option.label, style = MaterialTheme.typography.labelLarge, color = palette.onSkyPrimary, maxLines = 1)
            Text(option.dimensions, style = MaterialTheme.typography.labelSmall, color = palette.onSkySecondary)
        }
    }
}

@Composable
private fun SegmentedRow(
    label: String,
    options: List<Pair<String, Boolean>>,
    onSelect: (Int) -> Unit,
    tagPrefix: String
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = palette.onSkyPrimary)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(palette.chipBg)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            options.forEachIndexed { idx, (text, active) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (active) palette.chipActiveBg else Color.Transparent)
                        .clickable {
                            if (!active) haptics.confirm()
                            onSelect(idx)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("${tagPrefix}_$idx")
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) palette.onSkyPrimary else palette.onSkySecondary.copy(alpha = 0.80f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    switchTestTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = palette.onSkyPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.onSkySecondary.copy(alpha = 0.82f))
        }
        Switch(
            checked = checked,
            onCheckedChange = { next ->
                haptics.confirm()
                onCheckedChange(next)
            },
            modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = palette.accent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = palette.trackBg
            )
        )
    }
}
