package com.example.weather.data.provider

import android.graphics.BitmapFactory
import android.graphics.Color
import com.example.weather.data.remote.RainViewerApi
import com.example.weather.data.remote.RainViewerResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

data class RadarPointObservation(
    val wmoCode: Int,
    val estimatedRateMmPerHr: Double,
    val hitPixelCount: Int,
    val maxAlpha: Int,
    val frameTimeEpoch: Long
)

/**
 * Samples live composite Doppler radar (RainViewer NEXRAD/global mosaic) at the exact
 * latitude/longitude of the selected city so localized rain bands and fast-moving squall
 * lines are detected immediately—even when coarse forecast models or distant airport
 * stations still report "Partly Cloudy" or "Clear Sky".
 */
class RainViewerRadarSampler(
    private val rainViewerApi: RainViewerApi,
    private val okHttpClient: OkHttpClient
) {
    @Volatile
    private var cachedMaps: RainViewerResponse? = null

    @Volatile
    private var cachedMapsAtMillis: Long = 0L

    private val mapsCacheTtlMillis = 3L * 60_000L
    private val maxFrameAgeSec = 35L * 60L

    suspend fun samplePoint(
        latitude: Double,
        longitude: Double,
        temperatureC: Double
    ): RadarPointObservation? = withContext(Dispatchers.IO) {
        val maps = getLatestMaps() ?: return@withContext null
        val frame = maps.radar?.past?.lastOrNull() ?: return@withContext null
        val nowSec = System.currentTimeMillis() / 1000L
        if (frame.time > 0L && (nowSec - frame.time) > maxFrameAgeSec) {
            return@withContext null
        }

        val host = maps.host.ifBlank { "https://tilecache.rainviewer.com" }.trimEnd('/')
        val path = frame.path.trim()
        if (path.isBlank()) return@withContext null

        val zoom = 8
        val n = (1 shl zoom).toDouble()
        val latRad = Math.toRadians(latitude.coerceIn(-85.0511, 85.0511))
        val worldX = ((longitude + 180.0) / 360.0) * n
        val worldY = ((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / Math.PI) / 2.0) * n
        val tileX = floor(worldX).toInt().coerceIn(0, (1 shl zoom) - 1)
        val tileY = floor(worldY).toInt().coerceIn(0, (1 shl zoom) - 1)
        val px = ((worldX - tileX) * 256.0).toInt().coerceIn(0, 255)
        val py = ((worldY - tileY) * 256.0).toInt().coerceIn(0, 255)

        // Scheme 2 = Universal Blue, options 0_1 = unsmoothed raw pixels with snow palette
        val url = "$host$path/256/$zoom/$tileX/$tileY/2/0_1.png"
        val bytes = runCatching {
            val req = Request.Builder().url(url).build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.bytes()
            }
        }.getOrNull() ?: return@withContext null

        val bitmap = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull() ?: return@withContext null

        try {
            var hitCount = 0
            var centerHit = false
            var maxAlpha = 0
            var bestSeverity = 0
            var bestWmo = 0
            var bestRate = 0.0

            // Sample 3×3 neighborhood (~1.5 km radius at zoom 8) directly over the city coordinate
            for (dy in -1..1) {
                for (dx in -1..1) {
                    val sx = (px + dx).coerceIn(0, bitmap.width - 1)
                    val sy = (py + dy).coerceIn(0, bitmap.height - 1)
                    val argb = bitmap.getPixel(sx, sy)
                    val a = Color.alpha(argb)
                    if (a < 75) continue

                    val r = Color.red(argb)
                    val g = Color.green(argb)
                    val b = Color.blue(argb)

                    hitCount++
                    if (dx == 0 && dy == 0 && a >= 100) centerHit = true
                    if (a > maxAlpha) maxAlpha = a

                    val (sev, wmo, rate) = classifyEchoPixel(r, g, b, a, temperatureC)
                    if (sev > bestSeverity) {
                        bestSeverity = sev
                        bestWmo = wmo
                        bestRate = rate
                    }
                }
            }

            // Require either a strong hit at the exact center pixel or >= 2 adjacent radar echo pixels
            if (!centerHit && hitCount < 2) return@withContext null
            if (bestWmo == 0) return@withContext null

            val adjustedWmo = if (bestWmo == 51 && hitCount >= 4) 61 else bestWmo
            RadarPointObservation(
                wmoCode = adjustedWmo,
                estimatedRateMmPerHr = bestRate,
                hitPixelCount = hitCount,
                maxAlpha = maxAlpha,
                frameTimeEpoch = frame.time
            )
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun getLatestMaps(): RainViewerResponse? {
        val now = System.currentTimeMillis()
        val cached = cachedMaps
        if (cached != null && (now - cachedMapsAtMillis) < mapsCacheTtlMillis) {
            return cached
        }
        val fresh = runCatching { rainViewerApi.getRadarMaps() }.getOrNull() ?: return cached
        cachedMaps = fresh
        cachedMapsAtMillis = now
        return fresh
    }

    private fun classifyEchoPixel(
        r: Int,
        g: Int,
        b: Int,
        a: Int,
        tempC: Double
    ): Triple<Int, Int, Double> {
        val isFreezing = tempC <= 1.2
        return when {
            // Very intense convective core (red / crimson / magenta in Universal Blue palette)
            r >= 195 && g <= 95 -> {
                if (isFreezing) Triple(4, 75, 8.0) else Triple(4, 95, 12.0)
            }
            // Heavy downpour (yellow / orange / bright amber echo)
            (r >= 190 && g in 96..200 && b <= 115) || (r >= 175 && g >= 165 && b <= 85) -> {
                if (isFreezing) Triple(3, 75, 5.5) else Triple(3, 65, 6.5)
            }
            // Moderate steady rain (saturated cyan/blue/green or high opacity echo)
            (r <= 120 && b >= 180 && g >= 95) || (g >= 170 && b >= 120) || a >= 180 -> {
                if (isFreezing) Triple(2, 71, 2.0) else Triple(2, 63, 2.5)
            }
            // Light rain / drizzle
            else -> {
                if (isFreezing) Triple(1, 71, 0.5) else Triple(1, 51, 0.6)
            }
        }
    }
}
