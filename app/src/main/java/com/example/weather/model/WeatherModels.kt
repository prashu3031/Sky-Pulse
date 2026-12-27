package com.example.weather.model

import kotlin.math.roundToInt

enum class SkyMood {
    SUNNY,
    SUNRISE,
    SUNSET,
    CLEAR_NIGHT,
    PARTLY_CLOUDY,
    CLOUDY,
    RAINY,
    STORMY,
    SNOWY,
    FOGGY
}

enum class WeatherCondition(
    val label: String,
    val shortLabel: String
) {
    CLEAR_SKY("Clear Sky", "Clear"),
    MAINLY_CLEAR("Mostly Clear", "Mostly Clear"),
    PARTLY_CLOUDY("Partly Cloudy", "Partly Cloudy"),
    OVERCAST("Overcast", "Cloudy"),
    FOG("Foggy", "Fog"),
    DRIZZLE("Light Drizzle", "Drizzle"),
    RAIN("Rain", "Rain"),
    HEAVY_RAIN("Heavy Rain", "Heavy Rain"),
    FREEZING_RAIN("Freezing Rain", "Sleet"),
    SNOW("Snow", "Snow"),
    HEAVY_SNOW("Heavy Snow", "Heavy Snow"),
    SHOWERS("Rain Showers", "Showers"),
    THUNDERSTORM("Thunderstorm", "Storm");

    companion object {
        fun fromWmoCode(code: Int): WeatherCondition = when (code) {
            0 -> CLEAR_SKY
            1 -> MAINLY_CLEAR
            2 -> PARTLY_CLOUDY
            3 -> OVERCAST
            45, 48 -> FOG
            51, 53, 55, 56, 57 -> DRIZZLE
            61, 63 -> RAIN
            65 -> HEAVY_RAIN
            66, 67 -> FREEZING_RAIN
            71, 73, 77, 85 -> SNOW
            75, 86 -> HEAVY_SNOW
            80, 81 -> SHOWERS
            82 -> HEAVY_RAIN
            95, 96, 99 -> THUNDERSTORM
            else -> PARTLY_CLOUDY
        }
    }
}

data class CityLocation(
    val id: String,
    val name: String,
    val admin1: String = "",
    val country: String = "",
    val latitude: Double,
    val longitude: Double,
    val timezone: String = "auto",
    val isCurrentLocation: Boolean = false,
    val sortOrder: Int = 0
) {
    val subtitle: String
        get() = listOfNotNull(
            admin1.takeIf { it.isNotBlank() && it != name },
            country.takeIf { it.isNotBlank() }
        ).joinToString(", ")
}

data class CurrentWeather(
    val observationTimeIso: String,
    val temperatureC: Double,
    val feelsLikeC: Double,
    val humidityPct: Int,
    val dewPointC: Double,
    val windSpeedKmh: Double,
    val windGustsKmh: Double,
    val windDirectionDeg: Int,
    val pressureHpa: Double,
    val visibilityKm: Double,
    val uvIndex: Double,
    val cloudCoverPct: Int,
    val precipitationMm: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val sunriseIso: String,
    val sunsetIso: String,
    val todayHighC: Double,
    val todayLowC: Double,
    val timezone: String,
    val utcOffsetSeconds: Int
) {
    val condition: WeatherCondition get() = WeatherCondition.fromWmoCode(weatherCode)
}

data class HourlyForecastPoint(
    val timeIso: String,
    val temperatureC: Double,
    val feelsLikeC: Double,
    val precipProbabilityPct: Int,
    val precipitationMm: Double,
    val weatherCode: Int,
    val windSpeedKmh: Double,
    val windDirectionDeg: Int,
    val uvIndex: Double,
    val isDay: Boolean,
    val cloudCoverPct: Int,
    val visibilityKm: Double,
    val dewPointC: Double
) {
    val condition: WeatherCondition get() = WeatherCondition.fromWmoCode(weatherCode)
}

data class Minutely15Point(
    val timeIso: String,
    val precipitationMm: Double,
    val weatherCode: Int
)

data class DailyForecastPoint(
    val dateIso: String,
    val weatherCode: Int,
    val tempMaxC: Double,
    val tempMinC: Double,
    val precipProbabilityMaxPct: Int,
    val precipSumMm: Double,
    val uvIndexMax: Double,
    val windSpeedMaxKmh: Double,
    val sunriseIso: String,
    val sunsetIso: String,
    val daylightDurationSec: Double,
    val summary: String
) {
    val condition: WeatherCondition get() = WeatherCondition.fromWmoCode(weatherCode)
}

