package com.example.weather.data.provider

import com.example.weather.data.remote.NwsLatestObservationResponse
import com.example.weather.data.remote.NwsObservationPropertiesDto
import com.example.weather.data.remote.NwsQuantitativeValueDto
import com.example.weather.data.remote.OpenMeteoCurrentDto
import com.example.weather.model.CurrentWeather
import com.example.weather.model.Minutely15Point
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Reconciles numerical weather model output (Open-Meteo) with raw precipitation fields
 * and fuses real-time ground station observations (NOAA/NWS ASOS/AWOS METAR reports)
 * when available so active rain, storms, and heavy downpours are never mislabeled as Clear Sky.
 */
object WeatherConditionReconciler {

    private const val MAX_OBS_AGE_MILLIS = 90L * 60_000L
    private const val PREFERRED_FRESH_OBS_MILLIS = 45L * 60_000L

    /**
     * Reconciles Open-Meteo's derived WMO weather_code against raw precipitation, rain,
     * showers, snowfall, 15-min nowcast, and cloud cover fields.
     */
    fun reconcileOpenMeteoCode(
        currentDto: OpenMeteoCurrentDto,
        minutelyList: List<Minutely15Point>,
        hourlyPrecipMm: Double,
        hourlyWeatherCode: Int = 0,
        hourlyPrecipProbPct: Int = 0
    ): Int {
        val rawCode = currentDto.weatherCode
        val currentNowcast = minutelyList.firstOrNull { pt ->
            isWithinMinutesFull(currentDto.time, pt.timeIso, 20)
        } ?: minutelyList.firstOrNull()

        val effectiveRain = maxOf(currentDto.rain, 0.0)
        val effectiveShowers = maxOf(currentDto.showers, 0.0)
        val effectiveSnow = maxOf(currentDto.snowfall, 0.0)
        val effectivePrecip = maxOf(
            currentDto.precipitation,
            effectiveRain + effectiveShowers + effectiveSnow,
            currentNowcast?.precipitationMm ?: 0.0
        )

        val nowcastCode = currentNowcast?.weatherCode ?: 0
        val isPrecipWmo = isPrecipitationCode(rawCode)

        // If raw model code already indicates thunderstorm/heavy snow/freezing rain, keep it.
        if (rawCode in 95..99 || rawCode in 66..67 || rawCode == 75 || rawCode == 86) {
            return rawCode
        }

        // If 15-minute nowcast reports active precipitation while current_weather says dry, trust nowcast.
        if (!isPrecipWmo && isPrecipitationCode(nowcastCode) && (currentNowcast?.precipitationMm ?: 0.0) >= 0.08) {
            return nowcastCode
        }

        // Reconcile clear/cloudy code when active liquid or frozen precipitation is measured/modeled.
        if (!isPrecipWmo || rawCode in 45..48) {
            when {
                effectiveSnow >= 2.0 -> return 75 // Heavy Snow
                effectiveSnow >= 0.1 -> return 71 // Snow
                effectivePrecip >= 4.0 -> return 65 // Heavy Rain
                effectiveShowers >= 0.5 -> return 80 // Rain Showers
                effectiveRain >= 0.25 || effectivePrecip >= 0.25 -> return 61 // Rain
                effectivePrecip >= 0.08 -> return 51 // Light Drizzle
                hourlyPrecipMm >= 0.4 -> return if (isPrecipitationCode(hourlyWeatherCode)) hourlyWeatherCode else 61
                isPrecipitationCode(hourlyWeatherCode) && hourlyPrecipProbPct >= 65 -> return hourlyWeatherCode
            }
        } else {
            // Upgrade intensity if rainfall rate clearly exceeds code severity.
            if (effectivePrecip >= 4.0 && rawCode in listOf(51, 53, 55, 61, 63, 80, 81)) {
                return 65
            }
        }

        // Reconcile clear sky when cloud cover is overwhelmingly overcast or mostly cloudy.
        if (rawCode in 0..1) {
            if (currentDto.cloudCover >= 88) return 3 // Overcast
            if (currentDto.cloudCover >= 55) return 2 // Partly Cloudy
        } else if (rawCode == 2 && currentDto.cloudCover >= 92) {
            return 3
        }

        return rawCode
    }

