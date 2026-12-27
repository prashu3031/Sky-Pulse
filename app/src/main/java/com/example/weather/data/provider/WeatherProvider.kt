package com.example.weather.data.provider

import com.example.weather.data.remote.NwsAlertsApi
import com.example.weather.data.remote.OpenMeteoAirQualityApi
import com.example.weather.data.remote.OpenMeteoForecastApi
import com.example.weather.data.remote.OpenMeteoGeocodingApi
import com.example.weather.data.remote.RainViewerApi
import com.example.weather.model.AirQualityData
import com.example.weather.model.AlertCategory
import com.example.weather.model.AlertSeverity
import com.example.weather.model.CityLocation
import com.example.weather.model.CurrentWeather
import com.example.weather.model.DailyForecastPoint
import com.example.weather.model.HourlyForecastPoint
import com.example.weather.model.InsightCategory
import com.example.weather.model.Minutely15Point
import com.example.weather.model.RadarFrame
import com.example.weather.model.RadarTimeline
import com.example.weather.model.SmartInsight
import com.example.weather.model.TempUnit
import com.example.weather.astronomy.LunarAstronomyEngine
import com.example.weather.model.WeatherAlert
import com.example.weather.model.WeatherBundle
import com.example.weather.model.WeatherCondition
import com.example.weather.model.WeatherFormatter
import com.example.weather.model.WindUnit
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Weather provider abstraction layer so providers (Open-Meteo, OpenWeatherMap, WeatherAPI)
 * can be swapped cleanly without modifying UI or domain logic.
 */
interface WeatherProvider {
    val providerName: String
    suspend fun fetchWeather(location: CityLocation): WeatherBundle
    suspend fun searchCities(query: String): List<CityLocation>
    suspend fun fetchRadarTimeline(): RadarTimeline
}

