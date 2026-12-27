package com.example.weather.data.repository

import com.example.weather.data.local.PreferencesStore
import com.example.weather.data.local.SavedLocationDao
import com.example.weather.data.local.SavedLocationEntity
import com.example.weather.data.local.WeatherCacheDao
import com.example.weather.data.local.WeatherCacheEntity
import com.example.weather.data.provider.NetworkClientFactory
import com.example.weather.data.provider.WeatherProvider
import com.example.weather.model.CityLocation
import com.example.weather.model.RadarTimeline
import com.example.weather.model.UserPreferences
import com.example.weather.model.WeatherBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class WeatherRepository(
    private val provider: WeatherProvider,
    private val locationDao: SavedLocationDao,
    private val cacheDao: WeatherCacheDao,
    val preferencesStore: PreferencesStore
) {
    private val bundleAdapter = NetworkClientFactory.moshi.adapter(WeatherBundle::class.java)
    @Volatile private var lastRadarTimeline: RadarTimeline? = null

    private fun withPreservedTimezone(location: CityLocation, bundle: WeatherBundle): CityLocation {
        val locTz = location.timezone
        if (locTz.isNotBlank() && !locTz.equals("auto", ignoreCase = true)) return location
        val resolved = bundle.current.timezone.takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) }
            ?: bundle.location.timezone.takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) }
            ?: locTz
        return location.copy(timezone = resolved)
    }

    val savedLocations: Flow<List<CityLocation>> = locationDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val preferences: Flow<UserPreferences> = preferencesStore.preferencesFlow

    suspend fun ensureDefaultLocationsSeeded() = withContext(Dispatchers.IO) {
        if (locationDao.count() == 0) {
            val defaults = listOf(
                CityLocation(
                    id = "seed_sf",
                    name = "San Francisco",
                    admin1 = "California",
                    country = "United States",
                    latitude = 37.7749,
                    longitude = -122.4194,
                    timezone = "America/Los_Angeles",
                    isCurrentLocation = false,
                    sortOrder = 0
                ),
                CityLocation(
                    id = "seed_nyc",
                    name = "New York",
                    admin1 = "New York",
                    country = "United States",
                    latitude = 40.7128,
                    longitude = -74.0060,
                    timezone = "America/New_York",
                    isCurrentLocation = false,
                    sortOrder = 1
                ),
                CityLocation(
                    id = "seed_london",
                    name = "London",
                    admin1 = "England",
                    country = "United Kingdom",
                    latitude = 51.5072,
                    longitude = -0.1276,
                    timezone = "Europe/London",
                    isCurrentLocation = false,
                    sortOrder = 2
                ),
                CityLocation(
                    id = "seed_tokyo",
                    name = "Tokyo",
                    admin1 = "Tokyo",
                    country = "Japan",
                    latitude = 35.6762,
                    longitude = 139.6503,
                    timezone = "Asia/Tokyo",
                    isCurrentLocation = false,
                    sortOrder = 3
                )
            )
            locationDao.upsertAll(defaults.map { SavedLocationEntity.fromDomain(it) })
        }
    }

    suspend fun upsertLocation(location: CityLocation) = withContext(Dispatchers.IO) {
        locationDao.upsert(SavedLocationEntity.fromDomain(location))
    }

    suspend fun removeLocation(locationId: String) = withContext(Dispatchers.IO) {
        locationDao.deleteById(locationId)
        cacheDao.deleteCache(locationId)
    }

    suspend fun getSavedLocationsOnce(): List<CityLocation> = withContext(Dispatchers.IO) {
        locationDao.getAllOnce().map { it.toDomain() }
    }

    suspend fun searchCities(query: String): Result<List<CityLocation>> = withContext(Dispatchers.IO) {
        runCatching { provider.searchCities(query) }
    }

    suspend fun getCachedWeatherOnce(location: CityLocation): WeatherBundle? = withContext(Dispatchers.IO) {
        val cachedEntity = cacheDao.getCache(location.id) ?: return@withContext null
        runCatching { bundleAdapter.fromJson(cachedEntity.payloadJson) }
            .getOrNull()
            ?.let { it.copy(location = withPreservedTimezone(location, it), isFromCache = true) }
    }

    suspend fun getWeather(
        location: CityLocation,
        forceRefresh: Boolean = false,
        maxCacheAgeMinutes: Int = 10
    ): Result<WeatherBundle> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cachedEntity = cacheDao.getCache(location.id)
        val cachedBundle = cachedEntity?.let { entity ->
            runCatching { bundleAdapter.fromJson(entity.payloadJson) }.getOrNull()
        }

        val maxAgeMs = maxCacheAgeMinutes.coerceAtLeast(1) * 60_000L
        if (!forceRefresh && cachedBundle != null && (now - cachedBundle.fetchedAtMillis) < maxAgeMs) {
            return@withContext Result.success(
                cachedBundle.copy(location = withPreservedTimezone(location, cachedBundle), isFromCache = true)
            )
        }

        val liveResult = runCatching { provider.fetchWeather(location) }
        liveResult.fold(
            onSuccess = { fresh ->
                runCatching {
                    val json = bundleAdapter.toJson(fresh)
                    cacheDao.saveCache(WeatherCacheEntity(location.id, json, fresh.fetchedAtMillis))
                }
                Result.success(fresh)
            },
            onFailure = { err ->
                if (cachedBundle != null) {
                    Result.success(
                        cachedBundle.copy(location = withPreservedTimezone(location, cachedBundle), isFromCache = true)
                    )
                } else {
                    Result.failure(err)
                }
            }
        )
    }

    suspend fun fetchRadarTimeline(): Result<RadarTimeline> = withContext(Dispatchers.IO) {
        runCatching {
            val fresh = provider.fetchRadarTimeline().copy(
                fetchedAtMillis = System.currentTimeMillis(),
                isFromCache = false
            )
            lastRadarTimeline = fresh
            fresh
        }.recoverCatching { err ->
            val cached = lastRadarTimeline
            if (cached != null) cached.copy(isFromCache = true) else throw err
        }
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        cacheDao.clearAll()
    }
}
