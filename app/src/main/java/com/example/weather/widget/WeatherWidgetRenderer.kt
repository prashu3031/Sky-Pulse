package com.example.weather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.weather.data.local.PreferencesStore
import com.example.weather.data.local.WeatherDatabase
import com.example.weather.data.provider.NetworkClientFactory
import com.example.weather.data.repository.WeatherRepository
import com.example.weather.model.AppThemeMode
import com.example.weather.model.CityLocation
import com.example.weather.model.SkyMood
import com.example.weather.model.TempUnit
import com.example.weather.model.UserPreferences
import com.example.weather.model.WeatherBundle
import com.example.weather.model.WeatherCondition
import com.example.weather.model.WeatherFormatter
import com.example.weather.model.WidgetAppearanceMode
import com.example.weather.model.WidgetInstanceConfig
import com.example.weather.model.WidgetShapeStyle
import com.example.weather.model.WidgetTempUnitOverride
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

enum class WidgetLayoutTier {
    COMPACT, SMALL, MEDIUM, DUAL_SMALL, DUAL_MEDIUM, LARGE, EXTRA_LARGE
}

private sealed interface WidgetTempDisplay {
    data class Single(val unit: TempUnit) : WidgetTempDisplay
    data object DualBoth : WidgetTempDisplay
}

object WeatherWidgetRenderer {