class OpenMeteoWeatherProvider(
    private val forecastApi: OpenMeteoForecastApi,
    private val airQualityApi: OpenMeteoAirQualityApi,
    private val geocodingApi: OpenMeteoGeocodingApi,
    private val rainViewerApi: RainViewerApi,
    private val nwsAlertsApi: NwsAlertsApi,
    private val radarSampler: RainViewerRadarSampler = RainViewerRadarSampler(rainViewerApi, NetworkClientFactory.okHttpClient)
) : WeatherProvider {

    override val providerName: String = "Open-Meteo"

    private val stationCache = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    private fun isUsCoverage(lat: Double, lon: Double): Boolean =
        lat in 17.5..72.0 && lon in -180.0..-64.0

    private suspend fun fetchFreshNwsObservation(
        latitude: Double,
        longitude: Double
    ): Pair<String, com.example.weather.data.remote.NwsLatestObservationResponse>? {
        if (!isUsCoverage(latitude, longitude)) return null
        val gridKey = String.format(java.util.Locale.US, "%.1f,%.1f", latitude, longitude)
        val stationIds = stationCache[gridKey] ?: run {
            val pt = String.format(java.util.Locale.US, "%.4f,%.4f", latitude, longitude)
            val pointProps = runCatching { nwsAlertsApi.getPointMetadata(pt).properties }.getOrNull() ?: return null
            val wfo = pointProps.gridId?.takeIf { it.isNotBlank() } ?: return null
            val gx = pointProps.gridX ?: return null
            val gy = pointProps.gridY ?: return null
            val stationsResp = runCatching { nwsAlertsApi.getGridStations(wfo, gx, gy) }.getOrNull() ?: return null
            val ids = stationsResp.features.orEmpty()
                .mapNotNull { it.properties?.stationIdentifier?.trim()?.takeIf(String::isNotBlank) }
                .take(4)
            if (ids.isNotEmpty()) {
                stationCache[gridKey] = ids
            }
            ids
        }
        if (stationIds.isEmpty()) return null

        var bestCandidate: Pair<String, com.example.weather.data.remote.NwsLatestObservationResponse>? = null
        var bestAge = Long.MAX_VALUE

        for (stationId in stationIds.take(3)) {
            val obs = runCatching { nwsAlertsApi.getLatestObservation(stationId) }.getOrNull() ?: continue
            val age = WeatherConditionReconciler.observationAgeMillis(obs) ?: continue
            if (!WeatherConditionReconciler.hasUsefulObservation(obs)) continue

            if (bestCandidate == null) {
                bestCandidate = stationId to obs
                bestAge = age
                if (WeatherConditionReconciler.isPreferredFresh(age)) {
                    break
                }
            } else if (!WeatherConditionReconciler.isPreferredFresh(bestAge) && age < bestAge) {
                bestCandidate = stationId to obs
                bestAge = age
                if (WeatherConditionReconciler.isPreferredFresh(age)) {
                    break
                }
            }
        }
        return bestCandidate
    }

    override suspend fun fetchWeather(location: CityLocation): WeatherBundle = coroutineScope {
        val forecastDeferred = async {
            forecastApi.getForecast(location.latitude, location.longitude)
        }
        val aqiDeferred = async {
            runCatching { airQualityApi.getAirQuality(location.latitude, location.longitude) }.getOrNull()
        }
        val nwsAlertsDeferred = async {
            // NWS API covers US territories/states; gracefully returns null/empty elsewhere
            if (isUsCoverage(location.latitude, location.longitude)) {
                val pt = String.format(java.util.Locale.US, "%.4f,%.4f", location.latitude, location.longitude)
                runCatching { nwsAlertsApi.getActiveAlerts(pt) }.getOrNull()
            } else {
                null
            }
        }
        val nwsObsDeferred = async {
            runCatching { fetchFreshNwsObservation(location.latitude, location.longitude) }.getOrNull()
        }

        val forecast = forecastDeferred.await()
        val aqiResponse = aqiDeferred.await()
        val nwsResponse = nwsAlertsDeferred.await()
        val nwsObsPair = nwsObsDeferred.await()

        val currentDto = forecast.current ?: error("Open-Meteo returned empty current weather")
        val hourlyDto = forecast.hourly
        val dailyDto = forecast.daily
        val minutelyDto = forecast.minutely15

        val minutelyList = buildList {
            if (minutelyDto != null) {
                for (i in minutelyDto.time.indices) {
                    add(
                        Minutely15Point(
                            timeIso = minutelyDto.time[i],
                            precipitationMm = minutelyDto.precipitation.getOrNull(i) ?: 0.0,
                            weatherCode = minutelyDto.weatherCode.getOrNull(i) ?: currentDto.weatherCode
                        )
                    )
                }
            }
        }

        val rawHourlyList = buildList {
            if (hourlyDto != null) {
                val count = hourlyDto.time.size
                for (i in 0 until count) {
                    add(
                        HourlyForecastPoint(
                            timeIso = hourlyDto.time[i],
                            temperatureC = hourlyDto.temperature2m.getOrNull(i) ?: currentDto.temperature2m,
                            feelsLikeC = hourlyDto.apparentTemperature.getOrNull(i) ?: currentDto.apparentTemperature,
                            precipProbabilityPct = hourlyDto.precipitationProbability.getOrNull(i) ?: 0,
                            precipitationMm = hourlyDto.precipitation.getOrNull(i) ?: 0.0,
                            weatherCode = hourlyDto.weatherCode.getOrNull(i) ?: currentDto.weatherCode,
                            windSpeedKmh = hourlyDto.windSpeed10m.getOrNull(i) ?: currentDto.windSpeed10m,
                            windDirectionDeg = hourlyDto.windDirection10m.getOrNull(i) ?: currentDto.windDirection10m,
                            uvIndex = hourlyDto.uvIndex.getOrNull(i) ?: 0.0,
                            isDay = (hourlyDto.isDay.getOrNull(i) ?: currentDto.isDay) == 1,
                            cloudCoverPct = hourlyDto.cloudCover.getOrNull(i) ?: currentDto.cloudCover,
                            visibilityKm = (hourlyDto.visibility.getOrNull(i) ?: 16000.0) / 1000.0,
                            dewPointC = hourlyDto.dewPoint2m.getOrNull(i) ?: currentDto.dewPoint2m
                        )
                    )
                }
            }
        }

        // Start hourly timeline at the current local hour
        val currentHourPrefix = currentDto.time.take(13)
        val nowHourIdx = rawHourlyList.indexOfFirst { it.timeIso.take(13) >= currentHourPrefix }
            .let { if (it >= 0) it else 0 }
        val trimmedHourly = rawHourlyList.drop(nowHourIdx)
        val baseHourPoint = trimmedHourly.firstOrNull()

        // 1. Reconcile Open-Meteo's derived weather code against raw precipitation/rain/showers/snowfall/nowcast/clouds
        val reconciledCode = WeatherConditionReconciler.reconcileOpenMeteoCode(
            currentDto = currentDto,
            minutelyList = minutelyList,
            hourlyPrecipMm = baseHourPoint?.precipitationMm ?: 0.0,
            hourlyWeatherCode = baseHourPoint?.weatherCode ?: 0,
            hourlyPrecipProbPct = baseHourPoint?.precipProbabilityPct ?: 0
        )
        val reconciledPrecipMm = maxOf(
            currentDto.precipitation,
            currentDto.rain + currentDto.showers + currentDto.snowfall
        )

        val rawDailyList = buildList {
            if (dailyDto != null) {
                for (i in dailyDto.time.indices) {
                    val code = dailyDto.weatherCode.getOrNull(i) ?: 0
                    val rawMaxT = dailyDto.temperature2mMax.getOrNull(i) ?: currentDto.temperature2m
                    val rawMinT = dailyDto.temperature2mMin.getOrNull(i) ?: currentDto.temperature2m
                    val maxT = if (i == 0) maxOf(rawMaxT, currentDto.temperature2m) else rawMaxT
                    val minT = if (i == 0) minOf(rawMinT, currentDto.temperature2m) else rawMinT
                    val prob = dailyDto.precipitationProbabilityMax.getOrNull(i) ?: 0
                    val precipSum = dailyDto.precipitationSum.getOrNull(i) ?: 0.0
                    val uvMax = dailyDto.uvIndexMax.getOrNull(i) ?: 0.0
                    val windMax = dailyDto.windSpeed10mMax.getOrNull(i) ?: 0.0
                    val cond = WeatherCondition.fromWmoCode(code)

                    val summary = buildDailySummary(cond, prob, precipSum, uvMax, windMax)

                    add(
                        DailyForecastPoint(
                            dateIso = dailyDto.time[i],
                            weatherCode = code,
                            tempMaxC = maxT,
                            tempMinC = minT,
                            precipProbabilityMaxPct = prob,
                            precipSumMm = precipSum,
                            uvIndexMax = uvMax,
                            windSpeedMaxKmh = windMax,
                            sunriseIso = dailyDto.sunrise.getOrNull(i).orEmpty(),
                            sunsetIso = dailyDto.sunset.getOrNull(i).orEmpty(),
                            daylightDurationSec = dailyDto.daylightDuration.getOrNull(i) ?: 43200.0,
                            summary = summary
                        )
                    )
                }
            }
        }

        val todayDaily = rawDailyList.firstOrNull()
        val currentUv = aqiResponse?.current?.uvIndex
            ?: baseHourPoint?.uvIndex
            ?: 0.0

        // Normalize today's sunrise & sunset through our single astronomical calculation engine
        // so Home Bento tile, Hourly strip, Forecast, SunriseSunsetHeroCard, and MoonDetailScreen match exactly.
        val resolvedLocation = location.copy(
            timezone = forecast.timezone.ifBlank { location.timezone }
        )
        val locationTz = LunarAstronomyEngine.resolveTimeZone(resolvedLocation, forecast.utcOffsetSeconds)
        val unifiedTodaySolar = LunarAstronomyEngine.computeSolarAstronomy(
            epochMillis = System.currentTimeMillis(),
            latDeg = resolvedLocation.latitude,
            lonDeg = resolvedLocation.longitude,
            timeZone = locationTz
        )
        val unifiedSunriseIso = unifiedTodaySolar.sunriseMillis?.let {
            LunarAstronomyEngine.formatIsoLocalDateTime(it, locationTz)
        } ?: todayDaily?.sunriseIso.orEmpty()
        val unifiedSunsetIso = unifiedTodaySolar.sunsetMillis?.let {
            LunarAstronomyEngine.formatIsoLocalDateTime(it, locationTz)
        } ?: todayDaily?.sunsetIso.orEmpty()

        val baseCurrent = CurrentWeather(
            observationTimeIso = currentDto.time,
            temperatureC = currentDto.temperature2m,
            feelsLikeC = currentDto.apparentTemperature,
            humidityPct = currentDto.relativeHumidity2m,
            dewPointC = currentDto.dewPoint2m,
            windSpeedKmh = currentDto.windSpeed10m,
            windGustsKmh = currentDto.windGusts10m,
            windDirectionDeg = currentDto.windDirection10m,
            pressureHpa = currentDto.pressureMsl,
            visibilityKm = baseHourPoint?.visibilityKm ?: 16.0,
            uvIndex = currentUv,
            cloudCoverPct = currentDto.cloudCover,
            precipitationMm = reconciledPrecipMm,
            weatherCode = reconciledCode,
            isDay = currentDto.isDay == 1,
            sunriseIso = unifiedSunriseIso,
            sunsetIso = unifiedSunsetIso,
            todayHighC = todayDaily?.tempMaxC ?: currentDto.temperature2m,
            todayLowC = todayDaily?.tempMinC ?: currentDto.temperature2m,
            timezone = resolvedLocation.timezone,
            utcOffsetSeconds = forecast.utcOffsetSeconds
        )

        // 2. Fuse real-time NOAA/NWS ground station observation (US) when fresh
        val (nwsFused, nwsSourceLabel) = if (nwsObsPair != null) {
            val (fused, stationLabel) = WeatherConditionReconciler.fuseNwsObservation(
                base = baseCurrent,
                obs = nwsObsPair.second,
                stationId = nwsObsPair.first
            )
            fused to "$stationLabel • Open-Meteo"
        } else {
            baseCurrent to providerName
        }

        // 3. Fuse live composite Doppler radar right over the exact city coordinate (catches localized rain & squall lines!)
        val radarHit = runCatching {
            radarSampler.samplePoint(
                latitude = location.latitude,
                longitude = location.longitude,
                temperatureC = nwsFused.temperatureC
            )
        }.getOrNull()

        val (current, resolvedProviderName) = if (radarHit != null) {
            val upgradedCode = WeatherConditionReconciler.pickMoreSevereWmo(nwsFused.weatherCode, radarHit.wmoCode)
                ?: radarHit.wmoCode
            val radarFused = nwsFused.copy(
                weatherCode = upgradedCode,
                precipitationMm = maxOf(nwsFused.precipitationMm, radarHit.estimatedRateMmPerHr),
                cloudCoverPct = maxOf(nwsFused.cloudCoverPct, 90)
            )
            val label = if (nwsObsPair != null) {
                "Live Radar • ${nwsObsPair.first.uppercase(java.util.Locale.US)}"
            } else {
                "Live Radar • Open-Meteo"
            }
            radarFused to label
        } else {
            nwsFused to nwsSourceLabel
        }

        // Keep the "Now" hourly slot 100% consistent with the final fused current observation
        val hourlyList = if (trimmedHourly.isNotEmpty()) {
            val syncedNow = trimmedHourly.first().copy(
                temperatureC = current.temperatureC,
                feelsLikeC = current.feelsLikeC,
                weatherCode = current.weatherCode,
                precipitationMm = maxOf(trimmedHourly.first().precipitationMm, current.precipitationMm),
                windSpeedKmh = current.windSpeedKmh,
                windDirectionDeg = current.windDirectionDeg,
                isDay = current.isDay,
                cloudCoverPct = current.cloudCoverPct,
                visibilityKm = current.visibilityKm,
                dewPointC = current.dewPointC
            )
            listOf(syncedNow) + trimmedHourly.drop(1)
        } else {
            emptyList()
        }

        // Keep Today's daily row consistent if live ground observation shows active rain/storm while forecast said dry/clear
        // and align Today's sunrise/sunset with the unified astronomical engine.
        val dailyList = if (rawDailyList.isNotEmpty()) {
            val first = rawDailyList.first()
            val curIsPrecip = current.weatherCode in 51..67 || current.weatherCode in 71..77 ||
                current.weatherCode in 80..86 || current.weatherCode in 95..99
            val dailyWasDry = first.weatherCode in 0..3 || first.weatherCode in 45..48
            val syncedSolarFirst = first.copy(
                sunriseIso = unifiedSunriseIso,
                sunsetIso = unifiedSunsetIso,
                daylightDurationSec = if (unifiedTodaySolar.daylightMinutes > 0) {
                    unifiedTodaySolar.daylightMinutes * 60.0
                } else {
                    first.daylightDurationSec
                }
            )
            val updatedFirst = if (curIsPrecip && dailyWasDry) {
                syncedSolarFirst.copy(
                    weatherCode = current.weatherCode,
                    tempMaxC = maxOf(first.tempMaxC, current.temperatureC),
                    tempMinC = minOf(first.tempMinC, current.temperatureC),
                    precipProbabilityMaxPct = maxOf(first.precipProbabilityMaxPct, 90),
                    precipSumMm = maxOf(first.precipSumMm, current.precipitationMm),
                    summary = buildDailySummary(
                        condition = current.condition,
                        precipProb = maxOf(first.precipProbabilityMaxPct, 90),
                        precipSum = maxOf(first.precipSumMm, current.precipitationMm),
                        uvMax = first.uvIndexMax,
                        windMax = first.windSpeedMaxKmh
                    )
                )
            } else {
                syncedSolarFirst
            }
            listOf(updatedFirst) + rawDailyList.drop(1)
        } else {
            rawDailyList
        }

        val airQuality = aqiResponse?.current?.usAqi?.let { usAqi ->
            val (cat, rec) = WeatherFormatter.aqiCategory(usAqi)
            AirQualityData(
                usAqi = usAqi,
                europeanAqi = aqiResponse.current.europeanAqi, // never fake EU AQI with US AQI
                pm25 = aqiResponse.current.pm25,
                pm10 = aqiResponse.current.pm10,
                ozone = aqiResponse.current.ozone,
                nitrogenDioxide = aqiResponse.current.nitrogenDioxide,
                sulphurDioxide = aqiResponse.current.sulphurDioxide,
                carbonMonoxide = aqiResponse.current.carbonMonoxide,
                category = cat,
                healthRecommendation = rec
            )
        }

        val alerts = buildAlerts(nwsResponse?.features.orEmpty(), current, hourlyList, dailyList)
        val insights = InsightEngine.generateInsights(current, hourlyList, dailyList, airQuality)

        WeatherBundle(
            location = resolvedLocation,
            current = current,
            hourly = hourlyList,
            minutely15 = minutelyList,
            daily = dailyList,
            airQuality = airQuality,
            alerts = alerts,
            insights = insights,
            fetchedAtMillis = System.currentTimeMillis(),
            providerName = resolvedProviderName,
            isFromCache = false
        )
    }

    override suspend fun searchCities(query: String): List<CityLocation> {
        if (query.trim().length < 2) return emptyList()
        val response = geocodingApi.searchCities(query.trim())
        return response.results.orEmpty().map { dto ->
            CityLocation(
                id = "city_${dto.id}_${dto.latitude.roundToInt()}_${dto.longitude.roundToInt()}",
                name = dto.name,
                admin1 = dto.admin1.orEmpty(),
                country = dto.country.orEmpty(),
                latitude = dto.latitude,
                longitude = dto.longitude,
                timezone = dto.timezone ?: "auto",
                isCurrentLocation = false
            )
        }
    }

    override suspend fun fetchRadarTimeline(): RadarTimeline {
        val resp = rainViewerApi.getRadarMaps()
        val past = resp.radar?.past.orEmpty().map {
            RadarFrame(timeEpoch = it.time, path = it.path, isForecast = false)
        }
        val nowcast = resp.radar?.nowcast.orEmpty().map {
            RadarFrame(timeEpoch = it.time, path = it.path, isForecast = true)
        }
        return RadarTimeline(
            host = resp.host.ifBlank { "https://tilecache.rainviewer.com" },
            frames = past + nowcast,
            generatedEpoch = resp.generated
        )
    }

    private fun buildDailySummary(
        condition: WeatherCondition,
        precipProb: Int,
        precipSum: Double,
        uvMax: Double,
        windMax: Double
    ): String {
        val parts = mutableListOf<String>()
        parts.add(condition.label)
        if (precipProb >= 40) {
            val mmText = if (precipSum >= 0.5) " (${String.format("%.1f", precipSum)} mm)" else ""
            parts.add("$precipProb% chance of precipitation$mmText")
        } else {
            parts.add("Mostly dry conditions")
        }
        if (windMax >= 35) {
            parts.add("breezy winds")
        } else if (uvMax >= 7) {
            parts.add("high UV index peaking at ${uvMax.roundToInt()}")
        }
        return parts.joinToString(" • ")
    }

    private fun buildAlerts(
        nwsFeatures: List<com.example.weather.data.remote.NwsAlertFeatureDto>,
        current: CurrentWeather,
        hourly: List<HourlyForecastPoint>,
        daily: List<DailyForecastPoint>
    ): List<WeatherAlert> {
        val list = mutableListOf<WeatherAlert>()
        // 1. Official NWS alerts (when available)
        for (feature in nwsFeatures.take(4)) {
            val props = feature.properties ?: continue
            val event = props.event ?: continue
            val lower = event.lowercase()
            val category = when {
                "tornado" in lower -> AlertCategory.TORNADO
                "thunderstorm" in lower || "lightning" in lower -> AlertCategory.THUNDERSTORM
                "flood" in lower -> AlertCategory.FLOOD
                "heat" in lower -> AlertCategory.HEAT
                "winter" in lower || "snow" in lower || "blizzard" in lower || "ice" in lower -> AlertCategory.WINTER_STORM
                "wind" in lower || "gale" in lower -> AlertCategory.WIND
                else -> AlertCategory.GENERAL
            }
            val severity = when (props.severity?.lowercase()) {
                "extreme" -> AlertSeverity.EXTREME
                "severe" -> AlertSeverity.WARNING
                "moderate" -> AlertSeverity.WATCH
                else -> AlertSeverity.ADVISORY
            }
            list.add(
                WeatherAlert(
                    id = feature.id.ifBlank { "nws_${event.hashCode()}" },
                    title = event,
                    severity = severity,
                    category = category,
                    headline = props.headline ?: event,
                    description = props.description?.take(360) ?: "Official severe weather alert issued for this region.",
                    expiresAtIso = props.expires,
                    source = props.senderName ?: "National Weather Service",
                    isOfficialAlert = true
                )
            )
        }

        // 2. Real meteorological threshold advisories from live Open-Meteo data (worldwide, non-official)
        if (list.isEmpty()) {
            val next24 = hourly.take(24)
            val stormHour = next24.firstOrNull { it.condition == WeatherCondition.THUNDERSTORM }
            if (stormHour != null) {
                list.add(
                    WeatherAlert(
                        id = "meteo_storm_${stormHour.timeIso}",
                        title = "Thunderstorm Advisory",
                        severity = AlertSeverity.ADVISORY,
                        category = AlertCategory.THUNDERSTORM,
                        headline = "Thunderstorm activity forecast around ${WeatherFormatter.formatIsoHourShort(stormHour.timeIso, false)}",
                        description = "Forecast model detects convective thunderstorm activity with ${stormHour.precipProbabilityPct}% precipitation probability. This is a forecast advisory, not an official government warning.",
                        expiresAtIso = next24.lastOrNull()?.timeIso,
                        source = "Open-Meteo Forecast Model",
                        isOfficialAlert = false
                    )
                )
            }
            val maxWind = next24.maxOfOrNull { it.windSpeedKmh } ?: current.windGustsKmh
            if (maxWind >= 60.0 || current.windGustsKmh >= 65.0) {
                list.add(
                    WeatherAlert(
                        id = "meteo_wind_${current.observationTimeIso}",
                        title = "High Wind Advisory",
                        severity = AlertSeverity.ADVISORY,
                        category = AlertCategory.WIND,
                        headline = "Strong wind gusts up to ${WeatherFormatter.formatWind(maxOf(maxWind, current.windGustsKmh), WindUnit.MPH)}",
                        description = "Expect gusty winds that may affect high-profile vehicles and unsecured outdoor items. Forecast advisory only.",
                        expiresAtIso = next24.lastOrNull()?.timeIso,
                        source = "Open-Meteo Forecast Model",
                        isOfficialAlert = false
                    )
                )
            }
            val maxTemp = daily.firstOrNull()?.tempMaxC ?: current.temperatureC
            if (maxTemp >= 36.0) {
                list.add(
                    WeatherAlert(
                        id = "meteo_heat_${current.observationTimeIso}",
                        title = "Heat Advisory",
                        severity = AlertSeverity.ADVISORY,
                        category = AlertCategory.HEAT,
                        headline = "Peak temperature reaching ${WeatherFormatter.formatTemp(maxTemp, TempUnit.FAHRENHEIT, true)} today",
                        description = "Stay hydrated, avoid strenuous midday outdoor activity, and check on vulnerable individuals.",
                        expiresAtIso = daily.firstOrNull()?.sunsetIso,
                        source = "Open-Meteo Forecast Model",
                        isOfficialAlert = false
                    )
                )
            }
            val heavySnow = next24.firstOrNull { it.condition == WeatherCondition.HEAVY_SNOW }
            if (heavySnow != null) {
                list.add(
                    WeatherAlert(
                        id = "meteo_snow_${heavySnow.timeIso}",
                        title = "Winter Snow Advisory",
                        severity = AlertSeverity.ADVISORY,
                        category = AlertCategory.WINTER_STORM,
                        headline = "Heavy snowfall expected in the next 24 hours",
                        description = "Slippery roads and reduced visibility are likely. Plan extra travel time.",
                        expiresAtIso = next24.lastOrNull()?.timeIso,
                        source = "Open-Meteo Forecast Model",
                        isOfficialAlert = false
                    )
                )
            }
            val heavyRainSum = daily.firstOrNull()?.precipSumMm ?: 0.0
            if (heavyRainSum >= 30.0) {
                list.add(
                    WeatherAlert(
                        id = "meteo_flood_${current.observationTimeIso}",
                        title = "Heavy Rain Advisory",
                        severity = AlertSeverity.ADVISORY,
                        category = AlertCategory.FLOOD,
                        headline = "${String.format("%.1f", heavyRainSum)} mm of rainfall forecast today",
                        description = "Localized ponding on roadways and rapid rises in small streams are possible.",
                        expiresAtIso = next24.lastOrNull()?.timeIso,
                        source = "Open-Meteo Forecast Model",
                        isOfficialAlert = false
                    )
                )
            }
        }
        return list
    }
}