    /**
     * Checks whether a NOAA/NWS latest station observation is fresh enough to fuse.
     */
    fun observationAgeMillis(obs: NwsLatestObservationResponse, nowMillis: Long = System.currentTimeMillis()): Long? {
        val ts = obs.properties?.timestamp ?: return null
        val epoch = parseIsoOffsetToEpochMillis(ts) ?: return null
        val age = nowMillis - epoch
        return if (age in -5 * 60_000L..MAX_OBS_AGE_MILLIS) age.coerceAtLeast(0L) else null
    }

    fun isPreferredFresh(ageMillis: Long): Boolean = ageMillis <= PREFERRED_FRESH_OBS_MILLIS

    fun hasUsefulObservation(obs: NwsLatestObservationResponse): Boolean {
        val p = obs.properties ?: return false
        return !p.textDescription.isNullOrBlank() ||
            p.presentWeather.orEmpty().isNotEmpty() ||
            p.precipitationLastHour?.value != null ||
            p.temperature?.value != null
    }

    /**
     * Fuses a verified real-time NOAA/NWS ground station observation into Open-Meteo's CurrentWeather.
     * Returns the updated CurrentWeather and the human-readable source label.
     */
    fun fuseNwsObservation(
        base: CurrentWeather,
        obs: NwsLatestObservationResponse,
        stationId: String
    ): Pair<CurrentWeather, String> {
        val p = obs.properties ?: return base to "Open-Meteo"

        val rawNwsCode = mapNwsObservationToWmoCode(p, fallbackCode = base.weatherCode)
        val nwsCode = if (
            (isPrecipitationCode(base.weatherCode) || base.precipitationMm >= 0.2) &&
            !isPrecipitationCode(rawNwsCode)
        ) {
            // Do not erase active local precipitation with a dry sky reading from a distant airport station.
            base.weatherCode
        } else {
            rawNwsCode
        }
        val nwsTempC = p.temperature.toCelsiusOrNull()?.takeIf { it in -60.0..60.0 }
        val nwsDewC = p.dewpoint.toCelsiusOrNull()?.takeIf { it in -60.0..45.0 }
        val nwsHumidity = p.relativeHumidity?.value?.roundToInt()?.takeIf { it in 1..100 }
        val nwsWindKmh = p.windSpeed.toKmhOrNull()?.takeIf { it in 0.0..250.0 }
        val nwsGustKmh = p.windGust.toKmhOrNull()?.takeIf { it in 0.0..300.0 }
        val nwsWindDir = p.windDirection?.value?.roundToInt()?.takeIf { it in 0..360 }
        val nwsPressureHpa = p.barometricPressure.toHpaOrNull()?.takeIf { it in 870.0..1085.0 }
        val nwsVisibilityKm = p.visibility.toKmOrNull()?.takeIf { it in 0.05..80.0 }
        val nwsPrecipMm = p.precipitationLastHour.toMmOrNull()?.takeIf { it in 0.0..250.0 }
        val nwsCloudPct = mapCloudLayersToPercent(p)

        val resolvedPrecipMm = when {
            nwsPrecipMm != null -> maxOf(nwsPrecipMm, base.precipitationMm)
            else -> base.precipitationMm
        }

        val resolvedTempC = nwsTempC ?: base.temperatureC
        val nwsFeelsLikeC = p.windChill.toCelsiusOrNull()
            ?: p.heatIndex.toCelsiusOrNull()
            ?: (nwsTempC?.let { it + (base.feelsLikeC - base.temperatureC) })
            ?: base.feelsLikeC

        val resolvedCloudPct = when {
            isPrecipitationCode(nwsCode) -> maxOf(nwsCloudPct ?: base.cloudCoverPct, 85)
            nwsCloudPct != null -> nwsCloudPct
            else -> base.cloudCoverPct
        }

        val updated = base.copy(
            temperatureC = resolvedTempC,
            feelsLikeC = nwsFeelsLikeC,
            humidityPct = nwsHumidity ?: base.humidityPct,
            dewPointC = nwsDewC ?: base.dewPointC,
            windSpeedKmh = nwsWindKmh ?: base.windSpeedKmh,
            windGustsKmh = nwsGustKmh ?: maxOf(base.windGustsKmh, nwsWindKmh ?: 0.0),
            windDirectionDeg = nwsWindDir ?: base.windDirectionDeg,
            pressureHpa = nwsPressureHpa ?: base.pressureHpa,
            visibilityKm = nwsVisibilityKm ?: base.visibilityKm,
            cloudCoverPct = resolvedCloudPct,
            precipitationMm = resolvedPrecipMm,
            weatherCode = nwsCode,
            todayHighC = maxOf(base.todayHighC, resolvedTempC),
            todayLowC = minOf(base.todayLowC, resolvedTempC)
        )

        val cleanStation = stationId.trim().uppercase(Locale.US)
        val label = if (cleanStation.isNotBlank()) "NOAA/NWS ($cleanStation)" else "NOAA/NWS"
        return updated to label
    }

