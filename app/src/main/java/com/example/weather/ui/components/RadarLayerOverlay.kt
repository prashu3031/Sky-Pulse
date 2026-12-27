package com.example.weather.ui.components

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.model.CurrentWeather
import com.example.weather.model.RadarLayer
import com.example.weather.model.RegionalWeatherGrid
import com.example.weather.model.RegionalWeatherSample
import com.example.weather.model.TempUnit
import com.example.weather.model.WeatherFormatter
import com.example.weather.model.WindUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh

private data class WindParticleSeed(
    val homeX: Float,
    val homeY: Float,
    val maxAgeSec: Float,
    val initialAgeFrac: Float
)

private data class MapAnchorCity(
    val name: String,
    val lat: Double,
    val lon: Double
)

data class TappedMapCity(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val isActive: Boolean
)

private data class CachedOverlaySnapshot(
    val bitmap: ImageBitmap,
    val minNormX: Double,
    val maxNormX: Double,
    val minNormY: Double,
    val maxNormY: Double
)

// Well-spaced real cities across regions so temperature, cloud & wind markers sit on real places.
private val MAJOR_MAP_CITIES = listOf(
    MapAnchorCity("Frisco", 33.1507, -96.8236),
    MapAnchorCity("Dallas", 32.7767, -96.7970),
    MapAnchorCity("Houston", 29.7604, -95.3698),
    MapAnchorCity("Austin", 30.2672, -97.7431),
    MapAnchorCity("San Antonio", 29.4241, -98.4936),
    MapAnchorCity("Oklahoma City", 35.4676, -97.5164),
    MapAnchorCity("Kansas City", 39.0997, -94.5786),
    MapAnchorCity("Denver", 39.7392, -104.9903),
    MapAnchorCity("Phoenix", 33.4484, -112.0740),
    MapAnchorCity("Albuquerque", 35.0844, -106.6504),
    MapAnchorCity("Los Angeles", 34.0522, -118.2437),
    MapAnchorCity("San Diego", 32.7157, -117.1611),
    MapAnchorCity("San Francisco", 37.7749, -122.4194),
    MapAnchorCity("Sacramento", 38.5816, -121.4944),
    MapAnchorCity("Las Vegas", 36.1699, -115.1398),
    MapAnchorCity("Salt Lake", 40.7608, -111.8910),
    MapAnchorCity("Seattle", 47.6062, -122.3321),
    MapAnchorCity("Portland", 45.5152, -122.6784),
    MapAnchorCity("Minneapolis", 44.9778, -93.2650),
    MapAnchorCity("Chicago", 41.8781, -87.6298),
    MapAnchorCity("St. Louis", 38.6270, -90.1994),
    MapAnchorCity("New Orleans", 29.9511, -90.0715),
    MapAnchorCity("Atlanta", 33.7490, -84.3880),
    MapAnchorCity("Miami", 25.7617, -80.1918),
    MapAnchorCity("Charlotte", 35.2271, -80.8431),
    MapAnchorCity("Washington", 38.9072, -77.0369),
    MapAnchorCity("New York", 40.7128, -74.0060),
    MapAnchorCity("Boston", 42.3601, -71.0589),
    MapAnchorCity("Toronto", 43.6532, -79.3832),
    MapAnchorCity("Vancouver", 49.2827, -123.1207),
    MapAnchorCity("Calgary", 51.0447, -114.0719),
    MapAnchorCity("Monterrey", 25.6866, -100.3161),
    MapAnchorCity("Mexico City", 19.4326, -99.1332),
    MapAnchorCity("Guadalajara", 20.6597, -103.3496),
    MapAnchorCity("London", 51.5072, -0.1276),
    MapAnchorCity("Paris", 48.8566, 2.3522),
    MapAnchorCity("Madrid", 40.4168, -3.7038),
    MapAnchorCity("Rome", 41.9028, 12.4964),
    MapAnchorCity("Berlin", 52.5200, 13.4050),
    MapAnchorCity("Cairo", 30.0444, 31.2357),
    MapAnchorCity("Dubai", 25.2048, 55.2708),
    MapAnchorCity("Mumbai", 19.0760, 72.8777),
    MapAnchorCity("Delhi", 28.6139, 77.2090),
    MapAnchorCity("Bengaluru", 12.9716, 77.5946),
    MapAnchorCity("Chennai", 13.0827, 80.2707),
    MapAnchorCity("Tiruppur", 11.1085, 77.3411),
    MapAnchorCity("Singapore", 1.3521, 103.8198),
    MapAnchorCity("Tokyo", 35.6762, 139.6503),
    MapAnchorCity("Seoul", 37.5665, 126.9780),
    MapAnchorCity("Sydney", -33.8688, 151.2093),
    MapAnchorCity("São Paulo", -23.5505, -46.6333),
    MapAnchorCity("Bogotá", 4.7110, -74.0721)
)

/**
 * 8-point compass direction (N, NE, E, SE, S, SW, W, NW) where wind originates from.
 */
fun windCompass8(degrees: Int): String {
    val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val normalized = ((degrees % 360) + 360) % 360
    val idx = ((normalized / 45.0) + 0.5).toInt() % 8
    return dirs[idx]
}

/**
 * Plain-English wind condition description based on Beaufort-inspired wind speed ranges (mph).
 */
fun windConditionDescription(speedKmh: Double): String {
    val mph = speedKmh * 0.621371
    return when {
        mph < 2.0 -> "Calm"
        mph < 5.0 -> "Light air"
        mph < 12.0 -> "Light breeze"
        mph < 18.0 -> "Moderate breeze"
        mph < 25.0 -> "Fresh breeze"
        mph < 35.0 -> "Strong breeze"
        mph < 50.0 -> "Near gale / High wind"
        else -> "Gale / Storm force"
    }
}

/**
 * Consistent 6-band wind speed color scale (defined in mph so unit switches match identical physical intensity):
 * 0–5 mph: Light blue
 * 5–15 mph: Cyan
 * 15–25 mph: Green
 * 25–35 mph: Yellow
 * 35–50 mph: Orange
 * 50+ mph: Red-magenta
 */
fun windSpeedColorArgb(speedKmh: Double): Int {
    val mph = (speedKmh * 0.621371).toFloat().coerceAtLeast(0f)
    val stops = floatArrayOf(0f, 5f, 15f, 25f, 35f, 50f)
    val colors = intArrayOf(
        0xFF7DD3FC.toInt(), // 0–5 mph: Light blue
        0xFF06B6D4.toInt(), // 5–15 mph: Cyan
        0xFF22C55E.toInt(), // 15–25 mph: Green
        0xFFFACC15.toInt(), // 25–35 mph: Yellow
        0xFFF97316.toInt(), // 35–50 mph: Orange
        0xFFE11D48.toInt()  // 50+ mph: Red-magenta
    )
    return interpolateArgb(mph, stops, colors)
}

