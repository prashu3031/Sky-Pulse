package com.example.weather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.weather.astronomy.HorizonVisibilityStatus
import com.example.weather.astronomy.LunarAstronomyEngine
import com.example.weather.astronomy.LunarSphereRenderer
import com.example.weather.data.local.PreferencesStore
import com.example.weather.data.local.WeatherDatabase
import com.example.weather.data.provider.NetworkClientFactory
import com.example.weather.data.repository.WeatherRepository
import com.example.weather.model.AppThemeMode
import com.example.weather.model.SkyMood
import com.example.weather.model.UserPreferences
import com.example.weather.model.WidgetAppearanceMode
import com.example.weather.model.WidgetInstanceConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale

enum class MoonWidgetSize(val equivalentTier: WidgetLayoutTier, val layoutRes: Int, val moonBitmapPx: Int) {
    SMALL(WidgetLayoutTier.SMALL, R.layout.widget_moon_small, 128),
    MEDIUM(WidgetLayoutTier.MEDIUM, R.layout.widget_moon_medium, 148),
    LARGE(WidgetLayoutTier.LARGE, R.layout.widget_moon_large, 168)
}

abstract class BaseMoonWidgetProvider(
    private val moonSize: MoonWidgetSize
) : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                appWidgetIds.forEach { id ->
                    runCatching {
                        MoonWidgetRenderer.updateMoonWidget(
                            context = appContext,
                            appWidgetManager = appWidgetManager,
                            appWidgetId = id,
                            size = moonSize
                        )
                    }
                }
                val interval = runCatching {
                    PreferencesStore(appContext).getPreferencesOnce().widgetPreferences.refreshIntervalMinutes
                }.getOrDefault(15)
                WeatherWidgetSyncManager.schedulePeriodicRefresh(appContext, interval, replaceExisting = false)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                MoonWidgetRenderer.updateMoonWidget(
                    context = appContext,
                    appWidgetManager = appWidgetManager,
                    appWidgetId = appWidgetId,
                    size = moonSize
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val store = PreferencesStore(appContext)
                appWidgetIds.forEach { store.removeWidgetInstanceConfig(it) }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class SmallMoonWidgetProvider : BaseMoonWidgetProvider(MoonWidgetSize.SMALL)
class MediumMoonWidgetProvider : BaseMoonWidgetProvider(MoonWidgetSize.MEDIUM)
class LargeMoonWidgetProvider : BaseMoonWidgetProvider(MoonWidgetSize.LARGE)

/**
 * Renders native Android Small (2×2), Medium (4×2), and Large (4×3) Moon home-screen widgets
 * using the pure-Kotlin Meeus ephemeris and photorealistic 3D Moon sphere bitmap renderer.
 * Supports per-widget location, Light/Dark/Liquid Glass theme, and One UI widget shapes.
 */
object MoonWidgetRenderer {

    suspend fun updateMoonWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        size: MoonWidgetSize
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

        val location = WeatherWidgetRenderer.resolveWidgetLocation(
            instanceCfg = instanceCfg,
            prefs = prefs,
            activeLocationId = activeLocId,
            savedLocations = savedCities
        ) ?: return

        val cachedBundle = runCatching { repo.getCachedWeatherOnce(location) }.getOrNull()
        val snapshot = LunarAstronomyEngine.computeCompleteSnapshot(
            location = location,
            epochMillis = System.currentTimeMillis(),
            weatherBundle = cachedBundle,
            use24HourTime = prefs.use24HourTime
        )

        val bgTheme = resolveMoonBackgroundTheme(context, instanceCfg, prefs)
        val shape = instanceCfg.shapeOverride ?: prefs.widgetPreferences.shapeStyle
        val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)

        val bgBitmap = WidgetShapeRenderer.renderBackgroundBitmap(
            shape = shape,
            theme = bgTheme,
            mood = SkyMood.CLEAR_NIGHT,
            tier = size.equivalentTier,
            widgetWidthDp = minW,
            widgetHeightDp = minH,
            temperatureC = cachedBundle?.current?.temperatureC
        )

        val moonBitmap = LunarSphereRenderer.renderMoonBitmap(
            phaseAngleDeg = snapshot.instant.phaseAngleDeg,
            sizePx = size.moonBitmapPx,
            latitudeDeg = location.latitude,
            earthshineStrength = if (bgTheme == WidgetShapeRenderer.BackgroundTheme.LIGHT) 0.12f else 0.055f,
            context = context
        )

        val isLight = bgTheme == WidgetShapeRenderer.BackgroundTheme.LIGHT
        val primaryColor = if (isLight) Color.parseColor("#0F172A") else Color.WHITE
        val secondaryColor = if (isLight) Color.parseColor("#334155") else Color.parseColor("#CFE2FA")
        val accentColor = if (isLight) Color.parseColor("#B45309") else Color.parseColor("#FDE68A")

        val views = RemoteViews(context.packageName, size.layoutRes)
        views.setImageViewBitmap(R.id.widget_bg_image, bgBitmap)
        WidgetShapeRenderer.applySafeContentPadding(context, views, shape, size.equivalentTier)
        views.setImageViewBitmap(R.id.widget_moon_image, moonBitmap)

        val tz = snapshot.timeZone
        val inst = snapshot.instant
        val day = snapshot.dayEvents

        val riseStr = when {
            day.moonriseMillis != null -> LunarAstronomyEngine.formatTime(day.moonriseMillis, tz, prefs.use24HourTime)
            day.horizonStatus == HorizonVisibilityStatus.ALWAYS_ABOVE -> "All Day"
            day.horizonStatus == HorizonVisibilityStatus.ALWAYS_BELOW -> "Below"
            else -> "None"
        }
        val setStr = when {
            day.moonsetMillis != null -> LunarAstronomyEngine.formatTime(day.moonsetMillis, tz, prefs.use24HourTime)
            day.horizonStatus == HorizonVisibilityStatus.ALWAYS_ABOVE -> "All Day"
            day.horizonStatus == HorizonVisibilityStatus.ALWAYS_BELOW -> "Below"
            else -> "None"
        }

        views.setTextViewText(R.id.widget_moon_city, location.name)
        views.setTextColor(R.id.widget_moon_city, secondaryColor)

        views.setTextViewText(R.id.widget_moon_phase, inst.phaseType.label)
        views.setTextColor(R.id.widget_moon_phase, primaryColor)

        when (size) {
            MoonWidgetSize.SMALL -> {
                views.setTextViewText(R.id.widget_moon_illumination, "${inst.illuminationPct}% Illuminated")
                views.setTextColor(R.id.widget_moon_illumination, secondaryColor)
            }
            MoonWidgetSize.MEDIUM -> {
                val ageTxt = String.format(Locale.US, "%.1fd", inst.lunarAgeDays)
                views.setTextViewText(R.id.widget_moon_illumination, "${inst.illuminationPct}% Illuminated • Age $ageTxt")
                views.setTextColor(R.id.widget_moon_illumination, secondaryColor)

                views.setTextViewText(R.id.widget_moon_rise_set, "Rise $riseStr • Set $setStr")
                views.setTextColor(R.id.widget_moon_rise_set, primaryColor)

                val fullCountdown = LunarAstronomyEngine.formatDaysCountdown(snapshot.nextFullMoon.daysFromNow)
                views.setTextViewText(R.id.widget_moon_next_full, "Next Full Moon: $fullCountdown")
                views.setTextColor(R.id.widget_moon_next_full, accentColor)
            }
            MoonWidgetSize.LARGE -> {
                val ageTxt = String.format(Locale.US, "%.1fd", inst.lunarAgeDays)
                views.setTextViewText(R.id.widget_moon_illumination, "${inst.illuminationPct}% Illuminated • Age $ageTxt")
                views.setTextColor(R.id.widget_moon_illumination, secondaryColor)

                views.setTextViewText(R.id.widget_moon_rise_set, "Rise $riseStr • Set $setStr")
                views.setTextColor(R.id.widget_moon_rise_set, primaryColor)

                val fullDate = LunarAstronomyEngine.formatDateShort(snapshot.nextFullMoon.epochMillis, tz)
                val fullDays = LunarAstronomyEngine.formatDaysCountdown(snapshot.nextFullMoon.daysFromNow)
                val fullSuffix = if (snapshot.nextFullMoon.isSupermoon) " (Super)" else ""
                views.setTextViewText(R.id.widget_moon_next_full, "$fullDate • $fullDays$fullSuffix")
                views.setTextColor(R.id.widget_moon_next_full, accentColor)
                views.setTextColor(R.id.widget_moon_full_label, secondaryColor)

                val newDate = LunarAstronomyEngine.formatDateShort(snapshot.nextNewMoon.epochMillis, tz)
                val newDays = LunarAstronomyEngine.formatDaysCountdown(snapshot.nextNewMoon.daysFromNow)
                views.setTextViewText(R.id.widget_moon_next_new, "$newDate • $newDays")
                views.setTextColor(R.id.widget_moon_next_new, primaryColor)
                views.setTextColor(R.id.widget_moon_new_label, secondaryColor)

                val firstQ = LunarAstronomyEngine.formatDateShort(snapshot.nextFirstQuarter.epochMillis, tz)
                val lastQ = LunarAstronomyEngine.formatDateShort(snapshot.nextLastQuarter.epochMillis, tz)
                views.setTextViewText(R.id.widget_moon_events_line1, "1st Qtr: $firstQ  •  Last Qtr: $lastQ")
                views.setTextColor(R.id.widget_moon_events_line1, secondaryColor)

                val nextEclipse = snapshot.upcomingEclipses.firstOrNull()
                val event2 = if (nextEclipse != null) {
                    val eclDate = LunarAstronomyEngine.formatDateShort(nextEclipse.peakEpochMillis, tz)
                    "${nextEclipse.type.label}: $eclDate"
                } else {
                    "Visibility: ${snapshot.visibilityForecast.rating.label}"
                }
                views.setTextViewText(R.id.widget_moon_events_line2, event2)
                views.setTextColor(R.id.widget_moon_events_line2, secondaryColor)
            }
        }

        // Tapping a Moon widget opens SkyPulse directly on the detailed Moon & Astronomy screen for that city
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("extra_location_id", location.id)
            putExtra("extra_open_moon", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            20_000 + appWidgetId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    private fun resolveMoonBackgroundTheme(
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
}