data class AirQualityData(
    val usAqi: Int,
    val europeanAqi: Int?,
    val pm25: Double?,
    val pm10: Double?,
    val ozone: Double?,
    val nitrogenDioxide: Double?,
    val sulphurDioxide: Double?,
    val carbonMonoxide: Double?,
    val category: String,
    val healthRecommendation: String
)

enum class AlertSeverity {
    ADVISORY, WATCH, WARNING, EXTREME
}

enum class AlertCategory {
    THUNDERSTORM, TORNADO, FLOOD, HEAT, WINTER_STORM, WIND, GENERAL
}

data class WeatherAlert(
    val id: String,
    val title: String,
    val severity: AlertSeverity,
    val category: AlertCategory,
    val headline: String,
    val description: String,
    val expiresAtIso: String?,
    val source: String,
    val isOfficialAlert: Boolean = false
)

enum class InsightCategory {
    RAIN, UV, WIND, TEMP_DROP, OUTDOOR, AQI, SNOW
}

data class SmartInsight(
    val id: String,
    val title: String,
    val detail: String,
    val category: InsightCategory
)

data class WeatherBundle(
    val location: CityLocation,
    val current: CurrentWeather,
    val hourly: List<HourlyForecastPoint>,
    val minutely15: List<Minutely15Point>,
    val daily: List<DailyForecastPoint>,
    val airQuality: AirQualityData?,
    val alerts: List<WeatherAlert>,
    val insights: List<SmartInsight>,
    val fetchedAtMillis: Long,
    val providerName: String,
    val isFromCache: Boolean = false
)

data class RadarFrame(
    val timeEpoch: Long,
    val path: String,
    val isForecast: Boolean
)

data class RadarTimeline(
    val host: String,
    val frames: List<RadarFrame>,
    val generatedEpoch: Long,
    val fetchedAtMillis: Long = System.currentTimeMillis(),
    val isFromCache: Boolean = false
) {
    fun isFreshLive(nowMillis: Long = System.currentTimeMillis(), maxAgeSeconds: Long = 20 * 60L): Boolean {
        if (isFromCache || frames.isEmpty() || generatedEpoch <= 0L) return false
        val ageSec = (nowMillis / 1000L) - generatedEpoch
        return ageSec in -300L..maxAgeSeconds
    }
}

enum class RadarLayer(val label: String) {
    PRECIPITATION("Precipitation"),
    CLOUDS("Cloud Cover"),
    TEMPERATURE("Temperature"),
    WIND("Wind Speed")
}

data class RegionalWeatherSample(
    val latitude: Double,
    val longitude: Double,
    val temperatureC: Double,
    val cloudCoverPct: Int,
    val windSpeedKmh: Double,
    val windDirectionDeg: Int,
    val pressureHpa: Double,
    val windGustsKmh: Double? = null
)

data class RegionalWeatherGrid(
    val rows: Int,
    val cols: Int,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val samples: List<RegionalWeatherSample>,
    val fetchedAtMillis: Long
) {
    fun sampleAt(row: Int, col: Int): RegionalWeatherSample? {
        val idx = row * cols + col
        return samples.getOrNull(idx)
    }

    fun isFresh(nowMillis: Long = System.currentTimeMillis(), maxAgeMs: Long = 10 * 60_000L): Boolean =
        (nowMillis - fetchedAtMillis) <= maxAgeMs
}

enum class TempUnit(val symbol: String) {
    CELSIUS("°C"),
    FAHRENHEIT("°F")
}

enum class WindUnit(val symbol: String) {
    KMH("km/h"),
    MPH("mph")
}

enum class AppThemeMode(val label: String, val tagline: String) {
    LIGHT("Light", "Crisp daytime white & soft shadows"),
    DARK("Dark", "Deep obsidian black & sleek contrast"),
    SYSTEM("System", "Follows device light/dark setting"),
    LIQUID_GLASS("Liquid Glass", "Frosted translucent glass & sky depth")
}