fun windSpeedColor(speedKmh: Double): Color = Color(windSpeedColorArgb(speedKmh))

/**
 * Translucent wind intensity field wash matching the exact 6-band wind speed color scale
 * while preserving underlying map labels and coastlines.
 */
private fun windFieldBackdropArgb(speedKmh: Double): Int {
    val rgb = windSpeedColorArgb(speedKmh) and 0x00FFFFFF
    val mph = (speedKmh * 0.621371).toFloat().coerceIn(0f, 65f)
    // Soft translucent backdrop that intensifies subtly as wind picks up
    val alpha = (0x4A + (mph / 55f) * 0x56).roundToInt().coerceIn(0x46, 0xA8)
    return (alpha shl 24) or rgb
}

/**
 * Screen-space hit test for tapping active city or major map cities on the Wind Speed map.
 */
fun findTappedMapCity(
    tapX: Float,
    tapY: Float,
    centerNormX: Double,
    centerNormY: Double,
    viewWidthPx: Double,
    viewHeightPx: Double,
    worldSizePx: Double,
    activeCityName: String,
    activeLat: Double,
    activeLon: Double,
    lonToMercatorX: (Double) -> Double,
    latToMercatorY: (Double) -> Double,
    maxDistPx: Float
): TappedMapCity? {
    fun screenPos(lat: Double, lon: Double): Pair<Float, Float> {
        var d = lonToMercatorX(lon) - centerNormX
        if (d > 0.5) d -= 1.0
        if (d < -0.5) d += 1.0
        val px = (viewWidthPx / 2.0 + d * worldSizePx).toFloat()
        val py = (viewHeightPx / 2.0 + (latToMercatorY(lat) - centerNormY) * worldSizePx).toFloat()
        return px to py
    }

    var best: TappedMapCity? = null
    var bestDist = maxDistPx

    val (ax, ay) = screenPos(activeLat, activeLon)
    val activeDist = hypot(tapX - ax, tapY - ay)
    if (activeDist <= bestDist) {
        bestDist = activeDist
        best = TappedMapCity(activeCityName, activeLat, activeLon, isActive = true)
    }

    for (city in MAJOR_MAP_CITIES) {
        if (city.name.equals(activeCityName, ignoreCase = true)) continue
        val (cx, cy) = screenPos(city.lat, city.lon)
        if (cx !in 0f..viewWidthPx.toFloat() || cy !in 0f..viewHeightPx.toFloat()) continue
        val d = hypot(tapX - cx, tapY - cy)
        if (d < bestDist) {
            bestDist = d
            best = TappedMapCity(city.name, city.lat, city.lon, isActive = false)
        }
    }
    return best
}

/**
 * iOS Weather-inspired full-viewport thermal palette (deep indigo/violet polar air,
 * crisp sky cyan-blue temperate zone, soft golden-yellow mild zone, amber/coral tropics).
 */
private fun thermalColorArgb(tempC: Double): Int {
    val stops = floatArrayOf(-20f, -10f, -2f, 6f, 13f, 20f, 27f, 34f, 42f)
    val colors = intArrayOf(
        0xD85B4BDB.toInt(), // Deep violet (-20C / -4F)
        0xD83B6EF5.toInt(), // Royal cobalt (-10C / 14F)
        0xD64BA6FA.toInt(), // Crisp arctic blue (-2C / 28F)
        0xD474D2E8.toInt(), // Icy cyan (6C / 43F)
        0xD2C8E6A4.toInt(), // Soft sage-aqua-gold (13C / 55F)
        0xD6F7CE52.toInt(), // Warm butter yellow (20C / 68F)
        0xDCF58B2E.toInt(), // Vibrant amber-orange (27C / 81F)
        0xE0EE5335.toInt(), // Coral-red (34C / 93F)
        0xE6D62839.toInt()  // Deep crimson (42C / 108F)
    )
    return interpolateArgb(tempC.toFloat(), stops, colors)
}

private fun interpolateArgb(value: Float, stops: FloatArray, colors: IntArray): Int {
    if (value <= stops.first()) return colors.first()
    if (value >= stops.last()) return colors.last()
    for (i in 0 until stops.lastIndex) {
        if (value <= stops[i + 1]) {
            val t = ((value - stops[i]) / (stops[i + 1] - stops[i])).coerceIn(0f, 1f)
            return lerpColorInt(colors[i], colors[i + 1], t)
        }
    }
    return colors.last()
}

private fun lerpColorInt(a: Int, b: Int, t: Float): Int {
    val aa = (a ushr 24) and 0xFF
    val ar = (a ushr 16) and 0xFF
    val ag = (a ushr 8) and 0xFF
    val ab = a and 0xFF

    val ba = (b ushr 24) and 0xFF
    val br = (b ushr 16) and 0xFF
    val bg = (b ushr 8) and 0xFF
    val bb = b and 0xFF

    val ra = (aa + (ba - aa) * t).roundToInt().coerceIn(0, 255)
    val rr = (ar + (br - ar) * t).roundToInt().coerceIn(0, 255)
    val rg = (ag + (bg - ag) * t).roundToInt().coerceIn(0, 255)
    val rb = (ab + (bb - ab) * t).roundToInt().coerceIn(0, 255)
    return (ra shl 24) or (rr shl 16) or (rg shl 8) or rb
}

private fun mercatorYToLatLocal(normY: Double): Double {
    val clamped = normY.coerceIn(0.0, 1.0)
    val n = PI - 2.0 * PI * clamped
    return Math.toDegrees(atan(sinh(n)))
}

private fun smoothstep(t: Double): Double = t * t * (3.0 - 2.0 * t)

private fun shortestLonDelta(targetLon: Double, minLon: Double, maxLon: Double): Double {
    val mid = (minLon + maxLon) * 0.5
    var d = targetLon - mid
    while (d > 180.0) d -= 360.0
    while (d < -180.0) d += 360.0
    return mid + d
}

private fun RegionalWeatherGrid.bilinearValue(
    u: Double,
    v: Double,
    selector: (RegionalWeatherSample) -> Double
): Double {
    val gx = u.coerceIn(0.0, 1.0) * (cols - 1)
    val gy = v.coerceIn(0.0, 1.0) * (rows - 1)
    val c0 = gx.toInt().coerceIn(0, cols - 1)
    val c1 = (c0 + 1).coerceAtMost(cols - 1)
    val r0 = gy.toInt().coerceIn(0, rows - 1)
    val r1 = (r0 + 1).coerceAtMost(rows - 1)
    val tx = smoothstep(gx - c0)
    val ty = smoothstep(gy - r0)

    val v00 = sampleAt(r0, c0)?.let(selector) ?: 0.0
    val v10 = sampleAt(r0, c1)?.let(selector) ?: v00
    val v01 = sampleAt(r1, c0)?.let(selector) ?: v00
    val v11 = sampleAt(r1, c1)?.let(selector) ?: v01

    val top = v00 + (v10 - v00) * tx
    val bot = v01 + (v11 - v01) * tx
    return top + (bot - top) * ty
}

