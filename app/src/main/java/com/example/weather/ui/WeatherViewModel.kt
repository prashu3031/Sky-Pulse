package com.example.weather.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.weather.astronomy.CompleteMoonSnapshot
import com.example.weather.astronomy.LunarAstronomyEngine
import com.example.weather.data.local.PreferencesStore
import com.example.weather.data.local.WeatherDatabase
import com.example.weather.data.provider.InsightEngine
import com.example.weather.data.provider.NetworkClientFactory
import com.example.weather.data.repository.LocationHelper
import com.example.weather.data.repository.WeatherNotificationHelper
import com.example.weather.data.repository.WeatherRepository
import com.example.weather.model.AlertCategory
import com.example.weather.model.AppThemeMode
import com.example.weather.model.CityLocation
import com.example.weather.model.NotificationPreferences
import com.example.weather.model.RadarLayer
import com.example.weather.model.RadarTimeline
import com.example.weather.model.SkyMood
import com.example.weather.model.TempUnit
import com.example.weather.model.UserPreferences
import com.example.weather.model.WeatherAlert
import com.example.weather.model.WeatherBundle
import com.example.weather.model.WeatherCondition
import com.example.weather.model.WeatherFormatter
import com.example.weather.model.WidgetPreferences
import com.example.weather.model.WindUnit
import com.example.weather.ui.screens.NativeWidgetSizeOption
import com.example.weather.widget.WeatherWidgetSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class WeatherUiState(
    val savedLocations: List<CityLocation> = emptyList(),
    val selectedLocationId: String? = null,
    val weatherByLocationId: Map<String, WeatherBundle> = emptyMap(),
    val moonSnapshotByLocationId: Map<String, CompleteMoonSnapshot> = emptyMap(),
    val astronomyReferenceEpochMillis: Long = System.currentTimeMillis(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val refreshWarningBanner: String? = null,
    val preferences: UserPreferences = UserPreferences(),
    val radarTimeline: RadarTimeline? = null,
    val isRadarLoading: Boolean = false,
    val radarError: String? = null,
    val selectedRadarLayer: RadarLayer = RadarLayer.PRECIPITATION,
    val radarFrameIndex: Int = 0,
    val isRadarPlaying: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<CityLocation> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val isDetectingLocation: Boolean = false,
    val locationBannerMessage: String? = null,
    val notificationStatusMessage: String? = null,
    val widgetSyncStatus: String? = null
) {
    val activeLocation: CityLocation?
        get() = savedLocations.firstOrNull { it.id == selectedLocationId }
            ?: savedLocations.firstOrNull()

    val activeWeather: WeatherBundle?
        get() = activeLocation?.let { weatherByLocationId[it.id] }

    val activeMoonSnapshot: CompleteMoonSnapshot?
        get() = activeLocation?.let { moonSnapshotByLocationId[it.id] }

    val activeSkyMood: SkyMood
        get() = activeWeather?.current?.let { WeatherFormatter.determineSkyMood(it) }
            ?: SkyMood.SUNNY
}

class WeatherViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val db = WeatherDatabase.getInstance(application)
    private val prefsStore = PreferencesStore(application)
    private val provider = NetworkClientFactory.createOpenMeteoProvider()
    private val repository = WeatherRepository(
        provider = provider,
        locationDao = db.savedLocationDao(),
        cacheDao = db.weatherCacheDao(),
        preferencesStore = prefsStore
    )
    private val locationHelper = LocationHelper(application)
    private val notificationHelper = WeatherNotificationHelper(application)

    private val _uiState = MutableStateFlow(WeatherUiState())
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var radarPlayJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var lastScheduledWidgetInterval: Int? = null
    private var lastResumeWidgetRefreshMillis: Long = 0L
    private val inFlightLocationIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private fun buildLocalizedAlerts(bundle: WeatherBundle, prefs: UserPreferences): List<WeatherAlert> {
        return bundle.alerts.map { alert ->
            if (alert.isOfficialAlert) {
                alert
            } else {
                when (alert.category) {
                    AlertCategory.WIND -> {
                        val next24Max = bundle.hourly.take(24).maxOfOrNull { it.windSpeedKmh } ?: bundle.current.windGustsKmh
                        val peak = maxOf(next24Max, bundle.current.windGustsKmh)
                        alert.copy(headline = "Strong wind gusts up to ${WeatherFormatter.formatWind(peak, prefs.windUnit)}")
                    }
                    AlertCategory.HEAT -> {
                        val maxTemp = bundle.daily.firstOrNull()?.tempMaxC ?: bundle.current.temperatureC
                        alert.copy(headline = "Peak temperature reaching ${WeatherFormatter.formatTemp(maxTemp, prefs.tempUnit, true)} today")
                    }
                    AlertCategory.THUNDERSTORM -> {
                        val stormHour = bundle.hourly.take(24).firstOrNull { it.condition == WeatherCondition.THUNDERSTORM }
                        if (stormHour != null) {
                            alert.copy(headline = "Thunderstorm activity forecast around ${WeatherFormatter.formatIsoHourShort(stormHour.timeIso, prefs.use24HourTime)}")
                        } else {
                            alert
                        }
                    }
                    else -> alert
                }
            }
        }
    }

    private fun enrichBundleForPrefs(bundle: WeatherBundle, prefs: UserPreferences): WeatherBundle {
        return bundle.copy(
            alerts = buildLocalizedAlerts(bundle, prefs),
            insights = InsightEngine.generateInsights(
                current = bundle.current,
                hourly = bundle.hourly,
                daily = bundle.daily,
                airQuality = bundle.airQuality,
                tempUnit = prefs.tempUnit,
                windUnit = prefs.windUnit,
                use24Hour = prefs.use24HourTime
            )
        )
    }

    private fun computeMoonSnapshotForLocation(
        location: CityLocation,
        bundle: WeatherBundle?,
        epochMillis: Long,
        use24Hour: Boolean
    ): CompleteMoonSnapshot {
        val effectiveLocation = bundle?.location ?: location
        return LunarAstronomyEngine.computeCompleteSnapshot(
            location = effectiveLocation,
            epochMillis = epochMillis,
            weatherBundle = bundle,
            use24HourTime = use24Hour
        )
    }

    init {
        viewModelScope.launch {
            repository.preferences.collectLatest { prefs ->
                val snapshotBefore = _uiState.value
                val refEpoch = snapshotBefore.astronomyReferenceEpochMillis
                val (updatedMap, updatedMoonMap) = withContext(Dispatchers.Default) {
                    val map = snapshotBefore.weatherByLocationId.mapValues { (_, bundle) ->
                        enrichBundleForPrefs(bundle, prefs)
                    }
                    val moonMap = snapshotBefore.savedLocations.associate { loc ->
                        loc.id to computeMoonSnapshotForLocation(
                            location = loc,
                            bundle = map[loc.id],
                            epochMillis = refEpoch,
                            use24Hour = prefs.use24HourTime
                        )
                    }
                    map to moonMap
                }
                _uiState.update { state ->
                    state.copy(
                        preferences = prefs,
                        weatherByLocationId = if (state.weatherByLocationId.keys == updatedMap.keys) {
                            updatedMap
                        } else {
                            updatedMap + state.weatherByLocationId.mapValues { (_, b) -> enrichBundleForPrefs(b, prefs) }
                        },
                        moonSnapshotByLocationId = state.moonSnapshotByLocationId + updatedMoonMap
                    )
                }
                restartAutoRefreshLoop(prefs.refreshIntervalMinutes)
                val targetWidgetInterval = prefs.widgetPreferences.refreshIntervalMinutes
                if (lastScheduledWidgetInterval == null) {
                    lastScheduledWidgetInterval = targetWidgetInterval
                    WeatherWidgetSyncManager.schedulePeriodicRefresh(
                        context = appContext,
                        intervalMinutes = targetWidgetInterval,
                        replaceExisting = false
                    )
                } else if (lastScheduledWidgetInterval != targetWidgetInterval) {
                    lastScheduledWidgetInterval = targetWidgetInterval
                    WeatherWidgetSyncManager.schedulePeriodicRefresh(
                        context = appContext,
                        intervalMinutes = targetWidgetInterval,
                        replaceExisting = true
                    )
                }
            }
        }

        viewModelScope.launch {
            repository.ensureDefaultLocationsSeeded()
            var isFirstEmission = true
            repository.savedLocations.collectLatest { locations ->
                val currentSelected = _uiState.value.selectedLocationId
                val defaultPrefId = _uiState.value.preferences.defaultLocationId
                val resolvedId = when {
                    currentSelected != null && locations.any { it.id == currentSelected } -> currentSelected
                    defaultPrefId != null && locations.any { it.id == defaultPrefId } -> defaultPrefId
                    else -> locations.firstOrNull()?.id
                }
                _uiState.update { state ->
                    state.copy(
                        savedLocations = locations,
                        selectedLocationId = resolvedId
                    )
                }
                val active = locations.firstOrNull { it.id == resolvedId }
                if (active != null && _uiState.value.weatherByLocationId[active.id] == null) {
                    // Paint active city from Room cache immediately so cold start never stalls on network
                    val cached = repository.getCachedWeatherOnce(active)
                    if (cached != null) {
                        val prefsNow = _uiState.value.preferences
                        val refEpoch = _uiState.value.astronomyReferenceEpochMillis
                        val (enrichedCached, moonCached) = withContext(Dispatchers.Default) {
                            val e = enrichBundleForPrefs(cached, prefsNow)
                            e to computeMoonSnapshotForLocation(active, e, refEpoch, prefsNow.use24HourTime)
                        }
                        _uiState.update { state ->
                            if (state.weatherByLocationId[active.id] == null) {
                                state.copy(
                                    weatherByLocationId = state.weatherByLocationId + (active.id to enrichedCached),
                                    moonSnapshotByLocationId = state.moonSnapshotByLocationId + (active.id to moonCached),
                                    isLoading = false
                                )
                            } else {
                                state
                            }
                        }
                    }
                    loadWeatherForLocation(active, forceRefresh = false)
                }

                // Compute astronomy snapshots off the main thread without blocking initial paint
                launch {
                    val stateSnap = _uiState.value
                    val refEpoch = stateSnap.astronomyReferenceEpochMillis
                    val use24 = stateSnap.preferences.use24HourTime
                    val missing = locations.filter { stateSnap.moonSnapshotByLocationId[it.id] == null }
                    if (missing.isNotEmpty()) {
                        val computed = withContext(Dispatchers.Default) {
                            missing.associate { loc ->
                                loc.id to computeMoonSnapshotForLocation(
                                    location = loc,
                                    bundle = stateSnap.weatherByLocationId[loc.id],
                                    epochMillis = refEpoch,
                                    use24Hour = use24
                                )
                            }
                        }
                        _uiState.update { it.copy(moonSnapshotByLocationId = computed + it.moonSnapshotByLocationId) }
                    }
                }

                launch { prefsStore.setActiveLocationId(resolvedId) }

                // Defer secondary city prefetches briefly on cold start so active city renders instantaneously
                val bgDelayMs = if (isFirstEmission) 350L else 0L
                isFirstEmission = false
                launch {
                    if (bgDelayMs > 0L) delay(bgDelayMs)
                    locations.filter { it.id != resolvedId }.forEach { city ->
                        if (_uiState.value.weatherByLocationId[city.id] == null) {
                            launch { loadWeatherForLocation(city, forceRefresh = false, isBackgroundCity = true) }
                        }
                    }
                }
            }
        }

        // Defer non-critical radar & silent GPS work until after first Home frame settles
        viewModelScope.launch {
            delay(400L)
            loadRadarTimeline()
            if (locationHelper.hasLocationPermission()) {
                detectCurrentLocation(silent = true)
            }
        }
    }

    private fun restartAutoRefreshLoop(intervalMinutes: Int) {
        autoRefreshJob?.cancel()
        val safeMinutes = intervalMinutes.coerceIn(5, 120)
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(safeMinutes * 60_000L)
                _uiState.value.activeLocation?.let { loc ->
                    loadWeatherForLocation(loc, forceRefresh = true)
                }
            }
        }
    }

    fun selectLocation(locationId: String) {
        _uiState.update { it.copy(selectedLocationId = locationId, errorMessage = null) }
        viewModelScope.launch {
            prefsStore.setActiveLocationId(locationId)
            WeatherWidgetSyncManager.syncAllWidgetsNow(appContext, forceNetwork = false, cacheOnly = true)
        }
        val loc = _uiState.value.savedLocations.firstOrNull { it.id == locationId } ?: return
        val existing = _uiState.value.weatherByLocationId[locationId]
        if (existing == null || System.currentTimeMillis() - existing.fetchedAtMillis > 3 * 60_000L) {
            loadWeatherForLocation(loc, forceRefresh = existing != null)
        }
    }

    fun onAppResumed() {
        val now = System.currentTimeMillis()
        val stateSnap = _uiState.value
        // Skip redundant multi-city astronomy recomputation right after cold start (< 60s)
        if (now - stateSnap.astronomyReferenceEpochMillis >= 60_000L && stateSnap.savedLocations.isNotEmpty()) {
            viewModelScope.launch {
                val updatedMoonMap = withContext(Dispatchers.Default) {
                    stateSnap.savedLocations.associate { loc ->
                        loc.id to computeMoonSnapshotForLocation(
                            location = loc,
                            bundle = stateSnap.weatherByLocationId[loc.id],
                            epochMillis = now,
                            use24Hour = stateSnap.preferences.use24HourTime
                        )
                    }
                }
                _uiState.update { state ->
                    state.copy(
                        astronomyReferenceEpochMillis = now,
                        moonSnapshotByLocationId = state.moonSnapshotByLocationId + updatedMoonMap
                    )
                }
            }
        }
        val activeLoc = stateSnap.activeLocation
        val activeWeather = stateSnap.activeWeather
        if (activeLoc != null && (activeWeather == null || now - activeWeather.fetchedAtMillis > 3 * 60_000L)) {
            loadWeatherForLocation(activeLoc, forceRefresh = true)
        }
        val radar = _uiState.value.radarTimeline
        if (radar == null || !radar.isFreshLive(now)) {
            loadRadarTimeline()
        }
        if (now - lastResumeWidgetRefreshMillis > 5 * 60_000L) {
            lastResumeWidgetRefreshMillis = now
            WeatherWidgetSyncManager.enqueueImmediateRefresh(appContext)
        }
    }

    fun refreshActiveWeather() {
        val loc = _uiState.value.activeLocation ?: return
        val now = System.currentTimeMillis()
        _uiState.update { it.copy(astronomyReferenceEpochMillis = now, refreshWarningBanner = null) }
        loadWeatherForLocation(loc, forceRefresh = true)
        loadRadarTimeline()
        WeatherWidgetSyncManager.enqueueImmediateRefresh(appContext)
    }

    private fun loadWeatherForLocation(
        location: CityLocation,
        forceRefresh: Boolean,
        isBackgroundCity: Boolean = false
    ) {
        if (!inFlightLocationIds.add(location.id)) return
        viewModelScope.launch {
            try {
                if (!isBackgroundCity) {
                    _uiState.update {
                        val hasExisting = it.weatherByLocationId[location.id] != null
                        it.copy(
                            isLoading = !hasExisting,
                            isRefreshing = hasExisting && forceRefresh,
                            errorMessage = null,
                            refreshWarningBanner = null
                        )
                    }
                }
                val prefs = _uiState.value.preferences
                val maxAge = if (isBackgroundCity) prefs.refreshIntervalMinutes else minOf(prefs.refreshIntervalMinutes, 5)
                val result = repository.getWeather(
                    location = location,
                    forceRefresh = forceRefresh,
                    maxCacheAgeMinutes = maxAge
                )
                result.fold(
                    onSuccess = { rawBundle ->
                        val refEpoch = System.currentTimeMillis()
                        val (enriched, moonSnap) = withContext(Dispatchers.Default) {
                            val e = enrichBundleForPrefs(rawBundle, prefs)
                            val m = computeMoonSnapshotForLocation(
                                location = location,
                                bundle = e,
                                epochMillis = refEpoch,
                                use24Hour = prefs.use24HourTime
                            )
                            e to m
                        }
                        _uiState.update { state ->
                            state.copy(
                                astronomyReferenceEpochMillis = if (!isBackgroundCity) refEpoch else state.astronomyReferenceEpochMillis,
                                weatherByLocationId = state.weatherByLocationId + (location.id to enriched),
                                moonSnapshotByLocationId = state.moonSnapshotByLocationId + (location.id to moonSnap),
                                isLoading = if (isBackgroundCity) state.isLoading else false,
                                isRefreshing = if (isBackgroundCity) state.isRefreshing else false,
                                errorMessage = if (isBackgroundCity) state.errorMessage else null,
                                refreshWarningBanner = if (!isBackgroundCity && enriched.isFromCache && forceRefresh) {
                                    "Showing cached data from ${WeatherFormatter.formatAgeShort(enriched.fetchedAtMillis)} — live refresh unavailable."
                                } else if (!isBackgroundCity) {
                                    null
                                } else {
                                    state.refreshWarningBanner
                                }
                            )
                        }
                        if (!isBackgroundCity) {
                            if (!enriched.isFromCache) {
                                notificationHelper.evaluateAndNotify(enriched, prefs.notifications, prefs.tempUnit)
                            }
                            launch { WeatherWidgetSyncManager.syncAllWidgetsNow(appContext, forceNetwork = false, cacheOnly = true) }
                        }
                    },
                    onFailure = { error ->
                        if (!isBackgroundCity) {
                            _uiState.update { state ->
                                val hasExisting = state.weatherByLocationId[location.id] != null
                                val msg = error.localizedMessage ?: "Unable to fetch live weather. Check network connection."
                                state.copy(
                                    isLoading = false,
                                    isRefreshing = false,
                                    errorMessage = if (hasExisting) null else msg,
                                    refreshWarningBanner = if (hasExisting) {
                                        "Refresh failed — retaining last valid data (${WeatherFormatter.formatAgeShort(state.weatherByLocationId[location.id]!!.fetchedAtMillis)})."
                                    } else {
                                        null
                                    }
                                )
                            }
                        }
                    }
                )
            } finally {
                inFlightLocationIds.remove(location.id)
            }
        }
    }

    fun detectCurrentLocation(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isDetectingLocation = true, locationBannerMessage = null) }
            }
            val gpsCity = locationHelper.getCurrentCityLocation()
            if (gpsCity != null) {
                repository.upsertLocation(gpsCity)
                prefsStore.setActiveLocationId(gpsCity.id)
                _uiState.update {
                    it.copy(
                        selectedLocationId = gpsCity.id,
                        isDetectingLocation = false,
                        locationBannerMessage = if (silent) null else "Updated to ${gpsCity.name}"
                    )
                }
                loadWeatherForLocation(gpsCity, forceRefresh = true)
            } else if (!silent) {
                _uiState.update {
                    it.copy(
                        isDetectingLocation = false,
                        locationBannerMessage = "Location unavailable. Search any city manually below."
                    )
                }
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query, searchError = null) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(320)
            _uiState.update { it.copy(isSearching = true) }
            repository.searchCities(query).fold(
                onSuccess = { results ->
                    _uiState.update { it.copy(searchResults = results, isSearching = false, searchError = null) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            searchResults = emptyList(),
                            isSearching = false,
                            searchError = err.localizedMessage ?: "City search failed"
                        )
                    }
                }
            )
        }
    }

    fun addAndSelectCity(city: CityLocation) {
        viewModelScope.launch {
            val nextOrder = (_uiState.value.savedLocations.maxOfOrNull { it.sortOrder } ?: 0) + 1
            val saved = city.copy(sortOrder = nextOrder)
            repository.upsertLocation(saved)
            prefsStore.setActiveLocationId(saved.id)
            _uiState.update {
                it.copy(
                    selectedLocationId = saved.id,
                    searchQuery = "",
                    searchResults = emptyList()
                )
            }
            loadWeatherForLocation(saved, forceRefresh = true)
        }
    }

    fun removeSavedCity(locationId: String) {
        viewModelScope.launch {
            if (_uiState.value.savedLocations.size <= 1) return@launch
            repository.removeLocation(locationId)
            _uiState.update { state ->
                val remaining = state.savedLocations.filterNot { it.id == locationId }
                val nextSelected = if (state.selectedLocationId == locationId) remaining.firstOrNull()?.id else state.selectedLocationId
                state.copy(
                    selectedLocationId = nextSelected,
                    weatherByLocationId = state.weatherByLocationId - locationId
                )
            }
        }
    }

    // ================= RADAR CONTROLS =================

    fun loadRadarTimeline() {
        if (_uiState.value.isRadarLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRadarLoading = true, radarError = null) }
            repository.fetchRadarTimeline().fold(
                onSuccess = { timeline ->
                    val latestPastIdx = timeline.frames.indexOfLast { !it.isForecast }
                        .takeIf { it >= 0 } ?: (timeline.frames.lastIndex.coerceAtLeast(0))
                    val errorNote = when {
                        timeline.frames.isEmpty() -> "No radar frames are currently available from RainViewer."
                        timeline.isFromCache -> "Live radar unavailable — showing cached frames."
                        else -> null
                    }
                    _uiState.update {
                        it.copy(
                            radarTimeline = timeline,
                            isRadarLoading = false,
                            radarError = errorNote,
                            radarFrameIndex = latestPastIdx
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isRadarLoading = false,
                            radarError = err.localizedMessage ?: "Radar feed temporarily unavailable"
                        )
                    }
                }
            )
        }
    }

    fun selectRadarLayer(layer: RadarLayer) {
        _uiState.update { it.copy(selectedRadarLayer = layer) }
    }

    fun setRadarFrameIndex(index: Int) {
        val count = _uiState.value.radarTimeline?.frames?.size ?: return
        if (count == 0) return
        _uiState.update { it.copy(radarFrameIndex = index.coerceIn(0, count - 1)) }
    }

    fun toggleRadarPlayback() {
        val shouldPlay = !_uiState.value.isRadarPlaying
        _uiState.update { it.copy(isRadarPlaying = shouldPlay) }
        radarPlayJob?.cancel()
        if (shouldPlay) {
            radarPlayJob = viewModelScope.launch {
                while (isActive && _uiState.value.isRadarPlaying) {
                    delay(750)
                    val frames = _uiState.value.radarTimeline?.frames.orEmpty()
                    if (frames.isNotEmpty()) {
                        _uiState.update { st ->
                            st.copy(radarFrameIndex = (st.radarFrameIndex + 1) % frames.size)
                        }
                    }
                }
            }
        }
    }

    // ================= SETTINGS & NATIVE WIDGET SYNC =================

    fun setTempUnit(unit: TempUnit) = viewModelScope.launch {
        prefsStore.setTempUnit(unit)
        WeatherWidgetSyncManager.syncAllWidgetsNow(appContext, forceNetwork = false, cacheOnly = true)
    }

    fun setWindUnit(unit: WindUnit) = viewModelScope.launch {
        prefsStore.setWindUnit(unit)
        WeatherWidgetSyncManager.syncAllWidgetsNow(appContext, forceNetwork = false, cacheOnly = true)
    }

    fun setUse24HourTime(use24: Boolean) = viewModelScope.launch {
        prefsStore.setUse24HourTime(use24)
        WeatherWidgetSyncManager.syncAllWidgetsNow(appContext, forceNetwork = false, cacheOnly = true)
    }

    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch {
        prefsStore.setThemeMode(mode)
        WeatherWidgetSyncManager.syncAllWidgetsNow(appContext, forceNetwork = false, cacheOnly = true)
    }

    fun setAutoDetectLocation(enabled: Boolean) = viewModelScope.launch {
        prefsStore.setAutoDetectLocation(enabled)
        if (enabled && locationHelper.hasLocationPermission()) {
            detectCurrentLocation(silent = true)
        }
    }

    fun setDefaultLocation(locationId: String?) = viewModelScope.launch {
        prefsStore.setDefaultLocationId(locationId)
        WeatherWidgetSyncManager.syncAllWidgetsNow(appContext, forceNetwork = false, cacheOnly = true)
    }

    fun setRefreshInterval(minutes: Int) = viewModelScope.launch {
        prefsStore.setRefreshIntervalMinutes(minutes)
    }

    fun setHapticFeedbackEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsStore.setHapticFeedbackEnabled(enabled)
    }

    fun setAnimatedWeatherEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsStore.setAnimatedWeatherEnabled(enabled)
    }

    fun updateNotifications(transform: (NotificationPreferences) -> NotificationPreferences) {
        val updated = transform(_uiState.value.preferences.notifications)
        viewModelScope.launch { prefsStore.updateNotifications(updated) }
    }

    fun updateWidgetPreferences(transform: (WidgetPreferences) -> WidgetPreferences) {
        val previous = _uiState.value.preferences.widgetPreferences
        val updated = transform(previous)
        viewModelScope.launch {
            prefsStore.updateWidgetPreferences(updated)
            if (updated.refreshIntervalMinutes != previous.refreshIntervalMinutes) {
                lastScheduledWidgetInterval = updated.refreshIntervalMinutes
                WeatherWidgetSyncManager.schedulePeriodicRefresh(
                    context = appContext,
                    intervalMinutes = updated.refreshIntervalMinutes,
                    replaceExisting = true
                )
            }
            val sync = WeatherWidgetSyncManager.syncAllWidgetsNow(appContext, forceNetwork = false, cacheOnly = true)
            _uiState.update {
                it.copy(
                    widgetSyncStatus = if (sync.updatedCount > 0) "Synced ${sync.updatedCount} home-screen widget(s)."
                    else "Preferences saved for home-screen widgets."
                )
            }
        }
    }

    fun pinNativeWidget(size: NativeWidgetSizeOption) {
        val msg = WeatherWidgetSyncManager.requestPinWidget(appContext, size)
        _uiState.update { it.copy(widgetSyncStatus = msg) }
    }

    fun syncWidgetsNow() {
        viewModelScope.launch {
            val sync = WeatherWidgetSyncManager.syncAllWidgetsNow(appContext, forceNetwork = true, cacheOnly = false)
            _uiState.update {
                it.copy(
                    widgetSyncStatus = when {
                        sync.updatedCount == 0 ->
                            "No home-screen widgets placed yet — tap any size above or long-press your home screen to add SkyPulse."
                        sync.hadNetworkFailure ->
                            "Updated ${sync.updatedCount} widget(s) from cache; live fetch will retry automatically when online."
                        else ->
                            "Refreshed ${sync.updatedCount} active home-screen widget(s) with live data."
                    }
                )
            }
        }
    }

    fun runLiveNotificationCheck() {
        val bundle = _uiState.value.activeWeather ?: return
        val prefs = _uiState.value.preferences
        val results = notificationHelper.evaluateAndNotify(
            bundle = bundle,
            prefs = prefs.notifications,
            tempUnit = prefs.tempUnit,
            forceMorningPreview = true
        )
        val status = if (results.isEmpty()) {
            "All clear — no active alerts triggered for ${bundle.location.name}."
        } else {
            val permNote = if (notificationHelper.hasNotificationPermission()) "Notification sent" else "Grant notification permission to display in tray"
            "$permNote: ${results.first()}"
        }
        _uiState.update { it.copy(notificationStatusMessage = status) }
    }

    fun clearWeatherCache() {
        viewModelScope.launch {
            repository.clearCache()
            refreshActiveWeather()
        }
    }
}