enum class WidgetAppearanceMode(val label: String) {
    FOLLOW_APP("Follow App Theme"),
    LIQUID_GLASS("Liquid Glass"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class WidgetTempUnitOverride(val label: String) {
    FOLLOW_APP("Follow App Unit"),
    FAHRENHEIT("Fahrenheit (°F)"),
    CELSIUS("Celsius (°C)"),
    BOTH("Both (°F & °C)")
}

enum class WidgetShapeStyle(val label: String, val tagline: String) {
    ONE_UI_OVAL("One UI Oval", "Signature pill & oval curves"),
    SQUIRCLE("Soft Squircle", "Organic rounded corners"),
    ROUNDED("Classic", "Clean rounded card"),
    CIRCLE_PEBBLE("Pebble / Circle", "Circular & full capsule")
}

data class WidgetPreferences(
    val defaultLocationId: String? = null, // null means active/current location
    val defaultTempUnit: WidgetTempUnitOverride = WidgetTempUnitOverride.FOLLOW_APP,
    val refreshIntervalMinutes: Int = 15,
    val appearanceMode: WidgetAppearanceMode = WidgetAppearanceMode.FOLLOW_APP,
    val shapeStyle: WidgetShapeStyle = WidgetShapeStyle.ONE_UI_OVAL
)

data class WidgetInstanceConfig(
    val appWidgetId: Int,
    val locationId: String? = null, // null = follow default widget location
    val tempUnitOverride: WidgetTempUnitOverride = WidgetTempUnitOverride.FOLLOW_APP,
    val appearanceOverride: WidgetAppearanceMode = WidgetAppearanceMode.FOLLOW_APP,
    val shapeOverride: WidgetShapeStyle? = null // null = follow global WidgetPreferences.shapeStyle
)

data class NotificationPreferences(
    val rainSoonEnabled: Boolean = true,
    val heavyRainEnabled: Boolean = true,
    val tempDropEnabled: Boolean = true,
    val tempDropThresholdC: Int = 5,
    val severeAlertsEnabled: Boolean = true,
    val extremeHeatEnabled: Boolean = true,
    val heatThresholdC: Int = 34,
    val snowfallEnabled: Boolean = true,
    val dailyMorningSummaryEnabled: Boolean = true
)

data class UserPreferences(
    val tempUnit: TempUnit = TempUnit.FAHRENHEIT,
    val windUnit: WindUnit = WindUnit.MPH,
    val use24HourTime: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.LIQUID_GLASS,
    val autoDetectLocation: Boolean = true,
    val defaultLocationId: String? = null,
    val refreshIntervalMinutes: Int = 15,
    val hapticFeedbackEnabled: Boolean = true,
    val animatedWeatherEnabled: Boolean = true,
    val notifications: NotificationPreferences = NotificationPreferences(),
    val widgetPreferences: WidgetPreferences = WidgetPreferences()
)

object WeatherFormatter {
    fun formatTemp(tempC: Double, unit: TempUnit, includeUnit: Boolean = false): String {
        val value = if (unit == TempUnit.FAHRENHEIT) tempC * 9.0 / 5.0 + 32.0 else tempC
        val rounded = value.roundToInt()
        return if (includeUnit) "$rounded${unit.symbol}" else "$rounded°"
    }

    fun convertTempNumber(tempC: Double, unit: TempUnit): Double {
        return if (unit == TempUnit.FAHRENHEIT) tempC * 9.0 / 5.0 + 32.0 else tempC
    }

    fun formatWind(kmh: Double, unit: WindUnit): String {
        val value = if (unit == WindUnit.MPH) kmh * 0.621371 else kmh
        return "${value.roundToInt()} ${unit.symbol}"
    }

    fun formatWindValueOnly(kmh: Double, unit: WindUnit): Int {
        val value = if (unit == WindUnit.MPH) kmh * 0.621371 else kmh
        return value.roundToInt()
    }

    fun formatVisibility(km: Double, windUnit: WindUnit): String {
        return if (windUnit == WindUnit.MPH) {
            val miles = km * 0.621371
            if (miles >= 10) "${miles.roundToInt()} mi" else String.format("%.1f mi", miles)
        } else {
            if (km >= 10) "${km.roundToInt()} km" else String.format("%.1f km", km)
        }
    }

    fun compassDirection(degrees: Int): String {
        val dirs = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
        val idx = (((degrees % 360) + 360) % 360 / 22.5 + 0.5).toInt() % 16
        return dirs[idx]
    }

    fun formatIsoClock(iso: String, use24Hour: Boolean): String {
        // Expects "YYYY-MM-DDTHH:MM"
        val timePart = iso.substringAfter("T", "")
        if (timePart.length < 5) return iso
        val hour = timePart.substring(0, 2).toIntOrNull() ?: return timePart
        val minute = timePart.substring(3, 5)
        return if (use24Hour) {
            String.format("%02d:%s", hour, minute)
        } else {
            val amPm = if (hour < 12) "AM" else "PM"
            val h12 = when {
                hour == 0 -> 12
                hour > 12 -> hour - 12
                else -> hour
            }
            "$h12:$minute $amPm"
        }
    }

    fun formatIsoHourShort(iso: String, use24Hour: Boolean): String {
        val timePart = iso.substringAfter("T", "")
        if (timePart.length < 2) return iso
        val hour = timePart.substring(0, 2).toIntOrNull() ?: return timePart
        return if (use24Hour) {
            String.format("%02d:00", hour)
        } else {
            val amPm = if (hour < 12) "AM" else "PM"
            val h12 = when {
                hour == 0 -> 12
                hour > 12 -> hour - 12
                else -> hour
            }
            "$h12 $amPm"
        }
    }

    fun uvCategory(uv: Double): Pair<String, String> = when {
        uv < 3.0 -> "Low" to "Minimal sun protection needed today."
        uv < 6.0 -> "Moderate" to "Wear sunglasses and SPF 30+ sunscreen midday."
        uv < 8.0 -> "High" to "Seek shade between 11 AM and 4 PM; apply SPF 30+."
        uv < 11.0 -> "Very High" to "Extra protection required. Hats, shade, and SPF 50+."
        else -> "Extreme" to "Avoid direct midday sun; unprotected skin burns quickly."
    }

    fun aqiCategory(aqi: Int): Pair<String, String> = when {
        aqi <= 50 -> "Good" to "Air quality is clean and ideal for outdoor activities."
        aqi <= 100 -> "Moderate" to "Acceptable air quality; unusually sensitive people should pace exertion."
        aqi <= 150 -> "Unhealthy for Sensitive" to "Sensitive groups should reduce prolonged outdoor exertion."
        aqi <= 200 -> "Unhealthy" to "Everyone may begin to experience health effects; limit outdoor time."
        aqi <= 300 -> "Very Unhealthy" to "Health alert: avoid vigorous outdoor activity."
        else -> "Hazardous" to "Emergency conditions: remain indoors with filtered air."
    }

    fun determineSkyMood(current: CurrentWeather): SkyMood {
        val cond = current.condition
        when (cond) {
            WeatherCondition.THUNDERSTORM -> return SkyMood.STORMY
            WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN, WeatherCondition.DRIZZLE,
            WeatherCondition.SHOWERS, WeatherCondition.FREEZING_RAIN -> return SkyMood.RAINY
            WeatherCondition.SNOW, WeatherCondition.HEAVY_SNOW -> return SkyMood.SNOWY
            WeatherCondition.FOG -> return SkyMood.FOGGY
            WeatherCondition.OVERCAST -> {
                return if (current.precipitationMm >= 0.1) SkyMood.RAINY else SkyMood.CLOUDY
            }
            else -> {}
        }
        if (current.precipitationMm >= 0.1) {
            return if (current.temperatureC <= 0.5) SkyMood.SNOWY else SkyMood.RAINY
        }

        // Check if within ~30 minutes of sunrise or sunset (true golden hour)
        val nowMins = isoToMinutesOfDay(current.observationTimeIso)
        val riseMins = isoToMinutesOfDay(current.sunriseIso)
        val setMins = isoToMinutesOfDay(current.sunsetIso)
        if (nowMins != null && riseMins != null && kotlin.math.abs(nowMins - riseMins) <= 30) {
            return SkyMood.SUNRISE
        }
        if (nowMins != null && setMins != null && kotlin.math.abs(nowMins - setMins) <= 30) {
            return SkyMood.SUNSET
        }

        if (!current.isDay) return SkyMood.CLEAR_NIGHT

        return when (cond) {
            WeatherCondition.PARTLY_CLOUDY -> SkyMood.PARTLY_CLOUDY
            else -> SkyMood.SUNNY
        }
    }

    fun isoToMinutesOfDay(iso: String): Int? {
        val timePart = iso.substringAfter("T", "")
        if (timePart.length < 5) return null
        val h = timePart.substring(0, 2).toIntOrNull() ?: return null
        val m = timePart.substring(3, 5).toIntOrNull() ?: return null
        return h * 60 + m
    }

    fun formatAgeShort(fetchedAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        if (fetchedAtMillis <= 0L) return "Unknown"
        val diffMin = ((nowMillis - fetchedAtMillis) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 1L -> "Just now"
            diffMin < 60L -> "${diffMin}m ago"
            diffMin < 24L * 60L -> "${diffMin / 60L}h ago"
            else -> "${diffMin / (24L * 60L)}d ago"
        }
    }

    fun isDataStale(
        fetchedAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        maxFreshAgeMs: Long = 30 * 60_000L
    ): Boolean {
        if (fetchedAtMillis <= 0L) return true
        return (nowMillis - fetchedAtMillis) > maxFreshAgeMs
    }
}