    /**
     * Maps NOAA/NWS presentWeather METAR tokens, textDescription, precipitationLastHour,
     * and cloudLayers to the closest WMO weather code.
     */
    fun mapNwsObservationToWmoCode(
        props: NwsObservationPropertiesDto,
        fallbackCode: Int
    ): Int {
        val phenomena = props.presentWeather.orEmpty()
        var fromMetar: Int? = null
        var hasThunder = false

        for (item in phenomena) {
            val raw = item.rawString.orEmpty().uppercase(Locale.US)
            val weather = item.weather.orEmpty().lowercase(Locale.US)
            val intensity = item.intensity.orEmpty().lowercase(Locale.US)
            val isHeavy = raw.startsWith("+") || "heavy" in intensity
            val isLight = raw.startsWith("-") || "light" in intensity

            if ("TS" in raw || "thunder" in weather) {
                hasThunder = true
            }
            val candidate = when {
                "FZRA" in raw || ("freezing" in weather && "rain" in weather) -> 66
                "FZDZ" in raw || ("freezing" in weather && "drizzle" in weather) -> 56
                "SN" in raw || "snow" in weather -> if (isHeavy) 75 else 71
                "SHRA" in raw -> if (isHeavy) 82 else 80
                "RA" in raw || "rain" in weather -> when {
                    isHeavy -> 65
                    isLight -> 61
                    else -> 63
                }
                "DZ" in raw || "drizzle" in weather -> if (isHeavy) 55 else 51
                "FG" in raw || "BR" in raw || "fog" in weather || "mist" in weather -> 45
                "HZ" in raw || "haze" in weather -> 45
                else -> null
            }
            if (candidate != null) {
                fromMetar = pickMoreSevereWmo(fromMetar, candidate)
            }
        }

        if (hasThunder) return 95

        val desc = props.textDescription.orEmpty().trim().lowercase(Locale.US)
        val fromDesc = when {
            desc.isEmpty() -> null
            "thunderstorm" in desc || "t-storm" in desc || "lightning" in desc -> 95
            "freezing rain" in desc || "sleet" in desc || "ice pellets" in desc -> 66
            "heavy snow" in desc || "blizzard" in desc -> 75
            "snow" in desc || "flurr" in desc -> 71
            "heavy rain" in desc || "heavy showers" in desc -> 65
            "shower" in desc -> 80
            "drizzle" in desc -> 51
            "rain" in desc -> 61
            "fog" in desc || "mist" in desc || "haze" in desc || "smoke" in desc -> 45
            "overcast" in desc -> 3
            "mostly cloudy" in desc -> 3
            "partly cloudy" in desc -> 2
            "mostly clear" in desc || "few clouds" in desc -> 1
            "clear" in desc || "fair" in desc || "sunny" in desc -> 0
            else -> null
        }

        var resolved = pickMoreSevereWmo(fromMetar, fromDesc)

        // Check actual liquid precipitation measured over the last hour at the station.
        val precipMm = props.precipitationLastHour.toMmOrNull()
        if (precipMm != null) {
            when {
                precipMm >= 7.6 -> resolved = pickMoreSevereWmo(resolved, 65) // Heavy rain (>= 0.30 in/hr)
                precipMm >= 2.5 -> resolved = pickMoreSevereWmo(resolved, 63) // Moderate/steady rain
                precipMm >= 0.5 && (resolved == null || !isPrecipitationCode(resolved)) -> resolved = 61
                precipMm >= 0.25 && (resolved == null || !isPrecipitationCode(resolved)) -> resolved = 51
            }
        }

        if (resolved != null) return resolved

        // Derive sky state from cloud layers if textDescription and presentWeather were absent.
        val cloudPct = mapCloudLayersToPercent(props)
        if (cloudPct != null) {
            return when {
                cloudPct >= 88 -> 3
                cloudPct >= 45 -> 2
                cloudPct >= 20 -> 1
                else -> 0
            }
        }

        return fallbackCode
    }

