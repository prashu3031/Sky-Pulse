package com.example.weather.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.weather.model.AppThemeMode
import com.example.weather.model.NotificationPreferences
import com.example.weather.model.TempUnit
import com.example.weather.model.UserPreferences
import com.example.weather.model.WidgetAppearanceMode
import com.example.weather.model.WidgetInstanceConfig
import com.example.weather.model.WidgetPreferences
import com.example.weather.model.WidgetShapeStyle
import com.example.weather.model.WidgetTempUnitOverride
import com.example.weather.model.WindUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Locale

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "skypulse_prefs")

class PreferencesStore(private val context: Context) {

    private object Keys {
        val TEMP_UNIT = stringPreferencesKey("temp_unit")
        val WIND_UNIT = stringPreferencesKey("wind_unit")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_DETECT_LOCATION = booleanPreferencesKey("auto_detect_location")
        val DEFAULT_LOCATION_ID = stringPreferencesKey("default_location_id")
        val ACTIVE_LOCATION_ID = stringPreferencesKey("active_location_id")
        val REFRESH_INTERVAL_MIN = intPreferencesKey("refresh_interval_min")
        val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        val ANIMATED_WEATHER_ENABLED = booleanPreferencesKey("animated_weather_enabled")

        // Notifications
        val NOTIF_RAIN_SOON = booleanPreferencesKey("notif_rain_soon")
        val NOTIF_HEAVY_RAIN = booleanPreferencesKey("notif_heavy_rain")
        val NOTIF_TEMP_DROP = booleanPreferencesKey("notif_temp_drop")
        val NOTIF_TEMP_DROP_C = intPreferencesKey("notif_temp_drop_c")
        val NOTIF_SEVERE = booleanPreferencesKey("notif_severe")
        val NOTIF_EXTREME_HEAT = booleanPreferencesKey("notif_extreme_heat")
        val NOTIF_HEAT_C = intPreferencesKey("notif_heat_c")
        val NOTIF_SNOWFALL = booleanPreferencesKey("notif_snowfall")
        val NOTIF_MORNING_SUMMARY = booleanPreferencesKey("notif_morning_summary")

        // Global Home-Screen Widget Preferences
        val WIDGET_DEFAULT_LOCATION_ID = stringPreferencesKey("widget_default_location_id")
        val WIDGET_DEFAULT_TEMP_UNIT = stringPreferencesKey("widget_default_temp_unit")
        val WIDGET_REFRESH_INTERVAL_MIN = intPreferencesKey("widget_refresh_interval_min")
        val WIDGET_APPEARANCE_MODE = stringPreferencesKey("widget_appearance_mode")
        val WIDGET_SHAPE_STYLE = stringPreferencesKey("widget_shape_style")

        // Per-instance widget config keys
        fun widgetLocationKey(id: Int) = stringPreferencesKey("widget_inst_loc_$id")
        fun widgetUnitKey(id: Int) = stringPreferencesKey("widget_inst_unit_$id")
        fun widgetAppearanceKey(id: Int) = stringPreferencesKey("widget_inst_theme_$id")
        fun widgetShapeKey(id: Int) = stringPreferencesKey("widget_inst_shape_$id")
    }

