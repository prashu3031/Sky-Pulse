package com.example.weather.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalSkyPalette
import com.example.ui.theme.SkyPulseTheme
import com.example.weather.data.local.PreferencesStore
import com.example.weather.data.local.WeatherDatabase
import com.example.weather.model.AppThemeMode
import com.example.weather.model.CityLocation
import com.example.weather.model.SkyMood
import com.example.weather.model.WidgetAppearanceMode
import com.example.weather.model.WidgetInstanceConfig
import com.example.weather.model.WidgetShapeStyle
import com.example.weather.model.WidgetTempUnitOverride
import com.example.weather.ui.components.DynamicWeatherBackdrop
import com.example.weather.ui.components.WeatherGlassCard
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import com.example.weather.ui.haptics.ProvideSkyPulseHaptics
import kotlinx.coroutines.launch

/**
 * Native Android App Widget Configuration Activity.
 * Allows selecting a specific city, °F/°C unit override, and theme override per home-screen widget.
 */
class WeatherWidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setResult(RESULT_CANCELED)
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val prefsStore = PreferencesStore(applicationContext)
        val db = WeatherDatabase.getInstance(applicationContext)

        val moonWidgetSize = WeatherWidgetSyncManager.detectMoonSizeForWidgetId(applicationContext, appWidgetId)
        val isMoonWidget = moonWidgetSize != null

        setContent {
            var appThemeMode by remember { mutableStateOf(AppThemeMode.LIQUID_GLASS) }
            var hapticEnabled by remember { mutableStateOf(true) }
            var savedCities by remember { mutableStateOf<List<CityLocation>>(emptyList()) }
            var selectedLocationId by remember { mutableStateOf<String?>(null) }
            var selectedUnit by remember { mutableStateOf(WidgetTempUnitOverride.FOLLOW_APP) }
            var selectedAppearance by remember { mutableStateOf(WidgetAppearanceMode.FOLLOW_APP) }
            var selectedShape by remember { mutableStateOf<WidgetShapeStyle?>(null) }
            var isSaving by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()

            LaunchedEffect(Unit) {
                val prefs = prefsStore.getPreferencesOnce()
                appThemeMode = prefs.themeMode
                hapticEnabled = prefs.hapticFeedbackEnabled
                val inst = prefsStore.getWidgetInstanceConfig(appWidgetId)
                selectedLocationId = inst.locationId
                selectedUnit = inst.tempUnitOverride
                selectedAppearance = inst.appearanceOverride
                selectedShape = inst.shapeOverride
                savedCities = db.savedLocationDao().getAllOnce().map { it.toDomain() }
            }

            SkyPulseTheme(
                themeMode = appThemeMode,
                skyMood = if (isMoonWidget) SkyMood.CLEAR_NIGHT else SkyMood.SUNNY
            ) {
                ProvideSkyPulseHaptics(enabled = hapticEnabled) {
                WidgetConfigScreenContent(
                    isMoonWidget = isMoonWidget,
                    savedCities = savedCities,
                    selectedLocationId = selectedLocationId,
                    selectedUnit = selectedUnit,
                    selectedAppearance = selectedAppearance,
                    selectedShape = selectedShape,
                    isSaving = isSaving,
                    onSelectLocation = { selectedLocationId = it },
                    onSelectUnit = { selectedUnit = it },
                    onSelectAppearance = { selectedAppearance = it },
                    onSelectShape = { selectedShape = it },
                    onCancel = { finish() },
                    onSave = {
                        isSaving = true
                        scope.launch {
                            val cfg = WidgetInstanceConfig(
                                appWidgetId = appWidgetId,
                                locationId = selectedLocationId,
                                tempUnitOverride = selectedUnit,
                                appearanceOverride = selectedAppearance,
                                shapeOverride = selectedShape
                            )
                            prefsStore.saveWidgetInstanceConfig(cfg)
                            val manager = AppWidgetManager.getInstance(applicationContext)
                            if (moonWidgetSize != null) {
                                MoonWidgetRenderer.updateMoonWidget(
                                    context = applicationContext,
                                    appWidgetManager = manager,
                                    appWidgetId = appWidgetId,
                                    size = moonWidgetSize
                                )
                            } else {
                                val tier = WeatherWidgetSyncManager.detectTierForWidgetId(applicationContext, appWidgetId)
                                WeatherWidgetRenderer.updateWidget(
                                    context = applicationContext,
                                    appWidgetManager = manager,
                                    appWidgetId = appWidgetId,
                                    defaultTier = tier,
                                    forceNetwork = false,
                                    cacheOnly = true
                                )
                            }
                            val interval = prefsStore.getPreferencesOnce().widgetPreferences.refreshIntervalMinutes
                            WeatherWidgetSyncManager.schedulePeriodicRefresh(
                                context = applicationContext,
                                intervalMinutes = interval,
                                replaceExisting = false
                            )
                            WeatherWidgetSyncManager.enqueueImmediateRefresh(applicationContext)
                            val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                            setResult(RESULT_OK, resultIntent)
                            finish()
                        }
                    }
                )
                }
            }
        }
    }
}

