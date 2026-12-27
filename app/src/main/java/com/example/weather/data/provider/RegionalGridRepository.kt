package com.example.weather.data.provider

import com.example.weather.model.RegionalWeatherGrid
import com.example.weather.model.RegionalWeatherSample
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

/**
 * Fetches real multi-point regional weather samples from Open-Meteo's batch forecast endpoint
 * in a single HTTP request, distributed uniformly in Web Mercator space so wide-area maps
 * (countries/continents) stay geographically aligned with zero latitude warping.
 */
object RegionalGridRepository {
    private const val GRID_ROWS = 4
    private const val GRID_COLS = 5
    private const val CACHE_TTL_MS = 10 * 60_000L
    private const val MAX_CACHE_ENTRIES = 20

    private val cache = LinkedHashMap<String, RegionalWeatherGrid>(MAX_CACHE_ENTRIES, 0.75f, true)

    private fun latToMercatorY(lat: Double): Double {
        val clamped = lat.coerceIn(-78.0, 78.0)
        return (1.0 - asinh(tan(Math.toRadians(clamped))) / PI) / 2.0
    }

    private fun mercatorYToLat(normY: Double): Double {
        val n = PI - 2.0 * PI * normY.coerceIn(0.0, 1.0)
        return Math.toDegrees(atan(sinh(n)))
    }

    private fun buildCacheKey(minLat: Double, maxLat: Double, minLon: Double, maxLon: Double): String {
        val spanLat = (maxLat - minLat).coerceAtLeast(0.5)
        val step = when {
            spanLat >= 24.0 -> 3.0
            spanLat >= 10.0 -> 1.5
            spanLat >= 4.0 -> 0.75
            else -> 0.35
        }
        fun q(v: Double) = ((v / step).roundToInt() * step)
        return String.format(Locale.US, "%.2f_%.2f_%.2f_%.2f", q(minLat), q(maxLat), q(minLon), q(maxLon))
    }

    suspend fun fetchGrid(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double
    ): Result<RegionalWeatherGrid> = withContext(Dispatchers.IO) {
        val safeMinLat = minLat.coerceIn(-66.0, 70.0)
        val safeMaxLat = maxLat.coerceIn(safeMinLat + 0.5, 74.0)
        val spanLon = (maxLon - minLon).coerceIn(0.5, 165.0)
        val safeMinLon = minLon.coerceIn(-179.9, 179.9)
        val safeMaxLon = safeMinLon + spanLon

        val key = buildCacheKey(safeMinLat, safeMaxLat, safeMinLon, safeMaxLon)
        synchronized(cache) {
            val cached = cache[key]
            if (cached != null && cached.isFresh(maxAgeMs = CACHE_TTL_MS)) {
                return@withContext Result.success(cached)
            }
        }

        // Pad bounds slightly in Web Mercator Y and longitude so edges stay seamless during pans.
        val minMercY = latToMercatorY(safeMaxLat)
        val maxMercY = latToMercatorY(safeMinLat)
        val padMercY = (maxMercY - minMercY) * 0.20
        val gridMinMercY = (minMercY - padMercY).coerceIn(0.06, 0.92)
        val gridMaxMercY = (maxMercY + padMercY).coerceIn(gridMinMercY + 0.008, 0.94)
        val gridMaxLat = mercatorYToLat(gridMinMercY).coerceIn(-68.0, 78.0)
        val gridMinLat = mercatorYToLat(gridMaxMercY).coerceIn(-68.0, gridMaxLat - 0.5)

        val padLon = (safeMaxLon - safeMinLon) * 0.20
        val gridMinLon = safeMinLon - padLon
        val gridMaxLon = safeMaxLon + padLon

        val lats = ArrayList<String>(GRID_ROWS * GRID_COLS)
        val lons = ArrayList<String>(GRID_ROWS * GRID_COLS)
        val reqCoords = ArrayList<Pair<Double, Double>>(GRID_ROWS * GRID_COLS)

        // Row 0 = north (gridMinMercY), Row GRID_ROWS-1 = south (gridMaxMercY), uniform in Mercator screen Y
        for (r in 0 until GRID_ROWS) {
            val fracY = r.toDouble() / (GRID_ROWS - 1)
            val lat = mercatorYToLat(gridMinMercY + fracY * (gridMaxMercY - gridMinMercY)).coerceIn(-68.0, 78.0)
            for (c in 0 until GRID_COLS) {
                val fracX = c.toDouble() / (GRID_COLS - 1)
                val rawLon = gridMinLon + fracX * (gridMaxLon - gridMinLon)
                val wrappedLon = ((((rawLon + 180.0) % 360.0) + 360.0) % 360.0) - 180.0
                lats.add(String.format(Locale.US, "%.2f", lat))
                lons.add(String.format(Locale.US, "%.2f", wrappedLon))
                reqCoords.add(lat to rawLon)
            }
        }

        try {
            val responses = NetworkClientFactory.forecastApi.getBatchCurrent(
                latitudes = lats.joinToString(","),
                longitudes = lons.joinToString(",")
            )
            val samples = reqCoords.mapIndexed { idx, (reqLat, reqLon) ->
                val dto = responses.getOrNull(idx)?.current
                RegionalWeatherSample(
                    latitude = reqLat,
                    longitude = reqLon,
                    temperatureC = dto?.temperature2m ?: 0.0,
                    cloudCoverPct = (dto?.cloudCover ?: 0).coerceIn(0, 100),
                    windSpeedKmh = (dto?.windSpeed10m ?: 0.0).coerceAtLeast(0.0),
                    windDirectionDeg = ((dto?.windDirection10m ?: 0) % 360 + 360) % 360,
                    pressureHpa = dto?.pressureMsl ?: 1013.0,
                    windGustsKmh = dto?.windGusts10m?.coerceAtLeast(0.0)
                )
            }
            val grid = RegionalWeatherGrid(
                rows = GRID_ROWS,
                cols = GRID_COLS,
                minLat = gridMinLat,
                maxLat = gridMaxLat,
                minLon = gridMinLon,
                maxLon = gridMaxLon,
                samples = samples,
                fetchedAtMillis = System.currentTimeMillis()
            )
            synchronized(cache) {
                cache[key] = grid
                while (cache.size > MAX_CACHE_ENTRIES) {
                    val eldest = cache.entries.firstOrNull()?.key ?: break
                    cache.remove(eldest)
                }
            }
            Result.success(grid)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
