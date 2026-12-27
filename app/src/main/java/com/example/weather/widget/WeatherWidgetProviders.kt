package com.example.weather.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.weather.data.local.PreferencesStore
import com.example.weather.data.local.WeatherDatabase
import com.example.weather.data.provider.NetworkClientFactory
import com.example.weather.data.repository.WeatherRepository
import com.example.weather.model.CityLocation
import com.example.weather.model.WeatherBundle
import com.example.weather.ui.screens.NativeWidgetSizeOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

data class WidgetSyncResult(
    val updatedCount: Int,
    val hadNetworkFailure: Boolean
)

abstract class BaseSkyPulseWidgetProvider(
    private val tier: WidgetLayoutTier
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
                // 1. Paint cached weather immediately (<100ms) so BroadcastReceiver never times out
                appWidgetIds.forEach { id ->
                    runCatching {
                        WeatherWidgetRenderer.updateWidget(
                            context = appContext,
                            appWidgetManager = appWidgetManager,
                            appWidgetId = id,
                            defaultTier = tier,
                            forceNetwork = false,
                            cacheOnly = true
                        )
                    }
                }
                // 2. Keep periodic schedule alive (never reset an existing timer) and trigger reliable background fetch
                val interval = runCatching {
                    PreferencesStore(appContext).getPreferencesOnce().widgetPreferences.refreshIntervalMinutes
                }.getOrDefault(15)
                WeatherWidgetSyncManager.schedulePeriodicRefresh(appContext, interval, replaceExisting = false)
                WeatherWidgetSyncManager.enqueueImmediateRefresh(appContext)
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
                WeatherWidgetRenderer.updateWidget(
                    context = appContext,
                    appWidgetManager = appWidgetManager,
                    appWidgetId = appWidgetId,
                    defaultTier = tier,
                    forceNetwork = false,
                    cacheOnly = true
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

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val interval = runCatching {
                    PreferencesStore(appContext).getPreferencesOnce().widgetPreferences.refreshIntervalMinutes
                }.getOrDefault(15)
                WeatherWidgetSyncManager.schedulePeriodicRefresh(appContext, interval, replaceExisting = false)
                WeatherWidgetSyncManager.enqueueImmediateRefresh(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class CompactWeatherWidgetProvider : BaseSkyPulseWidgetProvider(WidgetLayoutTier.COMPACT)
class SmallWeatherWidgetProvider : BaseSkyPulseWidgetProvider(WidgetLayoutTier.SMALL)
class MediumWeatherWidgetProvider : BaseSkyPulseWidgetProvider(WidgetLayoutTier.MEDIUM)
class DualSmallWeatherWidgetProvider : BaseSkyPulseWidgetProvider(WidgetLayoutTier.DUAL_SMALL)
class DualMediumWeatherWidgetProvider : BaseSkyPulseWidgetProvider(WidgetLayoutTier.DUAL_MEDIUM)
class LargeWeatherWidgetProvider : BaseSkyPulseWidgetProvider(WidgetLayoutTier.LARGE)
class ExtraLargeWeatherWidgetProvider : BaseSkyPulseWidgetProvider(WidgetLayoutTier.EXTRA_LARGE)

class WeatherWidgetRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val sync = WeatherWidgetSyncManager.syncAllWidgetsNow(
                context = applicationContext,
                forceNetwork = true,
                cacheOnly = false
            )
            if (sync.hadNetworkFailure && runAttemptCount < 3) {
                Result.retry()
            } else {
                Result.success()
            }
        }.getOrElse {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}

object WeatherWidgetSyncManager {
    private const val UNIQUE_PERIODIC_WORK_NAME = "skypulse_widget_periodic_refresh"
    private const val UNIQUE_IMMEDIATE_WORK_NAME = "skypulse_widget_immediate_refresh"

    private val providerEntries: List<Pair<Class<out BaseSkyPulseWidgetProvider>, WidgetLayoutTier>> = listOf(
        CompactWeatherWidgetProvider::class.java to WidgetLayoutTier.COMPACT,
        SmallWeatherWidgetProvider::class.java to WidgetLayoutTier.SMALL,
        MediumWeatherWidgetProvider::class.java to WidgetLayoutTier.MEDIUM,
        DualSmallWeatherWidgetProvider::class.java to WidgetLayoutTier.DUAL_SMALL,
        DualMediumWeatherWidgetProvider::class.java to WidgetLayoutTier.DUAL_MEDIUM,
        LargeWeatherWidgetProvider::class.java to WidgetLayoutTier.LARGE,
        ExtraLargeWeatherWidgetProvider::class.java to WidgetLayoutTier.EXTRA_LARGE
    )

    private val moonProviderEntries: List<Pair<Class<out BaseMoonWidgetProvider>, MoonWidgetSize>> = listOf(
        SmallMoonWidgetProvider::class.java to MoonWidgetSize.SMALL,
        MediumMoonWidgetProvider::class.java to MoonWidgetSize.MEDIUM,
        LargeMoonWidgetProvider::class.java to MoonWidgetSize.LARGE
    )

    fun hasAnyPlacedWidgets(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val hasWeather = providerEntries.any { (clazz, _) ->
            manager.getAppWidgetIds(ComponentName(context, clazz)).isNotEmpty()
        }
        if (hasWeather) return true
        return moonProviderEntries.any { (clazz, _) ->
            manager.getAppWidgetIds(ComponentName(context, clazz)).isNotEmpty()
        }
    }

    fun schedulePeriodicRefresh(
        context: Context,
        intervalMinutes: Int,
        replaceExisting: Boolean = false
    ) {
        val safeMinutes = intervalMinutes.coerceAtLeast(15).toLong()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<WeatherWidgetRefreshWorker>(safeMinutes, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        val policy = if (replaceExisting) {
            ExistingPeriodicWorkPolicy.UPDATE
        } else {
            ExistingPeriodicWorkPolicy.KEEP
        }
        runCatching {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK_NAME,
                policy,
                request
            )
        }
    }

    /**
     * Enqueues a reliable, network-aware expedited WorkManager job to fetch live weather
     * and refresh all placed home-screen widgets outside the short BroadcastReceiver timeout.
     */
    fun enqueueImmediateRefresh(context: Context) {
        if (!hasAnyPlacedWidgets(context)) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<WeatherWidgetRefreshWorker>()
            .setConstraints(constraints)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    suspend fun syncAllWidgetsNow(
        context: Context,
        forceNetwork: Boolean = false,
        cacheOnly: Boolean = false
    ): WidgetSyncResult {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)

        val activeTargets = mutableListOf<Pair<Int, WidgetLayoutTier>>()
        providerEntries.forEach { (clazz, tier) ->
            val ids = manager.getAppWidgetIds(ComponentName(appContext, clazz))
            ids.forEach { id -> activeTargets += id to tier }
        }
        val activeMoonTargets = mutableListOf<Pair<Int, MoonWidgetSize>>()
        moonProviderEntries.forEach { (clazz, moonSize) ->
            val ids = manager.getAppWidgetIds(ComponentName(appContext, clazz))
            ids.forEach { id -> activeMoonTargets += id to moonSize }
        }
        if (activeTargets.isEmpty() && activeMoonTargets.isEmpty()) {
            return WidgetSyncResult(updatedCount = 0, hadNetworkFailure = false)
        }

        val db = WeatherDatabase.getInstance(appContext)
        val prefsStore = PreferencesStore(appContext)
        val repo = WeatherRepository(
            provider = NetworkClientFactory.createOpenMeteoProvider(),
            locationDao = db.savedLocationDao(),
            cacheDao = db.weatherCacheDao(),
            preferencesStore = prefsStore
        )
        repo.ensureDefaultLocationsSeeded()

        val prefs = prefsStore.getPreferencesOnce()
        val savedCities = repo.getSavedLocationsOnce()
        val activeLocId = prefsStore.getActiveLocationIdOnce()

        // Deduplicate network/cache lookups per unique city across all placed widgets
        val locationByWidgetId = mutableMapOf<Int, CityLocation>()
        val uniqueLocations = linkedMapOf<String, CityLocation>()
        activeTargets.forEach { (id, _) ->
            val instCfg = prefsStore.getWidgetInstanceConfig(id)
            val loc = WeatherWidgetRenderer.resolveWidgetLocation(
                instanceCfg = instCfg,
                prefs = prefs,
                activeLocationId = activeLocId,
                savedLocations = savedCities
            )
            if (loc != null) {
                locationByWidgetId[id] = loc
                uniqueLocations[loc.id] = loc
            }
        }

        val bundleByLocationId = mutableMapOf<String, WeatherBundle?>()
        var hadNetworkFailure = false
        uniqueLocations.forEach { (locId, city) ->
            if (cacheOnly) {
                bundleByLocationId[locId] = repo.getCachedWeatherOnce(city)
            } else {
                val res = repo.getWeather(
                    location = city,
                    forceRefresh = forceNetwork,
                    maxCacheAgeMinutes = prefs.widgetPreferences.refreshIntervalMinutes
                )
                val fetched = res.getOrNull()
                if (forceNetwork && (fetched == null || fetched.isFromCache)) {
                    hadNetworkFailure = true
                }
                bundleByLocationId[locId] = fetched
            }
        }

        var totalUpdated = 0
        activeTargets.forEach { (id, tier) ->
            val loc = locationByWidgetId[id] ?: return@forEach
            val bundle = bundleByLocationId[loc.id]
            runCatching {
                WeatherWidgetRenderer.updateWidget(
                    context = appContext,
                    appWidgetManager = manager,
                    appWidgetId = id,
                    defaultTier = tier,
                    forceNetwork = false,
                    cacheOnly = true,
                    preloadedBundle = bundle
                )
                totalUpdated++
            }
        }
        activeMoonTargets.forEach { (id, moonSize) ->
            runCatching {
                MoonWidgetRenderer.updateMoonWidget(
                    context = appContext,
                    appWidgetManager = manager,
                    appWidgetId = id,
                    size = moonSize
                )
                totalUpdated++
            }
        }
        return WidgetSyncResult(updatedCount = totalUpdated, hadNetworkFailure = hadNetworkFailure)
    }

    fun requestPinWidget(context: Context, size: NativeWidgetSizeOption): String {
        val manager = AppWidgetManager.getInstance(context)
        val targetClass = when (size) {
            NativeWidgetSizeOption.COMPACT -> CompactWeatherWidgetProvider::class.java
            NativeWidgetSizeOption.SMALL -> SmallWeatherWidgetProvider::class.java
            NativeWidgetSizeOption.MEDIUM -> MediumWeatherWidgetProvider::class.java
            NativeWidgetSizeOption.DUAL_SMALL -> DualSmallWeatherWidgetProvider::class.java
            NativeWidgetSizeOption.DUAL_MEDIUM -> DualMediumWeatherWidgetProvider::class.java
            NativeWidgetSizeOption.LARGE -> LargeWeatherWidgetProvider::class.java
            NativeWidgetSizeOption.EXTRA_LARGE -> ExtraLargeWeatherWidgetProvider::class.java
            NativeWidgetSizeOption.MOON_SMALL -> SmallMoonWidgetProvider::class.java
            NativeWidgetSizeOption.MOON_MEDIUM -> MediumMoonWidgetProvider::class.java
            NativeWidgetSizeOption.MOON_LARGE -> LargeMoonWidgetProvider::class.java
        }
        val provider = ComponentName(context, targetClass)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported) {
            val requested = manager.requestPinAppWidget(provider, null, null)
            if (requested) "Pin prompt opened for SkyPulse ${size.label} (${size.dimensions}) widget."
            else "Long-press your home screen -> Widgets -> SkyPulse to place the ${size.label} widget."
        } else {
            "Long-press your Android home screen -> Widgets -> SkyPulse to add the ${size.label} (${size.dimensions}) widget."
        }
    }

    fun detectMoonSizeForWidgetId(context: Context, appWidgetId: Int): MoonWidgetSize? {
        val manager = AppWidgetManager.getInstance(context)
        val info = manager.getAppWidgetInfo(appWidgetId) ?: return null
        val className = info.provider.className
        return when {
            className.endsWith("SmallMoonWidgetProvider") -> MoonWidgetSize.SMALL
            className.endsWith("MediumMoonWidgetProvider") -> MoonWidgetSize.MEDIUM
            className.endsWith("LargeMoonWidgetProvider") -> MoonWidgetSize.LARGE
            else -> null
        }
    }

    fun detectTierForWidgetId(context: Context, appWidgetId: Int): WidgetLayoutTier {
        val manager = AppWidgetManager.getInstance(context)
        val info = manager.getAppWidgetInfo(appWidgetId) ?: return WidgetLayoutTier.MEDIUM
        val className = info.provider.className
        return when {
            className.endsWith("CompactWeatherWidgetProvider") -> WidgetLayoutTier.COMPACT
            className.endsWith("DualSmallWeatherWidgetProvider") -> WidgetLayoutTier.DUAL_SMALL
            className.endsWith("DualMediumWeatherWidgetProvider") -> WidgetLayoutTier.DUAL_MEDIUM
            className.endsWith("SmallWeatherWidgetProvider") -> WidgetLayoutTier.SMALL
            className.endsWith("LargeWeatherWidgetProvider") -> WidgetLayoutTier.LARGE
            className.endsWith("ExtraLargeWeatherWidgetProvider") -> WidgetLayoutTier.EXTRA_LARGE
            else -> WidgetLayoutTier.MEDIUM
        }
    }
}