object InsightEngine {
    fun generateInsights(
        current: CurrentWeather,
        hourly: List<HourlyForecastPoint>,
        daily: List<DailyForecastPoint>,
        airQuality: AirQualityData?,
        tempUnit: TempUnit = TempUnit.FAHRENHEIT,
        windUnit: WindUnit = WindUnit.MPH,
        use24Hour: Boolean = false
    ): List<SmartInsight> {
        val insights = mutableListOf<SmartInsight>()
        val next18 = hourly.take(18)

        val isCurrentlyRaining = current.weatherCode in setOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99) ||
            (current.precipitationMm >= 0.2 && current.temperatureC > 0.5)
        val isCurrentlySnowing = current.weatherCode in setOf(71, 73, 75, 77, 85, 86) ||
            (current.precipitationMm >= 0.2 && current.temperatureC <= 0.5)

        // 1. Snow or Rain insight (mutually deduplicated when active at the same hour)
        val snowHourIdx = next18.indexOfFirst {
            it.condition == WeatherCondition.SNOW || it.condition == WeatherCondition.HEAVY_SNOW
        }
        val rainHourIdx = next18.indexOfFirst {
            val isSnow = it.condition == WeatherCondition.SNOW || it.condition == WeatherCondition.HEAVY_SNOW
            !isSnow && (it.precipProbabilityPct >= 45 || it.precipitationMm >= 0.4)
        }