    private fun mapCloudLayersToPercent(props: NwsObservationPropertiesDto): Int? {
        val layers = props.cloudLayers.orEmpty()
        if (layers.isEmpty()) return null
        var maxPct = 0
        var recognized = false
        for (layer in layers) {
            val amount = layer.amount.orEmpty().uppercase(Locale.US)
            val pct = when (amount) {
                "OVC", "VV" -> 100
                "BKN" -> 78
                "SCT" -> 48
                "FEW" -> 22
                "CLR", "SKC" -> 0
                else -> null
            }
            if (pct != null) {
                recognized = true
                if (pct > maxPct) maxPct = pct
            }
        }
        return if (recognized) maxPct else null
    }

    private fun isPrecipitationCode(code: Int): Boolean =
        code in 51..67 || code in 71..77 || code in 80..86 || code in 95..99

    private fun severityRank(code: Int): Int = when (code) {
        in 95..99 -> 100
        75, 86 -> 92
        65, 82 -> 90
        66, 67 -> 88
        63 -> 80
        80, 81 -> 78
        61 -> 75
        71, 73, 77, 85 -> 72
        51, 53, 55, 56, 57 -> 60
        45, 48 -> 40
        3 -> 30
        2 -> 20
        1 -> 10
        0 -> 0
        else -> 5
    }

    fun pickMoreSevereWmo(a: Int?, b: Int?): Int? {
        if (a == null) return b
        if (b == null) return a
        return if (severityRank(a) >= severityRank(b)) a else b
    }

    private fun isWithinMinutesFull(isoA: String, isoB: String, maxMinutes: Int): Boolean {
        val normA = isoA.take(16)
        val normB = isoB.take(16)
        if (normA.length < 16 || normB.length < 16) return false
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)
        val ta = runCatching { sdf.parse(normA)?.time }.getOrNull() ?: return false
        val tb = runCatching { sdf.parse(normB)?.time }.getOrNull() ?: return false
        return abs(ta - tb) <= maxMinutes * 60_000L
    }

    private fun parseIsoOffsetToEpochMillis(iso: String): Long? {
        val normalized = iso.replace(Regex("\\.\\d+"), "")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                if (pattern.endsWith("'Z'")) {
                    sdf.timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(normalized)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun NwsQuantitativeValueDto?.toCelsiusOrNull(): Double? {
        val v = this?.value ?: return null
        val unit = unitCode.orEmpty().lowercase(Locale.US)
        return when {
            "degf" in unit -> (v - 32.0) * 5.0 / 9.0
            "k" == unit.substringAfter(":") -> v - 273.15
            else -> v
        }
    }

    private fun NwsQuantitativeValueDto?.toKmhOrNull(): Double? {
        val v = this?.value ?: return null
        val unit = unitCode.orEmpty().lowercase(Locale.US)
        return when {
            "m_s-1" in unit -> v * 3.6
            "kn" in unit -> v * 1.852
            "mi_h-1" in unit -> v * 1.60934
            else -> v
        }
    }

    private fun NwsQuantitativeValueDto?.toHpaOrNull(): Double? {
        val v = this?.value ?: return null
        val unit = unitCode.orEmpty().lowercase(Locale.US)
        return when {
            "hpa" in unit -> v
            "pa" in unit -> v / 100.0
            else -> if (v > 2000.0) v / 100.0 else v
        }
    }

    private fun NwsQuantitativeValueDto?.toKmOrNull(): Double? {
        val v = this?.value ?: return null
        val unit = unitCode.orEmpty().lowercase(Locale.US)
        return when {
            "km" in unit -> v
            "m" in unit -> v / 1000.0
            else -> if (v > 200.0) v / 1000.0 else v
        }
    }

    private fun NwsQuantitativeValueDto?.toMmOrNull(): Double? {
        val v = this?.value ?: return null
        val unit = unitCode.orEmpty().lowercase(Locale.US)
        return when {
            "mm" in unit -> v
            ":m" in unit -> v * 1000.0
            "in" in unit -> v * 25.4
            else -> v
        }
    }
}