    private fun defaultTempUnitForLocale(): TempUnit {
        val country = Locale.getDefault().country.uppercase(Locale.US)
        return if (country in setOf("US", "BS", "BZ", "KY", "PW", "LR", "")) TempUnit.FAHRENHEIT else TempUnit.CELSIUS
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            tempUnit = prefs[Keys.TEMP_UNIT]?.let { runCatching { TempUnit.valueOf(it) }.getOrNull() }
                ?: defaultTempUnitForLocale(),
            windUnit = prefs[Keys.WIND_UNIT]?.let { runCatching { WindUnit.valueOf(it) }.getOrNull() }
                ?: WindUnit.MPH,
            use24HourTime = prefs[Keys.USE_24_HOUR] ?: false,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.LIQUID_GLASS,
            autoDetectLocation = prefs[Keys.AUTO_DETECT_LOCATION] ?: true,
            defaultLocationId = prefs[Keys.DEFAULT_LOCATION_ID],
            refreshIntervalMinutes = prefs[Keys.REFRESH_INTERVAL_MIN] ?: 15,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK_ENABLED] ?: true,
            animatedWeatherEnabled = prefs[Keys.ANIMATED_WEATHER_ENABLED] ?: true,
            notifications = NotificationPreferences(
                rainSoonEnabled = prefs[Keys.NOTIF_RAIN_SOON] ?: true,
                heavyRainEnabled = prefs[Keys.NOTIF_HEAVY_RAIN] ?: true,
                tempDropEnabled = prefs[Keys.NOTIF_TEMP_DROP] ?: true,
                tempDropThresholdC = prefs[Keys.NOTIF_TEMP_DROP_C] ?: 5,
                severeAlertsEnabled = prefs[Keys.NOTIF_SEVERE] ?: true,
                extremeHeatEnabled = prefs[Keys.NOTIF_EXTREME_HEAT] ?: true,
                heatThresholdC = prefs[Keys.NOTIF_HEAT_C] ?: 34,
                snowfallEnabled = prefs[Keys.NOTIF_SNOWFALL] ?: true,
                dailyMorningSummaryEnabled = prefs[Keys.NOTIF_MORNING_SUMMARY] ?: true
            ),
            widgetPreferences = WidgetPreferences(
                defaultLocationId = prefs[Keys.WIDGET_DEFAULT_LOCATION_ID],
                defaultTempUnit = prefs[Keys.WIDGET_DEFAULT_TEMP_UNIT]?.let {
                    runCatching { WidgetTempUnitOverride.valueOf(it) }.getOrNull()
                } ?: WidgetTempUnitOverride.FOLLOW_APP,
                refreshIntervalMinutes = prefs[Keys.WIDGET_REFRESH_INTERVAL_MIN] ?: 15,
                appearanceMode = prefs[Keys.WIDGET_APPEARANCE_MODE]?.let {
                    runCatching { WidgetAppearanceMode.valueOf(it) }.getOrNull()
                } ?: WidgetAppearanceMode.FOLLOW_APP,
                shapeStyle = prefs[Keys.WIDGET_SHAPE_STYLE]?.let {
                    runCatching { WidgetShapeStyle.valueOf(it) }.getOrNull()
                } ?: WidgetShapeStyle.ONE_UI_OVAL
            )
        )
    }

    suspend fun getPreferencesOnce(): UserPreferences = preferencesFlow.first()

    suspend fun getActiveLocationIdOnce(): String? = context.dataStore.data.first()[Keys.ACTIVE_LOCATION_ID]

    suspend fun setActiveLocationId(locationId: String?) {
        context.dataStore.edit {
            if (locationId == null) it.remove(Keys.ACTIVE_LOCATION_ID)
            else it[Keys.ACTIVE_LOCATION_ID] = locationId
        }
    }

    suspend fun setTempUnit(unit: TempUnit) {
        context.dataStore.edit { it[Keys.TEMP_UNIT] = unit.name }
    }

    suspend fun setWindUnit(unit: WindUnit) {
        context.dataStore.edit { it[Keys.WIND_UNIT] = unit.name }
    }

    suspend fun setUse24HourTime(use24: Boolean) {
        context.dataStore.edit { it[Keys.USE_24_HOUR] = use24 }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAutoDetectLocation(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_DETECT_LOCATION] = enabled }
    }

    suspend fun setDefaultLocationId(locationId: String?) {
        context.dataStore.edit {
            if (locationId == null) it.remove(Keys.DEFAULT_LOCATION_ID)
            else it[Keys.DEFAULT_LOCATION_ID] = locationId
        }
    }

    suspend fun setRefreshIntervalMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.REFRESH_INTERVAL_MIN] = minutes }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTIC_FEEDBACK_ENABLED] = enabled }
    }

    suspend fun setAnimatedWeatherEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ANIMATED_WEATHER_ENABLED] = enabled }
    }

    suspend fun updateNotifications(notif: NotificationPreferences) {
        context.dataStore.edit {
            it[Keys.NOTIF_RAIN_SOON] = notif.rainSoonEnabled
            it[Keys.NOTIF_HEAVY_RAIN] = notif.heavyRainEnabled
            it[Keys.NOTIF_TEMP_DROP] = notif.tempDropEnabled
            it[Keys.NOTIF_TEMP_DROP_C] = notif.tempDropThresholdC
            it[Keys.NOTIF_SEVERE] = notif.severeAlertsEnabled
            it[Keys.NOTIF_EXTREME_HEAT] = notif.extremeHeatEnabled
            it[Keys.NOTIF_HEAT_C] = notif.heatThresholdC
            it[Keys.NOTIF_SNOWFALL] = notif.snowfallEnabled
            it[Keys.NOTIF_MORNING_SUMMARY] = notif.dailyMorningSummaryEnabled
        }
    }

    suspend fun updateWidgetPreferences(wp: WidgetPreferences) {
        context.dataStore.edit {
            if (wp.defaultLocationId == null) it.remove(Keys.WIDGET_DEFAULT_LOCATION_ID)
            else it[Keys.WIDGET_DEFAULT_LOCATION_ID] = wp.defaultLocationId
            it[Keys.WIDGET_DEFAULT_TEMP_UNIT] = wp.defaultTempUnit.name
            it[Keys.WIDGET_REFRESH_INTERVAL_MIN] = wp.refreshIntervalMinutes
            it[Keys.WIDGET_APPEARANCE_MODE] = wp.appearanceMode.name
            it[Keys.WIDGET_SHAPE_STYLE] = wp.shapeStyle.name
        }
    }

    // Per-widget instance configuration (location, °F/°C/Both override, appearance & shape override)
    suspend fun saveWidgetInstanceConfig(config: WidgetInstanceConfig) {
        context.dataStore.edit {
            val locKey = Keys.widgetLocationKey(config.appWidgetId)
            if (config.locationId == null) it.remove(locKey) else it[locKey] = config.locationId
            it[Keys.widgetUnitKey(config.appWidgetId)] = config.tempUnitOverride.name
            it[Keys.widgetAppearanceKey(config.appWidgetId)] = config.appearanceOverride.name
            val shapeKey = Keys.widgetShapeKey(config.appWidgetId)
            if (config.shapeOverride == null) it.remove(shapeKey) else it[shapeKey] = config.shapeOverride.name
        }
    }

    suspend fun getWidgetInstanceConfig(appWidgetId: Int): WidgetInstanceConfig {
        val prefs = context.dataStore.data.first()
        return WidgetInstanceConfig(
            appWidgetId = appWidgetId,
            locationId = prefs[Keys.widgetLocationKey(appWidgetId)],
            tempUnitOverride = prefs[Keys.widgetUnitKey(appWidgetId)]?.let {
                runCatching { WidgetTempUnitOverride.valueOf(it) }.getOrNull()
            } ?: WidgetTempUnitOverride.FOLLOW_APP,
            appearanceOverride = prefs[Keys.widgetAppearanceKey(appWidgetId)]?.let {
                runCatching { WidgetAppearanceMode.valueOf(it) }.getOrNull()
            } ?: WidgetAppearanceMode.FOLLOW_APP,
            shapeOverride = prefs[Keys.widgetShapeKey(appWidgetId)]?.let {
                runCatching { WidgetShapeStyle.valueOf(it) }.getOrNull()
            }
        )
    }

    suspend fun removeWidgetInstanceConfig(appWidgetId: Int) {
        context.dataStore.edit {
            it.remove(Keys.widgetLocationKey(appWidgetId))
            it.remove(Keys.widgetUnitKey(appWidgetId))
            it.remove(Keys.widgetAppearanceKey(appWidgetId))
            it.remove(Keys.widgetShapeKey(appWidgetId))
        }
    }
}