        if (isCurrentlySnowing) {
            insights.add(
                SmartInsight(
                    id = "insight_snow_now",
                    title = "Snowfall currently active",
                    detail = "Allow extra commute time and watch for slick roads. Currently ${current.condition.label.lowercase()}.",
                    category = InsightCategory.SNOW
                )
            )
        } else if (isCurrentlyRaining) {
            insights.add(
                SmartInsight(
                    id = "insight_rain_now",
                    title = "${current.condition.label} currently active",
                    detail = "Bring an umbrella and allow extra travel time if heading out now.",
                    category = InsightCategory.RAIN
                )
            )
        } else if (snowHourIdx >= 0 && (rainHourIdx < 0 || snowHourIdx <= rainHourIdx)) {
            val snowHour = next18[snowHourIdx]
            val t = WeatherFormatter.formatIsoHourShort(snowHour.timeIso, use24Hour)
            insights.add(
                SmartInsight(
                    id = "insight_snow",
                    title = "Snowfall expected around $t",
                    detail = "Allow extra commute time and dress for icy surfaces (${snowHour.precipProbabilityPct}% chance).",
                    category = InsightCategory.SNOW
                )
            )
        } else if (rainHourIdx >= 0) {
            val firstRainHour = next18[rainHourIdx]
            val timeLabel = WeatherFormatter.formatIsoHourShort(firstRainHour.timeIso, use24Hour)
            val probText = if (firstRainHour.precipProbabilityPct > 0) "${firstRainHour.precipProbabilityPct}% chance" else "measurable rainfall"
            insights.add(
                SmartInsight(
                    id = "insight_rain",
                    title = "Rain expected around $timeLabel",
                    detail = "Carry an umbrella — $probText of ${firstRainHour.condition.shortLabel.lowercase()} near $timeLabel.",
                    category = InsightCategory.RAIN
                )
            )
        }