private fun RegionalWeatherGrid.sampleTemperatureSmooth(
    lat: Double,
    lon: Double,
    latToMercY: (Double) -> Double,
    gridMinMercY: Double,
    gridSpanMercY: Double
): Double {
    val adjLon = shortestLonDelta(lon, minLon, maxLon)
    val u = ((adjLon - minLon) / (maxLon - minLon).coerceAtLeast(1e-4)).coerceIn(0.0, 1.0)
    val v = ((latToMercY(lat) - gridMinMercY) / gridSpanMercY).coerceIn(0.0, 1.0)
    val baseTemp = bilinearValue(u, v) { it.temperatureC }

    val edgeLat = lat.coerceIn(minLat, maxLat)
    val distPolewardDeg = abs(lat) - abs(edgeLat)
    val lapseAdjustment = -distPolewardDeg * 0.52
    return (baseTemp + lapseAdjustment).coerceIn(-38.0, 48.0)
}

private fun RegionalWeatherGrid.sampleCloudCoverSmooth(
    lat: Double,
    lon: Double,
    latToMercY: (Double) -> Double,
    gridMinMercY: Double,
    gridSpanMercY: Double
): Double {
    val adjLon = shortestLonDelta(lon, minLon, maxLon)
    val u = ((adjLon - minLon) / (maxLon - minLon).coerceAtLeast(1e-4)).coerceIn(0.0, 1.0)
    val v = ((latToMercY(lat) - gridMinMercY) / gridSpanMercY).coerceIn(0.0, 1.0)
    val baseCloud = bilinearValue(u, v) { it.cloudCoverPct.toDouble() }

    val outLat = when {
        lat > maxLat -> lat - maxLat
        lat < minLat -> minLat - lat
        else -> 0.0
    }
    val outLon = when {
        adjLon > maxLon -> adjLon - maxLon
        adjLon < minLon -> minLon - adjLon
        else -> 0.0
    }
    val outDist = hypot(outLat, outLon)
    if (outDist <= 0.01) return baseCloud.coerceIn(0.0, 100.0)
    val blend = (outDist / 18.0).coerceIn(0.0, 0.55)
    val rowMean = samples.map { it.cloudCoverPct }.average().coerceIn(0.0, 100.0)
    return (baseCloud * (1.0 - blend) + rowMean * blend).coerceIn(0.0, 100.0)
}

/**
 * Pure bilinear vector interpolation of actual Open-Meteo (u, v) wind components.
 * Converts meteorological "wind coming from" degrees to screen flow vector (+X east, +Y south).
 * Zero synthetic wave warp or random direction distortion.
 */
private fun RegionalWeatherGrid.sampleWindVectorSmooth(
    lat: Double,
    lon: Double,
    latToMercY: (Double) -> Double,
    gridMinMercY: Double,
    gridSpanMercY: Double
): Pair<Double, Double> {
    val adjLon = shortestLonDelta(lon, minLon, maxLon)
    val u = ((adjLon - minLon) / (maxLon - minLon).coerceAtLeast(1e-4)).coerceIn(0.0, 1.0)
    val v = ((latToMercY(lat) - gridMinMercY) / gridSpanMercY).coerceIn(0.0, 1.0)
    val vx = bilinearValue(u, v) { s ->
        val toRad = Math.toRadians(s.windDirectionDeg + 180.0)
        s.windSpeedKmh * sin(toRad)
    }
    val vy = bilinearValue(u, v) { s ->
        val toRad = Math.toRadians(s.windDirectionDeg + 180.0)
        -s.windSpeedKmh * cos(toRad)
    }
    return vx to vy
}

private fun RegionalWeatherGrid.sampleWindGustsSmooth(
    lat: Double,
    lon: Double,
    latToMercY: (Double) -> Double,
    gridMinMercY: Double,
    gridSpanMercY: Double
): Double? {
    if (samples.none { it.windGustsKmh != null }) return null
    val adjLon = shortestLonDelta(lon, minLon, maxLon)
    val u = ((adjLon - minLon) / (maxLon - minLon).coerceAtLeast(1e-4)).coerceIn(0.0, 1.0)
    val v = ((latToMercY(lat) - gridMinMercY) / gridSpanMercY).coerceIn(0.0, 1.0)
    return bilinearValue(u, v) { it.windGustsKmh ?: it.windSpeedKmh }.coerceAtLeast(0.0)
}

data class InspectedMapPoint(
    val latitude: Double,
    val longitude: Double,
    val temperatureC: Double,
    val cloudCoverPct: Int,
    val windSpeedKmh: Double,
    val windDirectionDeg: Int,
    val windGustsKmh: Double? = null
)

fun sampleRegionalPointAt(
    grid: RegionalWeatherGrid,
    lat: Double,
    lon: Double,
    latToMercatorY: (Double) -> Double
): InspectedMapPoint {
    val gridMinMercY = latToMercatorY(grid.maxLat)
    val gridMaxMercY = latToMercatorY(grid.minLat)
    val gridSpanMercY = (gridMaxMercY - gridMinMercY).coerceAtLeast(1e-6)

    val tempC = grid.sampleTemperatureSmooth(lat, lon, latToMercatorY, gridMinMercY, gridSpanMercY)
    val cloudPct = grid.sampleCloudCoverSmooth(lat, lon, latToMercatorY, gridMinMercY, gridSpanMercY)
        .roundToInt()
        .coerceIn(0, 100)
    val (vx, vy) = grid.sampleWindVectorSmooth(lat, lon, latToMercatorY, gridMinMercY, gridSpanMercY)
    val windSpd = hypot(vx, vy)
    val dirFromDeg = (((Math.toDegrees(kotlin.math.atan2(vx, -vy)) - 180.0) % 360.0) + 360.0) % 360.0
    val gusts = grid.sampleWindGustsSmooth(lat, lon, latToMercatorY, gridMinMercY, gridSpanMercY)
    return InspectedMapPoint(
        latitude = lat,
        longitude = lon,
        temperatureC = tempC,
        cloudCoverPct = cloudPct,
        windSpeedKmh = windSpd,
        windDirectionDeg = dirFromDeg.roundToInt() % 360,
        windGustsKmh = gusts
    )
}