    suspend fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        defaultTier: WidgetLayoutTier,
        forceNetwork: Boolean = false,
        cacheOnly: Boolean = false,
        preloadedBundle: WeatherBundle? = null
    ) {
        val db = WeatherDatabase.getInstance(context)
        val prefsStore = PreferencesStore(context)
        val repo = WeatherRepository(
            provider = NetworkClientFactory.createOpenMeteoProvider(),
            locationDao = db.savedLocationDao(),
            cacheDao = db.weatherCacheDao(),
            preferencesStore = prefsStore
        )
        repo.ensureDefaultLocationsSeeded()

        val prefs = prefsStore.getPreferencesOnce()
        val instanceCfg = prefsStore.getWidgetInstanceConfig(appWidgetId)
        val savedCities = repo.getSavedLocationsOnce()
        val activeLocId = prefsStore.getActiveLocationIdOnce()

        val targetLocation = resolveWidgetLocation(
            instanceCfg = instanceCfg,
            prefs = prefs,
            activeLocationId = activeLocId,
            savedLocations = savedCities
        ) ?: return

        val tempDisplay = resolveTempDisplay(defaultTier, instanceCfg, prefs)
        val resolvedTheme = resolveBackgroundTheme(context, instanceCfg, prefs)
        val resolvedShape = instanceCfg.shapeOverride ?: prefs.widgetPreferences.shapeStyle

        val bundle = when {
            preloadedBundle != null -> preloadedBundle
            cacheOnly -> repo.getCachedWeatherOnce(targetLocation)
            else -> repo.getWeather(
                location = targetLocation,
                forceRefresh = forceNetwork,
                maxCacheAgeMinutes = prefs.widgetPreferences.refreshIntervalMinutes
            ).getOrNull()
        }

        val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val tier = resolveResponsiveTier(defaultTier, tempDisplay, minW, minH)

        val views = buildRemoteViews(
            context = context,
            tier = tier,
            location = targetLocation,
            bundle = bundle,
            tempDisplay = tempDisplay,
            prefs = prefs,
            bgTheme = resolvedTheme,
            shape = resolvedShape,
            minW = minW,
            minH = minH,
            appWidgetId = appWidgetId
        )

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    internal fun resolveWidgetLocation(
        instanceCfg: WidgetInstanceConfig,
        prefs: UserPreferences,
        activeLocationId: String?,
        savedLocations: List<CityLocation>
    ): CityLocation? {
        if (savedLocations.isEmpty()) return null
        val preferredIds = listOfNotNull(
            instanceCfg.locationId,
            prefs.widgetPreferences.defaultLocationId,
            activeLocationId,
            prefs.defaultLocationId
        )
        for (id in preferredIds) {
            val match = savedLocations.firstOrNull { it.id == id }
            if (match != null) return match
        }
        return savedLocations.first()
    }

    private fun resolveTempDisplay(
        defaultTier: WidgetLayoutTier,
        instanceCfg: WidgetInstanceConfig,
        prefs: UserPreferences
    ): WidgetTempDisplay {
        // Dedicated Dual °F/°C widgets default to showing both units unless explicitly overridden per-instance
        val isDedicatedDual = defaultTier == WidgetLayoutTier.DUAL_SMALL || defaultTier == WidgetLayoutTier.DUAL_MEDIUM
        return when (instanceCfg.tempUnitOverride) {
            WidgetTempUnitOverride.FAHRENHEIT -> WidgetTempDisplay.Single(TempUnit.FAHRENHEIT)
            WidgetTempUnitOverride.CELSIUS -> WidgetTempDisplay.Single(TempUnit.CELSIUS)
            WidgetTempUnitOverride.BOTH -> WidgetTempDisplay.DualBoth
            WidgetTempUnitOverride.FOLLOW_APP -> {
                if (isDedicatedDual) return WidgetTempDisplay.DualBoth
                when (prefs.widgetPreferences.defaultTempUnit) {
                    WidgetTempUnitOverride.FAHRENHEIT -> WidgetTempDisplay.Single(TempUnit.FAHRENHEIT)
                    WidgetTempUnitOverride.CELSIUS -> WidgetTempDisplay.Single(TempUnit.CELSIUS)
                    WidgetTempUnitOverride.BOTH -> WidgetTempDisplay.DualBoth
                    WidgetTempUnitOverride.FOLLOW_APP -> WidgetTempDisplay.Single(prefs.tempUnit)
                }
            }
        }
    }

    private fun resolveBackgroundTheme(
        context: Context,
        instanceCfg: WidgetInstanceConfig,
        prefs: UserPreferences
    ): WidgetShapeRenderer.BackgroundTheme {
        val requested = if (instanceCfg.appearanceOverride != WidgetAppearanceMode.FOLLOW_APP) {
            instanceCfg.appearanceOverride
        } else {
            prefs.widgetPreferences.appearanceMode
        }

        return when (requested) {
            WidgetAppearanceMode.LIGHT -> WidgetShapeRenderer.BackgroundTheme.LIGHT
            WidgetAppearanceMode.DARK -> WidgetShapeRenderer.BackgroundTheme.DARK
            WidgetAppearanceMode.LIQUID_GLASS -> WidgetShapeRenderer.BackgroundTheme.LIQUID_GLASS
            WidgetAppearanceMode.FOLLOW_APP -> when (prefs.themeMode) {
                AppThemeMode.LIGHT -> WidgetShapeRenderer.BackgroundTheme.LIGHT
                AppThemeMode.DARK -> WidgetShapeRenderer.BackgroundTheme.DARK
                AppThemeMode.LIQUID_GLASS -> WidgetShapeRenderer.BackgroundTheme.LIQUID_GLASS
                AppThemeMode.SYSTEM -> {
                    val nightFlags = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                    if (nightFlags == Configuration.UI_MODE_NIGHT_YES) WidgetShapeRenderer.BackgroundTheme.DARK
                    else WidgetShapeRenderer.BackgroundTheme.WEATHER_GRADIENT
                }
            }
        }
    }

    /**
     * Respects the exact widget size chosen by the user so a 2x2 Small widget stays clean and minimal
     * (never upgraded into a cramped multi-column hourly layout on tall One UI grids), upgrades Small/Medium
     * into their Dual °F/°C layout variants when Both units are enabled, and safely downgrades if shrunk.
     */
    private fun resolveResponsiveTier(
        defaultTier: WidgetLayoutTier,
        tempDisplay: WidgetTempDisplay,
        minW: Int,
        minH: Int
    ): WidgetLayoutTier {
        val wantsDual = tempDisplay is WidgetTempDisplay.DualBoth
        val smallTier = if (wantsDual) WidgetLayoutTier.DUAL_SMALL else WidgetLayoutTier.SMALL
        val mediumTier = if (wantsDual) WidgetLayoutTier.DUAL_MEDIUM else WidgetLayoutTier.MEDIUM

        if (minW <= 0 || minH <= 0) {
            return when (defaultTier) {
                WidgetLayoutTier.SMALL -> smallTier
                WidgetLayoutTier.MEDIUM -> mediumTier
                else -> defaultTier
            }
        }
        if (minH < 95) return WidgetLayoutTier.COMPACT

        return when (defaultTier) {
            WidgetLayoutTier.COMPACT -> WidgetLayoutTier.COMPACT
            WidgetLayoutTier.SMALL, WidgetLayoutTier.DUAL_SMALL -> smallTier
            WidgetLayoutTier.MEDIUM, WidgetLayoutTier.DUAL_MEDIUM ->
                if (minW < 210) smallTier else mediumTier
            WidgetLayoutTier.LARGE -> when {
                minW < 210 -> smallTier
                minH < 175 -> mediumTier
                else -> WidgetLayoutTier.LARGE
            }
            WidgetLayoutTier.EXTRA_LARGE -> when {
                minW < 210 -> smallTier
                minH < 175 -> mediumTier
                minH < 245 -> WidgetLayoutTier.LARGE
                else -> WidgetLayoutTier.EXTRA_LARGE
            }
        }
    }

    private fun buildRemoteViews(
        context: Context,
        tier: WidgetLayoutTier,
        location: CityLocation,
        bundle: WeatherBundle?,
        tempDisplay: WidgetTempDisplay,
        prefs: UserPreferences,
        bgTheme: WidgetShapeRenderer.BackgroundTheme,
        shape: WidgetShapeStyle,
        minW: Int,
        minH: Int,
        appWidgetId: Int
    ): RemoteViews {
        val layoutRes = when (tier) {
            WidgetLayoutTier.COMPACT -> R.layout.widget_weather_compact
            WidgetLayoutTier.SMALL -> R.layout.widget_weather_small
            WidgetLayoutTier.DUAL_SMALL -> R.layout.widget_weather_dual_small
            WidgetLayoutTier.MEDIUM -> R.layout.widget_weather_medium
            WidgetLayoutTier.DUAL_MEDIUM -> R.layout.widget_weather_dual_medium
            WidgetLayoutTier.LARGE -> R.layout.widget_weather_large
            WidgetLayoutTier.EXTRA_LARGE -> R.layout.widget_weather_xlarge
        }
        val views = RemoteViews(context.packageName, layoutRes)

        // Tap widget to launch app directly to that widget's city
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("extra_location_id", location.id)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            appWidgetId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

        val isLight = bgTheme == WidgetShapeRenderer.BackgroundTheme.LIGHT
        val primaryText = if (isLight) Color.parseColor("#0E1726") else Color.WHITE
        val secondaryText = if (isLight) Color.parseColor("#4D5E75") else Color.parseColor("#DCEEFF")
        val mutedText = if (isLight) Color.parseColor("#64748B") else Color.parseColor("#B8D8FA")
        val rainColor = if (isLight) Color.parseColor("#0284C7") else Color.parseColor("#7CE7FF")
        val innerPillRes = if (isLight) R.drawable.widget_inner_pill_light else R.drawable.widget_inner_pill

        val mood = bundle?.current?.let { WeatherFormatter.determineSkyMood(it) } ?: SkyMood.SUNNY
        val bgBitmap = WidgetShapeRenderer.renderBackgroundBitmap(
            shape = shape,
            theme = bgTheme,
            mood = mood,
            tier = tier,
            widgetWidthDp = minW,
            widgetHeightDp = minH,
            temperatureC = bundle?.current?.temperatureC
        )
        views.setImageViewBitmap(R.id.widget_bg_image, bgBitmap)
        WidgetShapeRenderer.applySafeContentPadding(context, views, shape, tier)

        views.setTextViewText(R.id.widget_city, location.name)
        views.setTextColor(R.id.widget_city, primaryText)
        views.setTextColor(R.id.widget_temp, primaryText)
        views.setTextColor(R.id.widget_hl, secondaryText)
        if (tier != WidgetLayoutTier.COMPACT) {
            views.setTextColor(R.id.widget_condition, primaryText)
        }
        if (tier == WidgetLayoutTier.DUAL_SMALL || tier == WidgetLayoutTier.DUAL_MEDIUM) {
            views.setInt(R.id.widget_temp_alt, "setBackgroundResource", innerPillRes)
            views.setTextColor(R.id.widget_temp_alt, primaryText)
        }

        if (bundle == null) {
            views.setTextViewText(R.id.widget_temp, "--°")
            if (tier != WidgetLayoutTier.COMPACT) {
                views.setTextViewText(R.id.widget_condition, "Tap to load")
            }
            views.setTextViewText(R.id.widget_hl, "H:--° L:--°")
            return views
        }

        val aligned = alignBundleToCurrentTime(bundle)
        val cur = aligned.current
        val liveHourly = aligned.liveHourly
        val singleUnit = (tempDisplay as? WidgetTempDisplay.Single)?.unit ?: prefs.tempUnit
        val isDual = tempDisplay is WidgetTempDisplay.DualBoth

        // Primary & Dual temperature formatting
        when (tier) {
            WidgetLayoutTier.DUAL_SMALL, WidgetLayoutTier.DUAL_MEDIUM -> {
                val fText = WeatherFormatter.formatTemp(cur.temperatureC, TempUnit.FAHRENHEIT, includeUnit = true)
                val cText = WeatherFormatter.formatTemp(cur.temperatureC, TempUnit.CELSIUS, includeUnit = true)
                views.setTextViewText(R.id.widget_temp, fText)
                views.setTextViewText(R.id.widget_temp_alt, cText)
                val hiF = WeatherFormatter.formatTemp(cur.todayHighC, TempUnit.FAHRENHEIT)
                val hiC = WeatherFormatter.formatTemp(cur.todayHighC, TempUnit.CELSIUS)
                val loF = WeatherFormatter.formatTemp(cur.todayLowC, TempUnit.FAHRENHEIT)
                val loC = WeatherFormatter.formatTemp(cur.todayLowC, TempUnit.CELSIUS)
                views.setTextViewText(R.id.widget_hl, "H:$hiF/$hiC L:$loF/$loC")
            }
            else -> {
                if (isDual) {
                    val fText = WeatherFormatter.formatTemp(cur.temperatureC, TempUnit.FAHRENHEIT, includeUnit = true)
                    val cText = WeatherFormatter.formatTemp(cur.temperatureC, TempUnit.CELSIUS, includeUnit = true)
                    views.setTextViewText(R.id.widget_temp, "$fText/$cText")
                    val hiF = WeatherFormatter.formatTemp(cur.todayHighC, TempUnit.FAHRENHEIT)
                    val hiC = WeatherFormatter.formatTemp(cur.todayHighC, TempUnit.CELSIUS)
                    val loF = WeatherFormatter.formatTemp(cur.todayLowC, TempUnit.FAHRENHEIT)
                    val loC = WeatherFormatter.formatTemp(cur.todayLowC, TempUnit.CELSIUS)
                    views.setTextViewText(R.id.widget_hl, "H:$hiF/$hiC L:$loF/$loC")
                } else {
                    views.setTextViewText(R.id.widget_temp, WeatherFormatter.formatTemp(cur.temperatureC, singleUnit))
                    val hlSep = if (tier == WidgetLayoutTier.COMPACT) " " else "  "
                    views.setTextViewText(
                        R.id.widget_hl,
                        "H:${WeatherFormatter.formatTemp(cur.todayHighC, singleUnit)}${hlSep}L:${WeatherFormatter.formatTemp(cur.todayLowC, singleUnit)}"
                    )
                }
            }
        }

        if (tier != WidgetLayoutTier.COMPACT) {
            views.setTextViewText(R.id.widget_condition, cur.condition.label)
        }
        views.setImageViewResource(R.id.widget_icon, weatherIconDrawable(cur.condition, cur.isDay))

        val timePattern = if (prefs.use24HourTime) "HH:mm" else "h:mm a"
        val updatedClock = SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(bundle.fetchedAtMillis))
        if (tier == WidgetLayoutTier.LARGE || tier == WidgetLayoutTier.EXTRA_LARGE) {
            views.setTextViewText(R.id.widget_updated, updatedClock)
            views.setTextColor(R.id.widget_updated, mutedText)
        }

        // Populate Hourly Strip ONLY for wider widgets (Medium 4x2, Dual Medium 4x2, Large 4x3, Extra-Large 4x4)
        if (tier == WidgetLayoutTier.MEDIUM || tier == WidgetLayoutTier.DUAL_MEDIUM || tier == WidgetLayoutTier.LARGE || tier == WidgetLayoutTier.EXTRA_LARGE) {
            views.setInt(R.id.widget_hourly_container, "setBackgroundResource", innerPillRes)
            val hourCount = if (tier == WidgetLayoutTier.LARGE) 6 else 5
            val timeIds = listOf(R.id.hour_time_0, R.id.hour_time_1, R.id.hour_time_2, R.id.hour_time_3, R.id.hour_time_4, R.id.hour_time_5)
            val iconIds = listOf(R.id.hour_icon_0, R.id.hour_icon_1, R.id.hour_icon_2, R.id.hour_icon_3, R.id.hour_icon_4, R.id.hour_icon_5)
            val tempIds = listOf(R.id.hour_temp_0, R.id.hour_temp_1, R.id.hour_temp_2, R.id.hour_temp_3, R.id.hour_temp_4, R.id.hour_temp_5)
            val tempAltIds = listOf(R.id.hour_temp_alt_0, R.id.hour_temp_alt_1, R.id.hour_temp_alt_2, R.id.hour_temp_alt_3, R.id.hour_temp_alt_4)
            val rainIds = listOf(R.id.hour_rain_0, R.id.hour_rain_1, R.id.hour_rain_2, R.id.hour_rain_3, R.id.hour_rain_4, R.id.hour_rain_5)

            for (i in 0 until hourCount) {
                val pt = liveHourly.getOrNull(i) ?: continue
                val label = if (i == 0) "Now" else formatWidgetHourNoWrap(pt.timeIso, prefs.use24HourTime)
                views.setTextViewText(timeIds[i], label)
                views.setTextColor(timeIds[i], secondaryText)
                views.setImageViewResource(iconIds[i], weatherIconDrawable(pt.condition, pt.isDay))
                if (tier == WidgetLayoutTier.DUAL_MEDIUM) {
                    views.setTextViewText(tempIds[i], WeatherFormatter.formatTemp(pt.temperatureC, TempUnit.FAHRENHEIT, includeUnit = true))
                    views.setTextColor(tempIds[i], primaryText)
                    views.setTextViewText(tempAltIds[i], WeatherFormatter.formatTemp(pt.temperatureC, TempUnit.CELSIUS, includeUnit = true))
                    views.setTextColor(tempAltIds[i], secondaryText)
                } else {
                    views.setTextViewText(tempIds[i], WeatherFormatter.formatTemp(pt.temperatureC, singleUnit))
                    views.setTextColor(tempIds[i], primaryText)
                }
                if (tier == WidgetLayoutTier.LARGE) {
                    val showRain = pt.precipProbabilityPct >= 15
                    views.setTextViewText(rainIds[i], if (showRain) "${pt.precipProbabilityPct}%" else "0%")
                    views.setTextColor(rainIds[i], rainColor)
                    views.setViewVisibility(rainIds[i], if (showRain) View.VISIBLE else View.INVISIBLE)
                }
            }
        }

        // Populate Large Bottom Metrics (Precip, Sunrise/Sunset, Wind & UV)
        if (tier == WidgetLayoutTier.LARGE) {
            views.setInt(R.id.widget_details_container, "setBackgroundResource", innerPillRes)
            val today = bundle.daily.firstOrNull()
            val rainPct = today?.precipProbabilityMaxPct ?: bundle.hourly.firstOrNull()?.precipProbabilityPct ?: 0
            val sunLabel = if (cur.isDay) "SUNSET" else "SUNRISE"
            val sunTime = WeatherFormatter.formatIsoClock(if (cur.isDay) cur.sunsetIso else cur.sunriseIso, prefs.use24HourTime)
            val windUv = "${WeatherFormatter.formatWind(cur.windSpeedKmh, prefs.windUnit)} • UV ${cur.uvIndex.roundToInt()}"

            views.setTextViewText(R.id.detail_label_0, "PRECIP")
            views.setTextColor(R.id.detail_label_0, mutedText)
            views.setTextViewText(R.id.detail_val_0, "$rainPct%")
            views.setTextColor(R.id.detail_val_0, primaryText)

            views.setTextViewText(R.id.detail_label_1, sunLabel)
            views.setTextColor(R.id.detail_label_1, mutedText)
            views.setTextViewText(R.id.detail_val_1, sunTime)
            views.setTextColor(R.id.detail_val_1, primaryText)

            views.setTextViewText(R.id.detail_label_2, "WIND • UV")
            views.setTextColor(R.id.detail_label_2, mutedText)
            views.setTextViewText(R.id.detail_val_2, windUv)
            views.setTextColor(R.id.detail_val_2, primaryText)
        }

        // Populate Extra-Large Multi-Day Forecast Overview (5 days from 10-day forecast)
        if (tier == WidgetLayoutTier.EXTRA_LARGE) {
            views.setInt(R.id.widget_daily_container, "setBackgroundResource", innerPillRes)
            val dayNameIds = listOf(R.id.day_name_0, R.id.day_name_1, R.id.day_name_2, R.id.day_name_3, R.id.day_name_4)
            val dayIconIds = listOf(R.id.day_icon_0, R.id.day_icon_1, R.id.day_icon_2, R.id.day_icon_3, R.id.day_icon_4)
            val dayRainIds = listOf(R.id.day_rain_0, R.id.day_rain_1, R.id.day_rain_2, R.id.day_rain_3, R.id.day_rain_4)
            val dayCondIds = listOf(R.id.day_cond_0, R.id.day_cond_1, R.id.day_cond_2, R.id.day_cond_3, R.id.day_cond_4)
            val dayRangeIds = listOf(R.id.day_range_0, R.id.day_range_1, R.id.day_range_2, R.id.day_range_3, R.id.day_range_4)

            for (i in 0 until 5) {
                val day = bundle.daily.getOrNull(i) ?: continue
                val dayName = if (i == 0) "Today" else formatWidgetDayShort(day.dateIso)
                views.setTextViewText(dayNameIds[i], dayName)
                views.setTextColor(dayNameIds[i], primaryText)
                views.setImageViewResource(dayIconIds[i], weatherIconDrawable(day.condition, true))
                views.setTextViewText(dayRainIds[i], if (day.precipProbabilityMaxPct >= 15) "${day.precipProbabilityMaxPct}%" else "")
                views.setTextColor(dayRainIds[i], rainColor)
                views.setTextViewText(dayCondIds[i], day.condition.shortLabel)
                views.setTextColor(dayCondIds[i], secondaryText)
                val rangeStr = "${WeatherFormatter.formatTemp(day.tempMinC, singleUnit)} / ${WeatherFormatter.formatTemp(day.tempMaxC, singleUnit)}"
                views.setTextViewText(dayRangeIds[i], rangeStr)
                views.setTextColor(dayRangeIds[i], primaryText)
            }
        }

        return views
    }

    private fun weatherIconDrawable(condition: WeatherCondition, isDay: Boolean): Int = when (condition) {
        WeatherCondition.CLEAR_SKY, WeatherCondition.MAINLY_CLEAR ->
            if (isDay) R.drawable.ic_w_sunny else R.drawable.ic_w_moon
        WeatherCondition.PARTLY_CLOUDY ->
            if (isDay) R.drawable.ic_w_partly_cloudy else R.drawable.ic_w_cloudy
        WeatherCondition.OVERCAST -> R.drawable.ic_w_cloudy
        WeatherCondition.FOG -> R.drawable.ic_w_fog
        WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN, WeatherCondition.SHOWERS -> R.drawable.ic_w_rain
        WeatherCondition.FREEZING_RAIN, WeatherCondition.SNOW, WeatherCondition.HEAVY_SNOW -> R.drawable.ic_w_snow
        WeatherCondition.THUNDERSTORM -> R.drawable.ic_w_storm
    }

    private fun formatWidgetHourNoWrap(iso: String, use24Hour: Boolean): String {
        val raw = WeatherFormatter.formatIsoHourShort(iso, use24Hour)
        return raw.replace(" ", "")
    }

    private data class AlignedWidgetWeather(
        val current: com.example.weather.model.CurrentWeather,
        val liveHourly: List<com.example.weather.model.HourlyForecastPoint>
    )

    /**
     * Advances cached hourly forecast points to the city's current local hour so widgets never
     * display past hours after device sleep/Doze. If the cached snapshot is older than 55 minutes,
     * also projects the current hour's forecast temperature/condition until the live fetch finishes.
     */
    private fun alignBundleToCurrentTime(bundle: WeatherBundle): AlignedWidgetWeather {
        val hourly = bundle.hourly
        if (hourly.isEmpty()) {
            return AlignedWidgetWeather(bundle.current, emptyList())
        }
        val cityNowMillis = System.currentTimeMillis() + bundle.current.utcOffsetSeconds * 1000L
        val utcFmt = SimpleDateFormat("yyyy-MM-dd'T'HH", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val currentLocalHourKey = utcFmt.format(Date(cityNowMillis))

        val startIdx = hourly.indexOfFirst { it.timeIso.take(13) >= currentLocalHourKey }
            .let { idx -> if (idx >= 0) idx else (hourly.lastIndex).coerceAtLeast(0) }
        val liveHourly = hourly.drop(startIdx)

        val cacheAgeMs = System.currentTimeMillis() - bundle.fetchedAtMillis
        val currentPt = liveHourly.firstOrNull()
        val effectiveCurrent = if (cacheAgeMs > 55 * 60_000L && currentPt != null) {
            bundle.current.copy(
                temperatureC = currentPt.temperatureC,
                feelsLikeC = currentPt.feelsLikeC,
                weatherCode = currentPt.weatherCode,
                isDay = currentPt.isDay,
                windSpeedKmh = currentPt.windSpeedKmh,
                uvIndex = currentPt.uvIndex
            )
        } else {
            bundle.current
        }
        return AlignedWidgetWeather(effectiveCurrent, liveHourly)
    }

    private fun formatWidgetDayShort(dateIso: String): String {
        return runCatching {
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIso)
            if (d != null) SimpleDateFormat("EEE", Locale.getDefault()).format(d) else dateIso
        }.getOrDefault(dateIso)
    }
}