        // 2. UV index insight (only when daytime solar peak warrants protection)
        val peakUv = maxOf(current.uvIndex, next18.take(12).maxOfOrNull { it.uvIndex } ?: 0.0)
        if (peakUv >= 6.0) {
            val (cat, _) = WeatherFormatter.uvCategory(peakUv)
            insights.add(
                SmartInsight(
                    id = "insight_uv",
                    title = "UV levels reach $cat (${peakUv.roundToInt()})",
                    detail = "Apply broad-spectrum SPF 30+ sunscreen and wear sunglasses during peak solar hours.",
                    category = InsightCategory.UV
                )
            )
        }

        // 3. Temperature drop over the next 18 hours
        val tonightMinC = next18.minOfOrNull { it.temperatureC } ?: current.todayLowC
        val dropC = current.temperatureC - tonightMinC
        if (dropC >= 5.0) {
            val dropDisplay = if (tempUnit == TempUnit.FAHRENHEIT) {
                "${(dropC * 9.0 / 5.0).roundToInt()}°F"
            } else {
                "${dropC.roundToInt()}°C"
            }
            insights.add(
                SmartInsight(
                    id = "insight_temp_drop",
                    title = "Temperature drops $dropDisplay ahead",
                    detail = "Bring a warmer layer if heading out later; lows reach ${WeatherFormatter.formatTemp(tonightMinC, tempUnit, true)}.",
                    category = InsightCategory.TEMP_DROP
                )
            )
        }