@Composable
private fun WidgetConfigScreenContent(
    isMoonWidget: Boolean,
    savedCities: List<CityLocation>,
    selectedLocationId: String?,
    selectedUnit: WidgetTempUnitOverride,
    selectedAppearance: WidgetAppearanceMode,
    selectedShape: WidgetShapeStyle?,
    isSaving: Boolean,
    onSelectLocation: (String?) -> Unit,
    onSelectUnit: (WidgetTempUnitOverride) -> Unit,
    onSelectAppearance: (WidgetAppearanceMode) -> Unit,
    onSelectShape: (WidgetShapeStyle?) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    Box(modifier = Modifier.fillMaxSize()) {
        DynamicWeatherBackdrop(skyMood = if (isMoonWidget) SkyMood.CLEAR_NIGHT else SkyMood.SUNNY)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = if (isMoonWidget) "Configure Moon Widget" else "Configure Home Widget",
                        style = MaterialTheme.typography.headlineLarge,
                        color = palette.onSkyPrimary
                    )
                    Text(
                        text = if (isMoonWidget) {
                            "Choose the city for moonrise/moonset calculations, theme, and widget shape."
                        } else {
                            "Customize this widget's city, temperature unit, and appearance."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onSkySecondary
                    )
                }
            }

            // Location Picker
            item {
                WeatherGlassCard(title = "Widget Location", titleIcon = Icons.Rounded.LocationOn) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ConfigOptionRow(
                            label = "Follow Default / Current Location",
                            selected = selectedLocationId == null,
                            onClick = { onSelectLocation(null) }
                        )
                        savedCities.forEach { city ->
                            ConfigOptionRow(
                                label = if (city.isCurrentLocation) "${city.name} (GPS)" else city.name,
                                selected = selectedLocationId == city.id,
                                onClick = { onSelectLocation(city.id) }
                            )
                        }
                    }
                }
            }

            // Per-widget Temperature Unit Override (Weather widgets only)
            if (!isMoonWidget) {
                item {
                    WeatherGlassCard(title = "Temperature Unit", titleIcon = Icons.Rounded.DeviceThermostat) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            WidgetTempUnitOverride.entries.forEach { opt ->
                                ConfigOptionRow(
                                    label = opt.label,
                                    selected = selectedUnit == opt,
                                    onClick = { onSelectUnit(opt) }
                                )
                            }
                        }
                    }
                }
            }

            // Per-widget Appearance Override
            item {
                WeatherGlassCard(title = "Widget Appearance", titleIcon = Icons.Rounded.Palette) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        WidgetAppearanceMode.entries.forEach { mode ->
                            ConfigOptionRow(
                                label = mode.label,
                                selected = selectedAppearance == mode,
                                onClick = { onSelectAppearance(mode) }
                            )
                        }
                    }
                }
            }

            // Per-widget Shape Override (One UI Oval, Soft Squircle, Classic, Circle/Pebble)
            item {
                WeatherGlassCard(title = "Widget Shape", titleIcon = Icons.Rounded.RoundedCorner) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ConfigOptionRow(
                            label = "Follow Default Shape",
                            selected = selectedShape == null,
                            onClick = { onSelectShape(null) }
                        )
                        WidgetShapeStyle.entries.forEach { style ->
                            ConfigOptionRow(
                                label = "${style.label} — ${style.tagline}",
                                selected = selectedShape == style,
                                onClick = { onSelectShape(style) }
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                        Text("Cancel", color = palette.onSkySecondary)
                    }
                    Button(
                        onClick = {
                            haptics.confirm()
                            onSave()
                        },
                        enabled = !isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                        modifier = Modifier.weight(2f)
                    ) {
                        Text(if (isSaving) "Applying…" else "Save Widget", fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun ConfigOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) palette.chipActiveBg else palette.chipBg)
            .border(
                width = if (selected) 1.5.dp else 0.7.dp,
                color = if (selected) palette.accent else palette.cardBorder,
                shape = shape
            )
            .clickable {
                if (!selected) haptics.confirm()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = palette.onSkyPrimary
        )
        if (selected) {
            Text("Selected", style = MaterialTheme.typography.labelMedium, color = palette.accent)
        }
    }
}
