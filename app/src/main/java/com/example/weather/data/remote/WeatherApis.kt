package com.example.weather.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

// ================= OPEN-METEO FORECAST DTOs =================

@JsonClass(generateAdapter = true)
data class OpenMeteoForecastResponse(
    val latitude: Double,
    val longitude: Double,
    @Json(name = "utc_offset_seconds") val utcOffsetSeconds: Int = 0,
    val timezone: String = "UTC",
    val current: OpenMeteoCurrentDto? = null,
    @Json(name = "minutely_15") val minutely15: OpenMeteoMinutely15Dto? = null,
    val hourly: OpenMeteoHourlyDto? = null,
    val daily: OpenMeteoDailyDto? = null
)

@JsonClass(generateAdapter = true)
data class OpenMeteoCurrentDto(
    val time: String = "",
    @Json(name = "temperature_2m") val temperature2m: Double = 0.0,
    @Json(name = "relative_humidity_2m") val relativeHumidity2m: Int = 0,
    @Json(name = "apparent_temperature") val apparentTemperature: Double = 0.0,
    @Json(name = "is_day") val isDay: Int = 1,
    val precipitation: Double = 0.0,
    val rain: Double = 0.0,
    val showers: Double = 0.0,
    val snowfall: Double = 0.0,
    @Json(name = "weather_code") val weatherCode: Int = 0,
    @Json(name = "cloud_cover") val cloudCover: Int = 0,
    @Json(name = "pressure_msl") val pressureMsl: Double = 1013.0,
    @Json(name = "wind_speed_10m") val windSpeed10m: Double = 0.0,
    @Json(name = "wind_direction_10m") val windDirection10m: Int = 0,
    @Json(name = "wind_gusts_10m") val windGusts10m: Double = 0.0,
    @Json(name = "dew_point_2m") val dewPoint2m: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class OpenMeteoMinutely15Dto(
    val time: List<String> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
    @Json(name = "weather_code") val weatherCode: List<Int?> = emptyList()
)

@JsonClass(generateAdapter = true)
data class OpenMeteoHourlyDto(
    val time: List<String> = emptyList(),
    @Json(name = "temperature_2m") val temperature2m: List<Double?> = emptyList(),
    @Json(name = "apparent_temperature") val apparentTemperature: List<Double?> = emptyList(),
    @Json(name = "precipitation_probability") val precipitationProbability: List<Int?> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
    @Json(name = "weather_code") val weatherCode: List<Int?> = emptyList(),
    val visibility: List<Double?> = emptyList(),
    @Json(name = "wind_speed_10m") val windSpeed10m: List<Double?> = emptyList(),
    @Json(name = "wind_direction_10m") val windDirection10m: List<Int?> = emptyList(),
    @Json(name = "wind_gusts_10m") val windGusts10m: List<Double?> = emptyList(),
    @Json(name = "uv_index") val uvIndex: List<Double?> = emptyList(),
    @Json(name = "is_day") val isDay: List<Int?> = emptyList(),
    @Json(name = "cloud_cover") val cloudCover: List<Int?> = emptyList(),
    @Json(name = "dew_point_2m") val dewPoint2m: List<Double?> = emptyList()
)

@JsonClass(generateAdapter = true)
data class OpenMeteoDailyDto(
    val time: List<String> = emptyList(),
    @Json(name = "weather_code") val weatherCode: List<Int?> = emptyList(),
    @Json(name = "temperature_2m_max") val temperature2mMax: List<Double?> = emptyList(),
    @Json(name = "temperature_2m_min") val temperature2mMin: List<Double?> = emptyList(),
    val sunrise: List<String?> = emptyList(),
    val sunset: List<String?> = emptyList(),
    @Json(name = "daylight_duration") val daylightDuration: List<Double?> = emptyList(),
    @Json(name = "uv_index_max") val uvIndexMax: List<Double?> = emptyList(),
    @Json(name = "precipitation_sum") val precipitationSum: List<Double?> = emptyList(),
    @Json(name = "precipitation_probability_max") val precipitationProbabilityMax: List<Int?> = emptyList(),
    @Json(name = "wind_speed_10m_max") val windSpeed10mMax: List<Double?> = emptyList()
)

// ================= OPEN-METEO AIR QUALITY DTOs =================

@JsonClass(generateAdapter = true)
data class OpenMeteoAirQualityResponse(
    val current: OpenMeteoAirQualityCurrentDto? = null
)

@JsonClass(generateAdapter = true)
data class OpenMeteoAirQualityCurrentDto(
    @Json(name = "us_aqi") val usAqi: Int? = null,
    @Json(name = "european_aqi") val europeanAqi: Int? = null,
    val pm10: Double? = null,
    @Json(name = "pm2_5") val pm25: Double? = null,
    @Json(name = "carbon_monoxide") val carbonMonoxide: Double? = null,
    @Json(name = "nitrogen_dioxide") val nitrogenDioxide: Double? = null,
    @Json(name = "sulphur_dioxide") val sulphurDioxide: Double? = null,
    val ozone: Double? = null,
    @Json(name = "uv_index") val uvIndex: Double? = null
)

// ================= OPEN-METEO GEOCODING DTOs =================

@JsonClass(generateAdapter = true)
data class GeocodingResponse(
    val results: List<GeocodingResultDto>? = null
)

@JsonClass(generateAdapter = true)
data class GeocodingResultDto(
    val id: Long = 0L,
    val name: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val country: String? = null,
    val admin1: String? = null,
    val timezone: String? = null
)

// ================= RAINVIEWER RADAR DTOs =================

@JsonClass(generateAdapter = true)
data class RainViewerResponse(
    val version: String = "",
    val generated: Long = 0L,
    val host: String = "https://tilecache.rainviewer.com",
    val radar: RainViewerRadarDto? = null
)

@JsonClass(generateAdapter = true)
data class RainViewerRadarDto(
    val past: List<RainViewerFrameDto> = emptyList(),
    val nowcast: List<RainViewerFrameDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RainViewerFrameDto(
    val time: Long = 0L,
    val path: String = ""
)

// ================= NWS ALERTS DTOs (US Official Severe Alerts) =================

@JsonClass(generateAdapter = true)
data class NwsAlertsResponse(
    val features: List<NwsAlertFeatureDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class NwsAlertFeatureDto(
    val id: String = "",
    val properties: NwsAlertPropertiesDto? = null
)

@JsonClass(generateAdapter = true)
data class NwsAlertPropertiesDto(
    val event: String? = null,
    val severity: String? = null,
    val headline: String? = null,
    val description: String? = null,
    val expires: String? = null,
    val senderName: String? = null
)

// ================= NWS STATION OBSERVATION DTOs (US Ground Truth) =================

@JsonClass(generateAdapter = true)
data class NwsPointsResponse(
    val properties: NwsPointsPropertiesDto? = null
)

@JsonClass(generateAdapter = true)
data class NwsPointsPropertiesDto(
    val gridId: String? = null,
    val gridX: Int? = null,
    val gridY: Int? = null,
    val observationStations: String? = null
)

@JsonClass(generateAdapter = true)
data class NwsStationsResponse(
    val features: List<NwsStationFeatureDto>? = null
)

@JsonClass(generateAdapter = true)
data class NwsStationFeatureDto(
    val properties: NwsStationPropertiesDto? = null
)

@JsonClass(generateAdapter = true)
data class NwsStationPropertiesDto(
    val stationIdentifier: String? = null,
    val name: String? = null
)

@JsonClass(generateAdapter = true)
data class NwsLatestObservationResponse(
    val properties: NwsObservationPropertiesDto? = null
)

@JsonClass(generateAdapter = true)
data class NwsObservationPropertiesDto(
    val timestamp: String? = null,
    val textDescription: String? = null,
    val presentWeather: List<NwsPresentWeatherDto>? = null,
    val cloudLayers: List<NwsCloudLayerDto>? = null,
    val temperature: NwsQuantitativeValueDto? = null,
    val dewpoint: NwsQuantitativeValueDto? = null,
    val windDirection: NwsQuantitativeValueDto? = null,
    val windSpeed: NwsQuantitativeValueDto? = null,
    val windGust: NwsQuantitativeValueDto? = null,
    val barometricPressure: NwsQuantitativeValueDto? = null,
    val visibility: NwsQuantitativeValueDto? = null,
    val relativeHumidity: NwsQuantitativeValueDto? = null,
    val windChill: NwsQuantitativeValueDto? = null,
    val heatIndex: NwsQuantitativeValueDto? = null,
    val precipitationLastHour: NwsQuantitativeValueDto? = null
)

@JsonClass(generateAdapter = true)
data class NwsQuantitativeValueDto(
    val unitCode: String? = null,
    val value: Double? = null
)

@JsonClass(generateAdapter = true)
data class NwsPresentWeatherDto(
    val intensity: String? = null,
    val modifier: String? = null,
    val weather: String? = null,
    val rawString: String? = null
)

@JsonClass(generateAdapter = true)
data class NwsCloudLayerDto(
    val amount: String? = null
)

// ================= RETROFIT INTERFACES =================

interface OpenMeteoForecastApi {
    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,rain,showers,snowfall,weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m,dew_point_2m",
        @Query("minutely_15") minutely15: String = "precipitation,weather_code",
        @Query("forecast_minutely_15") forecastMinutely15: Int = 8,
        @Query("hourly") hourly: String = "temperature_2m,apparent_temperature,precipitation_probability,precipitation,weather_code,visibility,wind_speed_10m,wind_direction_10m,uv_index,is_day,cloud_cover,dew_point_2m",
        @Query("forecast_hours") forecastHours: Int = 48,
        @Query("daily") daily: String = "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,daylight_duration,uv_index_max,precipitation_sum,precipitation_probability_max,wind_speed_10m_max",
        @Query("forecast_days") forecastDays: Int = 10,
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoForecastResponse

    @GET("v1/forecast")
    suspend fun getBatchCurrent(
        @Query("latitude", encoded = true) latitudes: String,
        @Query("longitude", encoded = true) longitudes: String,
        @Query("current") current: String = "temperature_2m,cloud_cover,wind_speed_10m,wind_direction_10m,wind_gusts_10m,pressure_msl",
        @Query("timezone") timezone: String = "GMT"
    ): List<OpenMeteoForecastResponse>

    @GET("v1/forecast")
    suspend fun getPointWindForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "wind_speed_10m,wind_direction_10m,wind_gusts_10m",
        @Query("hourly") hourly: String = "wind_speed_10m,wind_direction_10m,wind_gusts_10m",
        @Query("forecast_hours") forecastHours: Int = 24,
        @Query("daily") daily: String = "wind_speed_10m_max",
        @Query("forecast_days") forecastDays: Int = 2,
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoForecastResponse
}

interface OpenMeteoAirQualityApi {
    @GET("v1/air-quality")
    suspend fun getAirQuality(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "us_aqi,european_aqi,pm10,pm2_5,carbon_monoxide,nitrogen_dioxide,sulphur_dioxide,ozone,uv_index",
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoAirQualityResponse
}

interface OpenMeteoGeocodingApi {
    @GET("v1/search")
    suspend fun searchCities(
        @Query("name") query: String,
        @Query("count") count: Int = 10,
        @Query("language") language: String = "en",
        @Query("format") format: String = "json"
    ): GeocodingResponse
}

interface RainViewerApi {
    @GET("public/weather-maps.json")
    suspend fun getRadarMaps(): RainViewerResponse
}

interface NwsAlertsApi {
    @GET("alerts/active")
    suspend fun getActiveAlerts(
        @Query("point") point: String,
        @Header("User-Agent") userAgent: String = "SkyPulseWeather/1.0 (weather-client)"
    ): NwsAlertsResponse

    @GET("points/{point}")
    suspend fun getPointMetadata(
        @retrofit2.http.Path("point") point: String,
        @Header("User-Agent") userAgent: String = "SkyPulseWeather/1.0 (weather-client)",
        @Header("Accept") accept: String = "application/geo+json"
    ): NwsPointsResponse

    @GET("gridpoints/{wfo}/{x},{y}/stations")
    suspend fun getGridStations(
        @retrofit2.http.Path("wfo") wfo: String,
        @retrofit2.http.Path("x") x: Int,
        @retrofit2.http.Path("y") y: Int,
        @Header("User-Agent") userAgent: String = "SkyPulseWeather/1.0 (weather-client)",
        @Header("Accept") accept: String = "application/geo+json"
    ): NwsStationsResponse

    @GET("stations/{stationId}/observations/latest")
    suspend fun getLatestObservation(
        @retrofit2.http.Path("stationId") stationId: String,
        @Header("User-Agent") userAgent: String = "SkyPulseWeather/1.0 (weather-client)",
        @Header("Accept") accept: String = "application/geo+json"
    ): NwsLatestObservationResponse
}