        // 4. Wind insight — formatted in user's selected wind unit (no hardcoded km/h!)
        val peakWindKmh = maxOf(current.windGustsKmh, next18.maxOfOrNull { it.windSpeedKmh } ?: 0.0)
        if (peakWindKmh >= 32.0) {
            val windFormatted = WeatherFormatter.formatWind(peakWindKmh, windUnit)
            val direction = WeatherFormatter.compassDirection(current.windDirectionDeg)
            val title = if (peakWindKmh >= 55.0) "Strong winds up to $windFormatted" else "Breezy winds expected"
            insights.add(
                SmartInsight(
                    id = "insight_wind",
                    title = title,
                    detail = "Gusts peaking near $windFormatted from the $direction over the next 18 hours.",
                    category = InsightCategory.WIND
                )
            )
        }

        // 5. Air quality insight (US EPA AQI standard)
        if (airQuality != null && airQuality.usAqi > 100) {
            insights.add(
                SmartInsight(
                    id = "insight_aqi",
                    title = "Air Quality: ${airQuality.category} (US AQI ${airQuality.usAqi})",
                    detail = airQuality.healthRecommendation,
                    category = InsightCategory.AQI
                )
            )
        }

        // 6. Outdoor / running condition insight only when genuinely dry, calm, and healthy (no contradiction!)
        val maxRainProb8h = next18.take(8).maxOfOrNull { it.precipProbabilityPct } ?: 0
        val isDryNow = !isCurrentlyRaining && !isCurrentlySnowing
        val hasHazardousCondition = peakWindKmh >= 28.0 ||
            (airQuality != null && airQuality.usAqi > 75) ||
            current.uvIndex >= 8.0
        if (isDryNow && !hasHazardousCondition && maxRainProb8h < 25 && current.temperatureC in 12.0..27.0) {
            insights.add(
                SmartInsight(
                    id = "insight_outdoor",
                    title = "Great conditions for outdoor activities",
                    detail = "Comfortable ${WeatherFormatter.formatTemp(current.temperatureC, tempUnit, true)}, low rain risk ($maxRainProb8h%), and light winds.",
                    category = InsightCategory.OUTDOOR
                )
            )
        }

