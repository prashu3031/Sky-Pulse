package com.example.weather.data.repository

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.weather.model.CityLocation
import com.example.weather.model.NotificationPreferences
import com.example.weather.model.TempUnit
import com.example.weather.model.WeatherBundle
import com.example.weather.model.WeatherCondition
import com.example.weather.model.WeatherFormatter
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

class LocationHelper(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentCityLocation(): CityLocation? {
        if (!hasLocationPermission()) return null
        val fused = LocationServices.getFusedLocationProviderClient(context)
        val location = suspendCancellableCoroutine<android.location.Location?> { cont ->
            val cts = CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }
            fused.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        cont.resume(loc)
                    } else {
                        fused.lastLocation
                            .addOnSuccessListener { last -> cont.resume(last) }
                            .addOnFailureListener { cont.resume(null) }
                    }
                }
                .addOnFailureListener {
                    fused.lastLocation
                        .addOnSuccessListener { last -> cont.resume(last) }
                        .addOnFailureListener { cont.resume(null) }
                }
        } ?: return null

        val resolvedName = reverseGeocodeName(location.latitude, location.longitude)
        return CityLocation(
            id = "current_gps",
            name = resolvedName.first,
            admin1 = resolvedName.second,
            country = resolvedName.third,
            latitude = location.latitude,
            longitude = location.longitude,
            timezone = "auto",
            isCurrentLocation = true,
            sortOrder = -1
        )
    }

    @Suppress("DEPRECATION")
    private suspend fun reverseGeocodeName(lat: Double, lon: Double): Triple<String, String, String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val geocoder = Geocoder(context, Locale.getDefault())
                val addresses = geocoder.getFromLocation(lat, lon, 1)
                val addr = addresses?.firstOrNull()
                val city = addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea ?: "Current Location"
                val admin = addr?.adminArea.orEmpty()
                val country = addr?.countryName.orEmpty()
                Triple(city, admin, country)
            }.getOrDefault(Triple("Current Location", "", ""))
        }
}

class WeatherNotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "skypulse_weather_alerts"
        private const val CHANNEL_NAME = "Weather Alerts & Forecasts"
    }

    init {
        ensureChannel()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Live rain warnings, temperature drop alerts, and severe weather advisories."
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    fun evaluateAndNotify(
        bundle: WeatherBundle,
        prefs: NotificationPreferences,
        tempUnit: TempUnit,
        forceMorningPreview: Boolean = false
    ): List<String> {
        val triggered = mutableListOf<Pair<String, String>>()

        if (prefs.severeAlertsEnabled && bundle.alerts.isNotEmpty()) {
            val first = bundle.alerts.first()
            triggered.add(first.title to "${bundle.location.name}: ${first.headline}")
        }

        val next30Rain = bundle.minutely15.take(2).sumOf { it.precipitationMm }
        if (prefs.rainSoonEnabled && next30Rain >= 0.3) {
            triggered.add(
                "Rain expected in next 30 min" to
                    "${bundle.location.name}: Precipitation approaching (${String.format("%.1f", next30Rain)} mm)."
            )
        }

        val heavyRain = bundle.hourly.take(6).any { it.precipitationMm >= 6.0 || it.condition == WeatherCondition.HEAVY_RAIN }
        if (prefs.heavyRainEnabled && heavyRain) {
            triggered.add(
                "Heavy rainfall approaching" to
                    "${bundle.location.name}: Heavy rain forecast over the next few hours."
            )
        }

        val next12Min = bundle.hourly.take(12).minOfOrNull { it.temperatureC } ?: bundle.current.temperatureC
        val dropC = bundle.current.temperatureC - next12Min
        if (prefs.tempDropEnabled && dropC >= prefs.tempDropThresholdC) {
            triggered.add(
                "Significant temperature drop" to
                    "${bundle.location.name}: Dropping to ${WeatherFormatter.formatTemp(next12Min, tempUnit, true)} soon."
            )
        }

        val todayHigh = bundle.current.todayHighC
        if (prefs.extremeHeatEnabled && todayHigh >= prefs.heatThresholdC) {
            triggered.add(
                "Extreme heat warning" to
                    "${bundle.location.name}: High of ${WeatherFormatter.formatTemp(todayHigh, tempUnit, true)} expected today."
            )
        }

        val snowExpected = bundle.hourly.take(12).any {
            it.condition == WeatherCondition.SNOW || it.condition == WeatherCondition.HEAVY_SNOW
        }
        if (prefs.snowfallEnabled && snowExpected) {
            triggered.add(
                "Snowfall alert" to
                    "${bundle.location.name}: Snow expected in the next 12 hours."
            )
        }

        if (forceMorningPreview || (prefs.dailyMorningSummaryEnabled && triggered.isEmpty() && forceMorningPreview)) {
            triggered.add(
                "Morning Summary • ${bundle.location.name}" to
                    "${bundle.current.condition.label}, ${WeatherFormatter.formatTemp(bundle.current.temperatureC, tempUnit, true)} " +
                    "(H: ${WeatherFormatter.formatTemp(bundle.current.todayHighC, tempUnit)} " +
                    "L: ${WeatherFormatter.formatTemp(bundle.current.todayLowC, tempUnit)})"
            )
        }

        if (hasNotificationPermission() && triggered.isNotEmpty()) {
            val (title, body) = triggered.first()
            postNotification(title, body, id = (bundle.location.id.hashCode() and 0x7FFF) + 100)
        }

        return triggered.map { "${it.first}: ${it.second}" }
    }

    @SuppressLint("MissingPermission")
    fun postNotification(title: String, body: String, id: Int = 1001) {
        if (!hasNotificationPermission()) return
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
        runCatching {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        }
    }
}
