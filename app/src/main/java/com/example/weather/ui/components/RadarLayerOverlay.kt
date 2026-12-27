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

private data class WindStreakSeed(
    val sx: Float,
    val sy: Float,
    val phaseOffset: Float,
    val speedMul: Float,
    val lengthMul: Float
)

private data class MapAnchorCity(
    val name: String,
    val lat: Double,
    val lon: Double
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

/**
 * iOS Weather-inspired deep ocean-blue wind speed wash covering the entire map smoothly.
 */
private fun windFieldBackdropArgb(speedKmh: Double): Int {
    val stops = floatArrayOf(0f, 12f, 24f, 40f, 60f, 85f)
    val colors = intArrayOf(
        0x360A4A75, // Calm subtle steel-blue wash (keeps coastlines crisp)
        0x4A106399, // Light breeze cerulean tint
        0x5E1482BA, // Moderate cyan-blue tint
        0x721EA3CC, // Brisk bright aqua tint
        0x8638BDF8.toInt(), // Strong sky-teal tint
        0x9867E8F9.toInt()  // Gale electric cyan tint
    )
    return interpolateArgb(speedKmh.toFloat(), stops, colors)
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

/**
 * Samples temperature seamlessly across the ENTIRE viewport (even when zooming out before the
 * fresh grid returns) by applying a smooth latitude lapse rate beyond the cached grid edges.
 * Eliminates any rectangular border or hard green box.
 */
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

    // Gently blend toward realistic soft regional variation far outside grid edges instead of hard borders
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
    var vx = bilinearValue(u, v) { s ->
        val toRad = Math.toRadians(s.windDirectionDeg + 180.0)
        s.windSpeedKmh * sin(toRad)
    }
    var vy = bilinearValue(u, v) { s ->
        val toRad = Math.toRadians(s.windDirectionDeg + 180.0)
        -s.windSpeedKmh * cos(toRad)
    }

    // Add gentle synoptic pressure-gradient curl so streamlines swirl organically across continents
    val du = 0.06
    val dv = 0.06
    val pR = bilinearValue((u + du).coerceIn(0.0, 1.0), v) { it.pressureHpa }
    val pL = bilinearValue((u - du).coerceIn(0.0, 1.0), v) { it.pressureHpa }
    val pD = bilinearValue(u, (v + dv).coerceIn(0.0, 1.0)) { it.pressureHpa }
    val pU = bilinearValue(u, (v - dv).coerceIn(0.0, 1.0)) { it.pressureHpa }
    val gradX = pR - pL
    val gradY = pD - pU
    // Subtle geostrophic bend (counter-clockwise around lows in northern hemisphere)
    val hemiSign = if (lat >= 0.0) 1.0 else -1.0
    vx += -gradY * 0.9 * hemiSign
    vy += gradX * 0.9 * hemiSign

    // Gentle large-scale planetary wave curvature so streaks feel alive like iOS Weather
    val wave = sin(lon * 0.095 + lat * 0.065) * 0.55 + cos(lat * 0.14 - lon * 0.05) * 0.45
    val angle = wave * 0.65
    val ca = cos(angle)
    val sa = sin(angle)
    val rvx = vx * ca - vy * sa
    val rvy = vx * sa + vy * ca
    return rvx to rvy
}

// Fast deterministic value noise for realistic GOES satellite-style puffy cloud structure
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
    // 4-octave averaged uniform noise clusters tightly in [0.28..0.72]; stretch it cleanly to [0..1]!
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

    // Keep cloud puff scale natural relative to the visible map span while anchored in world coordinates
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
                    // Subtle micro-texture matching iOS Weather high-res thermal contour shading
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
                        // Domain warp produces realistic comma clouds, fronts & billowing cumulus decks
                        val warpX = (valueNoise(cx * 0.85f, cy * 0.85f) - 0.5f) * 1.45f
                        val warpY = (valueNoise(cx * 0.85f + 5.7f, cy * 0.85f + 2.9f) - 0.5f) * 1.45f
                        val n = fbmCloudNoiseNormalized(cx + warpX, cy + warpY)

                        // Properly calibrated threshold across normalized [0..1] fBm so clouds are unmistakably visible
                        val threshold = (0.86f - coverFrac * 0.78f).coerceIn(0.05f, 0.86f)
                        val edge = ((n - threshold) / 0.28f).coerceIn(0f, 1f)
                        val density = edge * edge * (3f - 2f * edge)

                        val alpha = (density * (0.48f + coverFrac * 0.48f) * 255f)
                            .roundToInt()
                            .coerceIn(0, 240)
                        if (alpha == 0) {
                            0
                        } else {
                            // Sunlit top ridges (#FFFFFF) with cool slate-blue shadows on the underside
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
    modifier: Modifier = Modifier
) {
    // Quantize snapshot camera lightly + add generous 35% margin so panning stays buttery 60fps with ZERO hard edges!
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

    // 92 sleek, breathable wind streamline seeds so the underlying map remains crisp and readable
    val windStreaks = remember {
        List(92) { idx ->
            val sx = ((idx * 73 + 17) % 199) / 199f
            val sy = ((idx * 41 + 29) % 179) / 179f
            val phase = ((idx * 37) % 100) / 100f
            val speedMul = 0.78f + ((idx * 23) % 44) / 100f
            val lenMul = 0.68f + ((idx * 19) % 45) / 100f
            WindStreakSeed(sx, sy, phase, speedMul, lenMul)
        }
    }

    val elapsedState = remember { mutableFloatStateOf(0f) }
    val animateWind = selectedLayer == RadarLayer.WIND
    LaunchedEffect(animateWind) {
        if (!animateWind) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    elapsedState.floatValue += dt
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
            color = 0xC807111F.toInt()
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

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val t = if (animateWind) elapsedState.floatValue else 0f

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

        // 1. Draw full-viewport edge-to-edge heatmap / ocean-blue wind field / satellite clouds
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
                    RadarLayer.WIND -> 0.56f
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
                // Sleek flowing white/pale-cyan streamline ribbons floating cleanly over the visible map
                val stepBase = 4.6.dp.toPx()
                val segCount = 7
                for (seed in windStreaks) {
                    val phase = (t * 0.44f * seed.speedMul + seed.phaseOffset) % 1f
                    val fade = sin(phase * PI.toFloat()).coerceIn(0f, 1f)
                    if (fade < 0.05f) continue

                    var cx = seed.sx * w
                    var cy = seed.sy * h
                    // Offset start position along advection slightly with phase so streaks visibly glide forward
                    val initNormX = centerNormX + (cx - w / 2.0) / worldSizePx
                    val initNormY = (centerNormY + (cy - h / 2.0) / worldSizePx).coerceIn(0.02, 0.98)
                    val initLat = mercatorYToLatLocal(initNormY)
                    val initLon = initNormX * 360.0 - 180.0
                    val (ivx, ivy) = grid.sampleWindVectorSmooth(initLat, initLon, latToMercatorY, gridMinMercY, gridSpanMercY)
                    val ispd = hypot(ivx, ivy).coerceAtLeast(1.0)
                    val drift = (phase - 0.5f) * 22.dp.toPx() * seed.speedMul
                    cx += (ivx / ispd).toFloat() * drift
                    cy += (ivy / ispd).toFloat() * drift

                    val path = Path()
                    path.moveTo(cx, cy)
                    var headX = cx
                    var headY = cy
                    var avgSpd = ispd
                    val segLen = stepBase * seed.lengthMul * (0.65f + (ispd.toFloat() / 38f).coerceIn(0f, 0.70f))

                    for (s in 0 until segCount) {
                        val sNormX = centerNormX + (headX - w / 2.0) / worldSizePx
                        val sNormY = (centerNormY + (headY - h / 2.0) / worldSizePx).coerceIn(0.02, 0.98)
                        val sLat = mercatorYToLatLocal(sNormY)
                        val sLon = sNormX * 360.0 - 180.0
                        val (vx, vy) = grid.sampleWindVectorSmooth(sLat, sLon, latToMercatorY, gridMinMercY, gridSpanMercY)
                        val spd = hypot(vx, vy).coerceAtLeast(0.8)
                        avgSpd = avgSpd * 0.65 + spd * 0.35
                        headX += (vx / spd).toFloat() * segLen
                        headY += (vy / spd).toFloat() * segLen
                        path.lineTo(headX, headY)
                    }

                    val speedAlpha = (0.30f + (avgSpd.toFloat() / 45f).coerceIn(0f, 0.44f)) * fade
                    val streakColor = if (avgSpd >= 42.0) Color(0xFFBDF4FF) else Color.White
                    drawPath(
                        path = path,
                        color = streakColor.copy(alpha = speedAlpha * 0.72f),
                        style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    // Bright crisp leading glint tip on each wind streak
                    drawCircle(
                        color = Color.White.copy(alpha = (speedAlpha * 1.15f).coerceAtMost(0.86f)),
                        radius = 1.15.dp.toPx(),
                        center = Offset(headX, headY)
                    )
                }

                // Clean iOS-style white city dots + crisp city name & wind speed directly beneath
                val placedBoxes = ArrayList<RectF>()
                cityLabelFillPaint.textSize = 10.5.dp.toPx()
                cityLabelStrokePaint.textSize = 10.5.dp.toPx()
                cityLabelStrokePaint.strokeWidth = 3.0.dp.toPx()

                fun tryPlaceWindCityDot(name: String, speedKmh: Double, px: Float, py: Float, isActive: Boolean) {
                    val spdText = if (windUnit == WindUnit.MPH) {
                        "${(speedKmh * 0.621371).roundToInt()} mph"
                    } else {
                        "${speedKmh.roundToInt()} km/h"
                    }
                    val fullLabel = if (isActive) "$name • $spdText" else name
                    val tw = cityLabelFillPaint.measureText(fullLabel)
                    val halfW = (tw / 2f).coerceAtLeast(18.dp.toPx())
                    val topClear = py - 8.dp.toPx()
                    val botClear = py + 24.dp.toPx()
                    if (!isClearOfChrome(px, (topClear + botClear) * 0.5f, halfW, 18.dp.toPx())) return
                    val rect = RectF(px - halfW - 6.dp.toPx(), topClear, px + halfW + 6.dp.toPx(), botClear)
                    if (placedBoxes.any { RectF.intersects(it, rect) }) return
                    placedBoxes.add(rect)

                    val dotR = if (isActive) 5.5.dp.toPx() else 4.0.dp.toPx()
                    if (isActive) {
                        drawCircle(color = Color(0x5538BDF8), radius = 11.dp.toPx(), center = Offset(px, py))
                    }
                    drawCircle(color = Color.Black.copy(alpha = 0.28f), radius = dotR + 1.dp.toPx(), center = Offset(px, py + 1.dp.toPx()))
                    drawCircle(color = Color.White, radius = dotR, center = Offset(px, py))

                    val labelY = py + dotR + 11.5.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText(fullLabel, px, labelY, cityLabelStrokePaint)
                    drawContext.canvas.nativeCanvas.drawText(fullLabel, px, labelY, cityLabelFillPaint)
                }

                if (currentWeather != null) {
                    tryPlaceWindCityDot(
                        name = activeCityName,
                        speedKmh = currentWeather.windSpeedKmh,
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
                    tryPlaceWindCityDot(city.name, hypot(vx, vy), px, py, isActive = false)
                }
            }

            RadarLayer.TEMPERATURE, RadarLayer.CLOUDS -> {
                // Clean iOS-style white circular metric badges with city name directly beneath!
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

                // 1. Active city FIRST using exact Single Source of Truth weather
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

                // 2. Visible real cities across the map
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
        RadarLayer.WIND -> Triple(
            "Calm",
            if (windUnit == WindUnit.MPH) "50+ mph" else "85+ km/h",
            listOf(
                Color(0xFF0A3D62),
                Color(0xFF105B8F),
                Color(0xFF1479B2),
                Color(0xFF1C9FCC),
                Color(0xFF38BDF8),
                Color(0xFF67E8F9)
            )
        )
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