fun isViewportClearOfClouds(
    grid: RegionalWeatherGrid,
    minLat: Double,
    maxLat: Double,
    minLon: Double,
    maxLon: Double,
    activeCloudPct: Int?,
    latToMercatorY: (Double) -> Double
): Boolean {
    val gridMinMercY = latToMercatorY(grid.maxLat)
    val gridMaxMercY = latToMercatorY(grid.minLat)
    val gridSpanMercY = (gridMaxMercY - gridMinMercY).coerceAtLeast(1e-6)
    var sum = 0.0
    var count = 0
    for (r in 0..2) {
        val lat = minLat + (r / 2.0) * (maxLat - minLat)
        for (c in 0..2) {
            val lon = minLon + (c / 2.0) * (maxLon - minLon)
            sum += grid.sampleCloudCoverSmooth(lat, lon, latToMercatorY, gridMinMercY, gridSpanMercY)
            count++
        }
    }
    val avgPct = sum / count.coerceAtLeast(1)
    return avgPct <= 8.0 && (activeCloudPct == null || activeCloudPct <= 12)
}

private fun hash2d(ix: Int, iy: Int): Float {
    var n = ix * 374761393 + iy * 668265263
    n = (n xor (n ushr 13)) * 1274126177
    n = n xor (n ushr 16)
    return (n and 0x7FFFFFFF).toFloat() / 2147483647f
}

private fun valueNoise(x: Float, y: Float): Float {
    val ix = floor(x).toInt()
    val iy = floor(y).toInt()
    val fx = x - ix
    val fy = y - iy
    val ux = fx * fx * (3f - 2f * fx)
    val uy = fy * fy * (3f - 2f * fy)

    val a = hash2d(ix, iy)
    val b = hash2d(ix + 1, iy)
    val c = hash2d(ix, iy + 1)
    val d = hash2d(ix + 1, iy + 1)
    return a + (b - a) * ux + (c - a) * uy + (a - b - c + d) * ux * uy
}

private fun fbmCloudNoiseNormalized(x: Float, y: Float): Float {
    var amp = 0.52f
    var freq = 1f
    var sum = 0f
    var norm = 0f
    for (oct in 0 until 4) {
        sum += valueNoise(x * freq, y * freq) * amp
        norm += amp
        freq *= 2.07f
        amp *= 0.48f
    }
    val raw = sum / norm
    return ((raw - 0.28f) / 0.44f).coerceIn(0f, 1f)
}

private fun buildViewportSnapshot(
    grid: RegionalWeatherGrid,
    layer: RadarLayer,
    minNormX: Double,
    maxNormX: Double,
    minNormY: Double,
    maxNormY: Double,
    latToMercatorY: (Double) -> Double
): CachedOverlaySnapshot {
    val bw = if (layer == RadarLayer.CLOUDS) 168 else 112
    val bh = if (layer == RadarLayer.CLOUDS) 144 else 96
    val pixels = IntArray(bw * bh)

    val gridMinMercY = latToMercatorY(grid.maxLat)
    val gridMaxMercY = latToMercatorY(grid.minLat)
    val gridSpanMercY = (gridMaxMercY - gridMinMercY).coerceAtLeast(1e-6)

    val spanNormX = (maxNormX - minNormX).coerceAtLeast(1e-4)
    val cloudFreq = (7.2 / spanNormX).coerceIn(4.5, 420.0).toFloat()

    for (y in 0 until bh) {
        val ny = minNormY + (y.toDouble() / (bh - 1)) * (maxNormY - minNormY)
        val lat = mercatorYToLatLocal(ny)
        for (x in 0 until bw) {
            val nx = minNormX + (x.toDouble() / (bw - 1)) * (maxNormX - minNormX)
            val lon = nx * 360.0 - 180.0
            pixels[y * bw + x] = when (layer) {
                RadarLayer.TEMPERATURE -> {
                    val tempC = grid.sampleTemperatureSmooth(lat, lon, latToMercatorY, gridMinMercY, gridSpanMercY)
                    val tex = (fbmCloudNoiseNormalized((nx * 58.0).toFloat(), (ny * 58.0).toFloat()) - 0.5f) * 2.4
                    thermalColorArgb(tempC + tex)
                }
                RadarLayer.CLOUDS -> {
                    val coverFrac = (grid.sampleCloudCoverSmooth(lat, lon, latToMercatorY, gridMinMercY, gridSpanMercY) / 100.0)
                        .toFloat()
                        .coerceIn(0f, 1f)
                    if (coverFrac < 0.04f) {
                        0
                    } else {
                        val cx = (nx * cloudFreq).toFloat()
                        val cy = (ny * cloudFreq).toFloat()
                        val warpX = (valueNoise(cx * 0.85f, cy * 0.85f) - 0.5f) * 1.45f
                        val warpY = (valueNoise(cx * 0.85f + 5.7f, cy * 0.85f + 2.9f) - 0.5f) * 1.45f
                        val n = fbmCloudNoiseNormalized(cx + warpX, cy + warpY)

                        val threshold = (0.86f - coverFrac * 0.78f).coerceIn(0.05f, 0.86f)
                        val edge = ((n - threshold) / 0.28f).coerceIn(0f, 1f)
                        val density = edge * edge * (3f - 2f * edge)

                        val alpha = (density * (0.48f + coverFrac * 0.48f) * 255f)
                            .roundToInt()
                            .coerceIn(0, 240)
                        if (alpha == 0) {
                            0
                        } else {
                            val nLight = fbmCloudNoiseNormalized(cx + warpX - 0.09f, cy + warpY - 0.09f)
                            val lit = (0.58f + (n - nLight) * 2.4f + density * 0.22f).coerceIn(0f, 1f)
                            val r = (196 + lit * 59).roundToInt().coerceIn(0, 255)
                            val g = (208 + lit * 47).roundToInt().coerceIn(0, 255)
                            val b = (224 + lit * 31).roundToInt().coerceIn(0, 255)
                            (alpha shl 24) or (r shl 16) or (g shl 8) or b
                        }
                    }
                }
                RadarLayer.WIND -> {
                    val (vx, vy) = grid.sampleWindVectorSmooth(lat, lon, latToMercatorY, gridMinMercY, gridSpanMercY)
                    windFieldBackdropArgb(hypot(vx, vy))
                }
                RadarLayer.PRECIPITATION -> 0
            }
        }
    }

    return CachedOverlaySnapshot(
        bitmap = Bitmap.createBitmap(pixels, bw, bh, Bitmap.Config.ARGB_8888).asImageBitmap(),
        minNormX = minNormX,
        maxNormX = maxNormX,
        minNormY = minNormY,
        maxNormY = maxNormY
    )
}