        // Always guarantee at least one grounded forecast-derived insight
        if (insights.isEmpty()) {
            val today = daily.firstOrNull()
            val summary = today?.summary ?: "${current.condition.label} with ${current.humidityPct}% humidity."
            insights.add(
                SmartInsight(
                    id = "insight_summary",
                    title = "Today's Outlook: ${current.condition.label}",
                    detail = "$summary. High ${WeatherFormatter.formatTemp(current.todayHighC, tempUnit, true)}, low ${WeatherFormatter.formatTemp(current.todayLowC, tempUnit, true)}.",
                    category = InsightCategory.OUTDOOR
                )
            )
        }

        return insights.take(4)
    }
}

object NetworkClientFactory {
    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun buildRetrofit(baseUrl: String): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    val forecastApi: OpenMeteoForecastApi by lazy {
        buildRetrofit("https://api.open-meteo.com/").create(OpenMeteoForecastApi::class.java)
    }

    fun createOpenMeteoProvider(): WeatherProvider = OpenMeteoWeatherProvider(
        forecastApi = forecastApi,
        airQualityApi = buildRetrofit("https://air-quality-api.open-meteo.com/").create(OpenMeteoAirQualityApi::class.java),
        geocodingApi = buildRetrofit("https://geocoding-api.open-meteo.com/").create(OpenMeteoGeocodingApi::class.java),
        rainViewerApi = buildRetrofit("https://api.rainviewer.com/").create(RainViewerApi::class.java),
        nwsAlertsApi = buildRetrofit("https://api.weather.gov/").create(NwsAlertsApi::class.java)
    )
}