@Composable
fun RegionalRadarLayerOverlay(
    grid: RegionalWeatherGrid,
    selectedLayer: RadarLayer,
    tempUnit: TempUnit,
    windUnit: WindUnit,
    activeCityName: String,
    activeLat: Double,
    activeLon: Double,
    currentWeather: CurrentWeather?,
    centerNormX: Double,
    centerNormY: Double,
    viewWidthPx: Double,
    viewHeightPx: Double,
    worldSizePx: Double,
    lonToMercatorX: (Double) -> Double,
    latToMercatorY: (Double) -> Double,
    animateWindParticles: Boolean = true,
    modifier: Modifier = Modifier
) {
    val halfWNorm = if (worldSizePx > 0.0) (viewWidthPx / 2.0) / worldSizePx else 0.08
    val halfHNorm = if (worldSizePx > 0.0) (viewHeightPx / 2.0) / worldSizePx else 0.08
    val spanW = (halfWNorm * 2.0).coerceAtLeast(1e-4)
    val spanH = (halfHNorm * 2.0).coerceAtLeast(1e-4)

    val qCamX = ((centerNormX / (spanW * 0.28)).roundToInt())
    val qCamY = ((centerNormY / (spanH * 0.28)).roundToInt())
    val qZoomBucket = (kotlin.math.ln(worldSizePx.coerceAtLeast(1.0)) / 0.28).roundToInt()

    val overlaySnapshot = remember(grid, selectedLayer, qCamX, qCamY, qZoomBucket) {
        if (selectedLayer == RadarLayer.PRECIPITATION) {
            null
        } else {
            val padX = halfWNorm * 0.70
            val padY = halfHNorm * 0.70
            val minNX = centerNormX - halfWNorm - padX
            val maxNX = centerNormX + halfWNorm + padX
            val minNY = (centerNormY - halfHNorm - padY).coerceIn(0.02, 0.96)
            val maxNY = (centerNormY + halfHNorm + padY).coerceIn(minNY + 0.005, 0.98)
            buildViewportSnapshot(
                grid = grid,
                layer = selectedLayer,
                minNormX = minNX,
                maxNormX = maxNX,
                minNormY = minNY,
                maxNormY = maxNY,
                latToMercatorY = latToMercatorY
            )
        }
    }

    // 72 evenly distributed stratified particle anchors (9×8 lattice with subtle deterministic offset so no clumping)
    val particleSeeds = remember {
        val cols = 9
        val rows = 8
        ArrayList<WindParticleSeed>(cols * rows).apply {
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val idx = r * cols + c
                    val jx = (hash2d(c * 13 + 7, r * 17 + 3) - 0.5f) * 0.55f
                    val jy = (hash2d(c * 19 + 11, r * 23 + 5) - 0.5f) * 0.55f
                    val hx = ((c + 0.5f + jx) / cols).coerceIn(0.02f, 0.98f)
                    val hy = ((r + 0.5f + jy) / rows).coerceIn(0.02f, 0.98f)
                    val maxAge = 2.6f + hash2d(idx, 31) * 1.8f
                    val initFrac = (idx * 0.173f) % 1f
                    add(WindParticleSeed(hx, hy, maxAge, initFrac))
                }
            }
        }
    }

    // Mutable particle positions advected continuously in screen-normalized [0..1] space by real wind velocity
    val pX = remember(particleSeeds) { FloatArray(particleSeeds.size) { particleSeeds[it].homeX } }
    val pY = remember(particleSeeds) { FloatArray(particleSeeds.size) { particleSeeds[it].homeY } }
    val pAge = remember(particleSeeds) { FloatArray(particleSeeds.size) { particleSeeds[it].maxAgeSec * particleSeeds[it].initialAgeFrac } }
    val frameTick = remember { mutableFloatStateOf(0f) }

    val shouldRunWindAnim = selectedLayer == RadarLayer.WIND && animateWindParticles
    LaunchedEffect(shouldRunWindAnim, grid, centerNormX, centerNormY, worldSizePx, viewWidthPx, viewHeightPx) {
        if (!shouldRunWindAnim) return@LaunchedEffect
        val gridMinMercY = latToMercatorY(grid.maxLat)
        val gridMaxMercY = latToMercatorY(grid.minLat)
        val gridSpanMercY = (gridMaxMercY - gridMinMercY).coerceAtLeast(1e-6)
        val safeW = viewWidthPx.coerceAtLeast(1.0)
        val safeH = viewHeightPx.coerceAtLeast(1.0)
        val aspectXToY = (safeW / safeH).toFloat().coerceAtLeast(0.5f)

        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)

                    fun sampleNormVel(nx: Float, ny: Float): Pair<Double, Double> {
                        val worldX = centerNormX + (nx - 0.5) * safeW / worldSizePx
                        val worldY = (centerNormY + (ny - 0.5) * safeH / worldSizePx).coerceIn(0.02, 0.98)
                        val lat = mercatorYToLatLocal(worldY)
                        val lon = worldX * 360.0 - 180.0
                        return grid.sampleWindVectorSmooth(lat, lon, latToMercatorY, gridMinMercY, gridSpanMercY)
                    }

                    // Advect every particle along the true Open-Meteo vector field using RK2 midpoint integration.
                    // Speed is strictly proportional to real windSpeedKmh (calm air crawls, strong wind streams briskly).
                    val normSpeedPerKmh = 0.0029f // e.g., 10 km/h ~ 2.9%/s, 30 km/h ~ 8.7%/s, 60 km/h ~ 17.4%/s
                    for (i in particleSeeds.indices) {
                        val seed = particleSeeds[i]
                        pAge[i] += dt
                        val curX = pX[i]
                        val curY = pY[i]

                        val (vx1, vy1) = sampleNormVel(curX, curY)
                        val spd1 = hypot(vx1, vy1)
                        val stepX1 = (vx1.toFloat() * normSpeedPerKmh / aspectXToY) * dt
                        val stepY1 = (vy1.toFloat() * normSpeedPerKmh) * dt

                        val (vx2, vy2) = sampleNormVel(curX + stepX1 * 0.5f, curY + stepY1 * 0.5f)
                        val nextX = curX + (vx2.toFloat() * normSpeedPerKmh / aspectXToY) * dt
                        val nextY = curY + (vy2.toFloat() * normSpeedPerKmh) * dt

                        if (pAge[i] >= seed.maxAgeSec || nextX !in -0.04f..1.04f || nextY !in -0.04f..1.04f || spd1 < 0.05) {
                            pX[i] = seed.homeX
                            pY[i] = seed.homeY
                            pAge[i] = 0f
                        } else {
                            pX[i] = nextX
                            pY[i] = nextY
                        }
                    }
                    frameTick.floatValue += dt
                }
                lastNanos = frameNanos
            }
        }
    }

    // Crisp iOS-style circular white badge + clean shadowed city label paints
    val badgeFillPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.FILL
            setShadowLayer(8f, 0f, 3f, 0x55000000)
        }
    }
    val badgeActiveStrokePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF38BDF8.toInt()
            style = Paint.Style.STROKE
        }
    }
    val badgeTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val cityLabelStrokePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xDC06101D.toInt()
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val cityLabelFillPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val citySubLabelStrokePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xDC06101D.toInt()
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val citySubLabelFillPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE2F1FF.toInt()
            style = Paint.Style.FILL
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Subscribe to frameTick during wind animation so Canvas redraws smoothly every frame
        if (selectedLayer == RadarLayer.WIND) {
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTick.floatValue
        }

        val w = size.width
        val h = size.height

        val gridMinMercY = latToMercatorY(grid.maxLat)
        val gridMaxMercY = latToMercatorY(grid.minLat)
        val gridSpanMercY = (gridMaxMercY - gridMinMercY).coerceAtLeast(1e-6)

        fun projectX(lon: Double): Float {
            var d = lonToMercatorX(lon) - centerNormX
            if (d > 0.5) d -= 1.0
            if (d < -0.5) d += 1.0
            return (w / 2.0 + d * worldSizePx).toFloat()
        }

        fun projectY(lat: Double): Float {
            return (h / 2.0 + (latToMercatorY(lat) - centerNormY) * worldSizePx).toFloat()
        }

        // 1. Draw full-viewport edge-to-edge heatmap / color-scaled wind field / satellite clouds
        if (overlaySnapshot != null) {
            var dxStart = overlaySnapshot.minNormX - centerNormX
            if (dxStart > 0.5) dxStart -= 1.0
            if (dxStart < -0.5) dxStart += 1.0
            val dstLeft = (w / 2.0 + dxStart * worldSizePx).roundToInt()
            val dstWidth = ((overlaySnapshot.maxNormX - overlaySnapshot.minNormX) * worldSizePx).roundToInt().coerceAtLeast(1)
            val dstTop = (h / 2.0 + (overlaySnapshot.minNormY - centerNormY) * worldSizePx).roundToInt()
            val dstHeight = ((overlaySnapshot.maxNormY - overlaySnapshot.minNormY) * worldSizePx).roundToInt().coerceAtLeast(1)

            drawImage(
                image = overlaySnapshot.bitmap,
                dstOffset = IntOffset(dstLeft, dstTop),
                dstSize = IntSize(dstWidth, dstHeight),
                alpha = when (selectedLayer) {
                    RadarLayer.TEMPERATURE -> 0.42f
                    RadarLayer.CLOUDS -> 0.90f
                    RadarLayer.WIND -> 0.52f
                    RadarLayer.PRECIPITATION -> 0f
                },
                filterQuality = FilterQuality.Medium
            )
        }

        // Chrome-free safe-zone test so markers never hide under top pill, zoom buttons, or attribution
        fun isClearOfChrome(px: Float, py: Float, halfW: Float, halfH: Float): Boolean {
            if (px - halfW < 8.dp.toPx() || px + halfW > w - 8.dp.toPx()) return false
            if (py - halfH < 10.dp.toPx() || py + halfH > h - 10.dp.toPx()) return false
            if (px - halfW < 215.dp.toPx() && py - halfH < 52.dp.toPx()) return false
            if (px + halfW > w - 64.dp.toPx() && py - halfH < 176.dp.toPx()) return false
            if (px + halfW > w - 196.dp.toPx() && py + halfH > h - 36.dp.toPx()) return false
            return true
        }

        when (selectedLayer) {
            RadarLayer.WIND -> {
                fun sampleScreenWind(px: Float, py: Float): Pair<Double, Double> {
                    val worldX = centerNormX + (px - w / 2.0) / worldSizePx
                    val worldY = (centerNormY + (py - h / 2.0) / worldSizePx).coerceIn(0.02, 0.98)
                    val sLat = mercatorYToLatLocal(worldY)
                    val sLon = worldX * 360.0 - 180.0
                    return grid.sampleWindVectorSmooth(sLat, sLon, latToMercatorY, gridMinMercY, gridSpanMercY)
                }

                // Draw smooth curved wind particles tracing backward along real interpolated streamlines via RK2
                val trailSteps = 6
                val baseStepPx = 4.6.dp.toPx()
                val path = Path()
                for (i in particleSeeds.indices) {
                    val seed = particleSeeds[i]
                    val lifeFrac = (pAge[i] / seed.maxAgeSec).coerceIn(0f, 1f)
                    // Smooth fade in & out (keep high visibility when paused)
                    val fade = if (animateWindParticles) {
                        sin(lifeFrac * PI.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0.88f
                    }
                    if (fade < 0.04f) continue

                    val headX = pX[i] * w
                    val headY = pY[i] * h
                    val (hvx, hvy) = sampleScreenWind(headX, headY)
                    val headSpd = hypot(hvx, hvy)
                    if (headSpd < 0.4) continue

                    // Length scales cleanly with real wind speed (calm = short subtle dash, strong = long flowing ribbon)
                    val stepLen = (baseStepPx * (0.48f + (headSpd.toFloat() / 34f).coerceIn(0f, 1.05f)))
                        .coerceIn(2.0.dp.toPx(), 7.8.dp.toPx())

                    var bx = headX
                    var by = headY
                    path.reset()
                    path.moveTo(bx, by)
                    var avgSpd = headSpd

                    for (s in 0 until trailSteps) {
                        val (vx1, vy1) = sampleScreenWind(bx, by)
                        val sp1 = hypot(vx1, vy1)
                        if (sp1 < 0.3) break
                        val midX = bx - (vx1 / sp1).toFloat() * stepLen * 0.5f
                        val midY = by - (vy1 / sp1).toFloat() * stepLen * 0.5f

                        val (vx2, vy2) = sampleScreenWind(midX, midY)
                        val sp2 = hypot(vx2, vy2).coerceAtLeast(0.3)
                        avgSpd = avgSpd * 0.72 + sp2 * 0.28
                        bx -= (vx2 / sp2).toFloat() * stepLen
                        by -= (vy2 / sp2).toFloat() * stepLen
                        path.lineTo(bx, by)
                    }

                    val speedColor = windSpeedColor(avgSpd)
                    val intensityAlpha = (0.42f + (avgSpd.toFloat() / 42f).coerceIn(0f, 0.44f)) * fade

                    // Subtle dark backing stroke for readability over bright light-mode map tiles
                    drawPath(
                        path = path,
                        color = Color(0xFF06101D).copy(alpha = intensityAlpha * 0.35f),
                        style = Stroke(width = 3.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    // Main wind-speed-colored curved trail
                    drawPath(
                        path = path,
                        color = speedColor.copy(alpha = intensityAlpha * 0.85f),
                        style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    // Luminous inner white core so streaks pop cleanly against tinted wind wash
                    drawPath(
                        path = path,
                        color = Color.White.copy(alpha = intensityAlpha * 0.55f),
                        style = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // Crisp directional arrowhead chevron pointing where wind blows toward
                    val ux = (hvx / headSpd).toFloat()
                    val uy = (hvy / headSpd).toFloat()
                    val pxN = -uy
                    val pyN = ux
                    val arrowLen = (3.8.dp.toPx() + (headSpd.toFloat() / 55f).coerceIn(0f, 1.8f) * 1.dp.toPx())
                    val arrowW = arrowLen * 0.62f

                    val tip = Offset(headX + ux * 1.2.dp.toPx(), headY + uy * 1.2.dp.toPx())
                    val wingL = Offset(tip.x - ux * arrowLen + pxN * arrowW, tip.y - uy * arrowLen + pyN * arrowW)
                    val wingR = Offset(tip.x - ux * arrowLen - pxN * arrowW, tip.y - uy * arrowLen - pyN * arrowW)

                    drawLine(
                        color = Color.White.copy(alpha = (intensityAlpha * 1.05f).coerceAtMost(0.95f)),
                        start = wingL,
                        end = tip,
                        strokeWidth = 1.35.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White.copy(alpha = (intensityAlpha * 1.05f).coerceAtMost(0.95f)),
                        start = wingR,
                        end = tip,
                        strokeWidth = 1.35.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Interactive city markers showing wind speed + 8-point compass direction + flow arrow
                val placedBoxes = ArrayList<RectF>()
                cityLabelFillPaint.textSize = 10.2.dp.toPx()
                cityLabelStrokePaint.textSize = 10.2.dp.toPx()
                cityLabelStrokePaint.strokeWidth = 3.0.dp.toPx()
                citySubLabelFillPaint.textSize = 9.0.dp.toPx()
                citySubLabelStrokePaint.textSize = 9.0.dp.toPx()
                citySubLabelStrokePaint.strokeWidth = 2.6.dp.toPx()

                fun tryPlaceWindCityDot(
                    name: String,
                    speedKmh: Double,
                    directionFromDeg: Int,
                    px: Float,
                    py: Float,
                    isActive: Boolean
                ) {
                    val spdText = if (windUnit == WindUnit.MPH) {
                        "${(speedKmh * 0.621371).roundToInt()} mph"
                    } else {
                        "${speedKmh.roundToInt()} km/h"
                    }
                    val compass = windCompass8(directionFromDeg)
                    val line1 = name
                    val line2 = "$spdText $compass"
                    val tw = maxOf(
                        cityLabelFillPaint.measureText(line1),
                        citySubLabelFillPaint.measureText(line2)
                    )
                    val halfW = (tw / 2f).coerceAtLeast(22.dp.toPx())
                    val topClear = py - 12.dp.toPx()
                    val botClear = py + 34.dp.toPx()
                    if (!isClearOfChrome(px, (topClear + botClear) * 0.5f, halfW, 23.dp.toPx())) return
                    val rect = RectF(px - halfW - 6.dp.toPx(), topClear, px + halfW + 6.dp.toPx(), botClear)
                    if (placedBoxes.any { RectF.intersects(it, rect) }) return
                    placedBoxes.add(rect)

                    val bandColor = windSpeedColor(speedKmh)
                    val dotR = if (isActive) 6.5.dp.toPx() else 4.8.dp.toPx()

                    if (isActive) {
                        drawCircle(color = bandColor.copy(alpha = 0.36f), radius = 14.dp.toPx(), center = Offset(px, py))
                        drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 10.dp.toPx(), center = Offset(px, py), style = Stroke(width = 1.4.dp.toPx()))
                    }

                    // Small directional wind arrow emerging from the dot toward downwind direction
                    val toRad = Math.toRadians(directionFromDeg + 180.0)
                    val dx = sin(toRad).toFloat()
                    val dy = -cos(toRad).toFloat()
                    val arrowTip = Offset(px + dx * (dotR + 7.dp.toPx()), py + dy * (dotR + 7.dp.toPx()))
                    val arrowBase = Offset(px + dx * dotR, py + dy * dotR)
                    drawLine(
                        color = Color(0xFF06101D).copy(alpha = 0.65f),
                        start = arrowBase,
                        end = arrowTip,
                        strokeWidth = 3.0.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White,
                        start = arrowBase,
                        end = arrowTip,
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    val perpX = -dy
                    val perpY = dx
                    val aWing = 3.2.dp.toPx()
                    drawLine(
                        color = Color.White,
                        start = arrowTip,
                        end = Offset(arrowTip.x - dx * aWing + perpX * aWing * 0.65f, arrowTip.y - dy * aWing + perpY * aWing * 0.65f),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White,
                        start = arrowTip,
                        end = Offset(arrowTip.x - dx * aWing - perpX * aWing * 0.65f, arrowTip.y - dy * aWing - perpY * aWing * 0.65f),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    drawCircle(color = Color.Black.copy(alpha = 0.35f), radius = dotR + 1.2.dp.toPx(), center = Offset(px, py + 1.dp.toPx()))
                    drawCircle(color = Color.White, radius = dotR, center = Offset(px, py))
                    drawCircle(color = bandColor, radius = (dotR - 1.6.dp.toPx()).coerceAtLeast(2.dp.toPx()), center = Offset(px, py))

                    val native = drawContext.canvas.nativeCanvas
                    val labelY1 = py + dotR + 12.dp.toPx()
                    val labelY2 = labelY1 + 10.5.dp.toPx()
                    native.drawText(line1, px, labelY1, cityLabelStrokePaint)
                    native.drawText(line1, px, labelY1, cityLabelFillPaint)
                    native.drawText(line2, px, labelY2, citySubLabelStrokePaint)
                    native.drawText(line2, px, labelY2, citySubLabelFillPaint)
                }

                // Active / selected city ALWAYS drawn first
                if (currentWeather != null) {
                    tryPlaceWindCityDot(
                        name = activeCityName,
                        speedKmh = currentWeather.windSpeedKmh,
                        directionFromDeg = currentWeather.windDirectionDeg,
                        px = projectX(activeLon),
                        py = projectY(activeLat),
                        isActive = true
                    )
                }
                for (city in MAJOR_MAP_CITIES) {
                    if (city.name.equals(activeCityName, ignoreCase = true)) continue
                    val px = projectX(city.lon)
                    val py = projectY(city.lat)
                    if (px !in 0f..w || py !in 0f..h) continue
                    val (vx, vy) = grid.sampleWindVectorSmooth(city.lat, city.lon, latToMercatorY, gridMinMercY, gridSpanMercY)
                    val spd = hypot(vx, vy)
                    val dirFromDeg = (((Math.toDegrees(kotlin.math.atan2(vx, -vy)) - 180.0) % 360.0) + 360.0) % 360.0
                    tryPlaceWindCityDot(
                        name = city.name,
                        speedKmh = spd,
                        directionFromDeg = dirFromDeg.roundToInt() % 360,
                        px = px,
                        py = py,
                        isActive = false
                    )
                }
            }

            RadarLayer.TEMPERATURE, RadarLayer.CLOUDS -> {
                val placedBoxes = ArrayList<RectF>()
                badgeActiveStrokePaint.strokeWidth = 2.0.dp.toPx()
                cityLabelFillPaint.textSize = 10.5.dp.toPx()
                cityLabelStrokePaint.textSize = 10.5.dp.toPx()
                cityLabelStrokePaint.strokeWidth = 3.2.dp.toPx()

                fun tryPlaceCircularBadge(
                    badgeText: String,
                    cityLabel: String,
                    px: Float,
                    py: Float,
                    isActive: Boolean
                ) {
                    val radius = if (isActive) 15.5.dp.toPx() else 13.5.dp.toPx()
                    badgeTextPaint.textSize = if (isActive) 11.5.dp.toPx() else 10.dp.toPx()
                    val labelW = cityLabelFillPaint.measureText(cityLabel)
                    val halfW = (labelW / 2f).coerceAtLeast(radius)
                    val centerY = py
                    val boxTop = centerY - radius - 4.dp.toPx()
                    val boxBot = centerY + radius + 16.dp.toPx()
                    if (!isClearOfChrome(px, (boxTop + boxBot) * 0.5f, halfW, (boxBot - boxTop) * 0.5f)) return

                    val rect = RectF(px - halfW - 6.dp.toPx(), boxTop, px + halfW + 6.dp.toPx(), boxBot)
                    if (placedBoxes.any { RectF.intersects(it, rect) }) return
                    placedBoxes.add(rect)

                    val native = drawContext.canvas.nativeCanvas
                    native.drawCircle(px, centerY, radius, badgeFillPaint)
                    if (isActive) {
                        native.drawCircle(px, centerY, radius + 1.dp.toPx(), badgeActiveStrokePaint)
                    }
                    val valBaseline = centerY - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
                    native.drawText(badgeText, px, valBaseline, badgeTextPaint)

                    val nameY = centerY + radius + 11.5.dp.toPx()
                    native.drawText(cityLabel, px, nameY, cityLabelStrokePaint)
                    native.drawText(cityLabel, px, nameY, cityLabelFillPaint)
                }

                if (currentWeather != null) {
                    val badgeVal = if (selectedLayer == RadarLayer.TEMPERATURE) {
                        WeatherFormatter.formatTemp(currentWeather.temperatureC, tempUnit, includeUnit = false).replace("°", "")
                    } else {
                        "${currentWeather.cloudCoverPct}%"
                    }
                    tryPlaceCircularBadge(
                        badgeText = badgeVal,
                        cityLabel = activeCityName,
                        px = projectX(activeLon),
                        py = projectY(activeLat),
                        isActive = true
                    )
                }

                for (city in MAJOR_MAP_CITIES) {
                    if (city.name.equals(activeCityName, ignoreCase = true)) continue
                    val px = projectX(city.lon)
                    val py = projectY(city.lat)
                    if (px !in 0f..w || py !in 0f..h) continue

                    val badgeVal = if (selectedLayer == RadarLayer.TEMPERATURE) {
                        val tempC = grid.sampleTemperatureSmooth(city.lat, city.lon, latToMercatorY, gridMinMercY, gridSpanMercY)
                        WeatherFormatter.formatTemp(tempC, tempUnit, includeUnit = false).replace("°", "")
                    } else {
                        val pct = grid.sampleCloudCoverSmooth(city.lat, city.lon, latToMercatorY, gridMinMercY, gridSpanMercY)
                            .roundToInt()
                            .coerceIn(0, 100)
                        "$pct%"
                    }
                    tryPlaceCircularBadge(
                        badgeText = badgeVal,
                        cityLabel = city.name,
                        px = px,
                        py = py,
                        isActive = false
                    )
                }
            }

            RadarLayer.PRECIPITATION -> Unit
        }
    }
}

@Composable
fun RadarLayerLegend(
    selectedLayer: RadarLayer,
    tempUnit: TempUnit,
    windUnit: WindUnit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    if (selectedLayer == RadarLayer.WIND) {
        val bandColors = listOf(
            Color(0xFF7DD3FC), // 0–5 mph: Light blue
            Color(0xFF06B6D4), // 5–15 mph: Cyan
            Color(0xFF22C55E), // 15–25 mph: Green
            Color(0xFFFACC15), // 25–35 mph: Yellow
            Color(0xFFF97316), // 35–50 mph: Orange
            Color(0xFFE11D48)  // 50+ mph: Red-magenta
        )
        val bandLabels = if (windUnit == WindUnit.MPH) {
            listOf("0–5", "5–15", "15–25", "25–35", "35–50", "50+")
        } else {
            listOf("0–8", "8–24", "24–40", "40–56", "56–80", "80+")
        }
        androidx.compose.foundation.layout.Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            ) {
                bandColors.forEach { color ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .background(color)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                bandLabels.forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.onSkyPrimary.copy(alpha = 0.88f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Arrows show flow • Direction = where wind comes from",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.onSkySecondary.copy(alpha = 0.78f)
                )
                Text(
                    text = windUnit.symbol,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.onSkyPrimary.copy(alpha = 0.85f)
                )
            }
        }
        return
    }

    val (leftLabel, rightLabel, gradientColors) = when (selectedLayer) {
        RadarLayer.PRECIPITATION -> Triple(
            "Light",
            "Extreme",
            listOf(
                Color(0xFF38BDF8),
                Color(0xFF22C55E),
                Color(0xFFFACC15),
                Color(0xFFF97316),
                Color(0xFFEF4444),
                Color(0xFFA855F7)
            )
        )
        RadarLayer.CLOUDS -> Triple(
            "0% Clear",
            "100% Overcast",
            listOf(
                Color(0x331E3A5F),
                Color(0x88CBD5E1),
                Color(0xCCE2E8F0),
                Color(0xFFFFFFFF)
            )
        )
        RadarLayer.TEMPERATURE -> Triple(
            if (tempUnit == TempUnit.FAHRENHEIT) "-4°F" else "-20°C",
            if (tempUnit == TempUnit.FAHRENHEIT) "108°F" else "42°C",
            listOf(
                Color(0xFF5B4BDB),
                Color(0xFF3B6EF5),
                Color(0xFF4BA6FA),
                Color(0xFF74D2E8),
                Color(0xFFC8E6A4),
                Color(0xFFF7CE52),
                Color(0xFFF58B2E),
                Color(0xFFD62839)
            )
        )
        RadarLayer.WIND -> Triple("", "", emptyList()) // handled above
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(leftLabel, style = MaterialTheme.typography.labelSmall, color = palette.onSkySecondary.copy(alpha = 0.86f))
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp)
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Brush.horizontalGradient(colors = gradientColors))
        )
        Text(rightLabel, style = MaterialTheme.typography.labelSmall, color = palette.onSkySecondary.copy(alpha = 0.86f))
    }
}
