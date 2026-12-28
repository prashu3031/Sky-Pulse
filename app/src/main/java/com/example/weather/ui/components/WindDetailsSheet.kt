package com.example.weather.ui.components

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.data.provider.NetworkClientFactory
import com.example.weather.model.WeatherBundle
import com.example.weather.model.WeatherFormatter
import com.example.weather.model.WindUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class HourlyWindForecastItem(
    val timeIso: String,
    val speedKmh: Double,
    val directionDeg: Int,
    val gustsKmh: Double? = null
)

data class WindLocationDetail(
    val locationName: String,
    val subtitle: String? = null,
    val latitude: Double,
    val longitude: Double,
    val isActiveCity: Boolean,
    val currentSpeedKmh: Double,
    val currentDirectionDeg: Int,
    val currentGustsKmh: Double? = null,
    val expectedMaxSpeedKmh: Double? = null,
    val hourlyForecast: List<HourlyWindForecastItem> = emptyList(),
    val isObserved: Boolean = false,
    val sourceLabel: String = "",
    val isLoadingDetails: Boolean = false,
    val isResolvingPlaceName: Boolean = false,
    val detailError: String? = null,
    val requestId: Long = 0L
)

object WindPointRepository {
    private const val CACHE_TTL_MS = 5 * 60_000L
    private const val MAX_ENTRIES = 24

    private data class CachedWindPoint(
        val fetchedAtMillis: Long,
        val currentSpeedKmh: Double,
        val currentDirectionDeg: Int,
        val currentGustsKmh: Double?,
        val expectedMaxSpeedKmh: Double?,
        val hourly: List<HourlyWindForecastItem>
    )

    private val cache = LinkedHashMap<String, CachedWindPoint>(MAX_ENTRIES, 0.75f, true)
    private val geocodeCache = LinkedHashMap<String, Pair<String, String>>(MAX_ENTRIES, 0.75f, true)

    private fun key(lat: Double, lon: Double): String =
        String.format(Locale.US, "%.2f_%.2f", lat, lon)

    /**
     * Resolves arbitrary tapped map coordinates to a readable place name and region subtitle
     * using the device Geocoder with a small in-memory cache. Returns null if unavailable (e.g. open water or offline).
     */
    @Suppress("DEPRECATION")
    suspend fun reverseGeocodeLocation(
        context: Context,
        lat: Double,
        lon: Double
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        val k = key(lat, lon)
        synchronized(geocodeCache) {
            geocodeCache[k]?.let { return@withContext it }
        }
        if (!Geocoder.isPresent()) return@withContext null

        val address: Address = runCatching {
            val geocoder = Geocoder(context.applicationContext, Locale.getDefault())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    runCatching {
                        geocoder.getFromLocation(lat, lon, 1) { results ->
                            if (cont.isActive) cont.resume(results.firstOrNull())
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            } else {
                geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
            }
        }.getOrNull() ?: return@withContext null

        fun cleanPart(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            // Skip raw street numbers or pure coordinate-like tokens
            if (trimmed.all { it.isDigit() || it == '-' || it == '+' || it == '.' || it == ',' || it == ' ' }) return null
            return trimmed
        }

        val primary = cleanPart(address.locality)
            ?: cleanPart(address.subAdminArea)
            ?: cleanPart(address.adminArea)
            ?: cleanPart(address.featureName)
            ?: cleanPart(address.countryName)
            ?: return@withContext null

        val regionParts = listOfNotNull(
            cleanPart(address.adminArea),
            cleanPart(address.countryName)
        ).filterNot { it.equals(primary, ignoreCase = true) }
            .distinctBy { it.lowercase(Locale.ROOT) }

        val resolved = primary to regionParts.joinToString(", ")
        synchronized(geocodeCache) {
            geocodeCache[k] = resolved
            while (geocodeCache.size > MAX_ENTRIES) {
                val eldest = geocodeCache.entries.firstOrNull()?.key ?: break
                geocodeCache.remove(eldest)
            }
        }
        resolved
    }

    suspend fun fetchPointWind(
        locationName: String,
        lat: Double,
        lon: Double,
        fallbackSpeedKmh: Double,
        fallbackDirectionDeg: Int,
        fallbackGustsKmh: Double?
    ): Result<WindLocationDetail> = withContext(Dispatchers.IO) {
        val k = key(lat, lon)
        val now = System.currentTimeMillis()
        synchronized(cache) {
            val cached = cache[k]
            if (cached != null && now - cached.fetchedAtMillis <= CACHE_TTL_MS) {
                return@withContext Result.success(
                    WindLocationDetail(
                        locationName = locationName,
                        latitude = lat,
                        longitude = lon,
                        isActiveCity = false,
                        currentSpeedKmh = cached.currentSpeedKmh,
                        currentDirectionDeg = cached.currentDirectionDeg,
                        currentGustsKmh = cached.currentGustsKmh,
                        expectedMaxSpeedKmh = cached.expectedMaxSpeedKmh,
                        hourlyForecast = cached.hourly,
                        isObserved = false,
                        sourceLabel = "",
                        isLoadingDetails = false
                    )
                )
            }
        }

        try {
            val resp = NetworkClientFactory.forecastApi.getPointWindForecast(
                latitude = lat,
                longitude = lon
            )
            val cur = resp.current
            val hourlyDto = resp.hourly
            val hourlyItems = if (hourlyDto != null) {
                hourlyDto.time.indices.mapNotNull { idx ->
                    val iso = hourlyDto.time.getOrNull(idx) ?: return@mapNotNull null
                    val spd = hourlyDto.windSpeed10m.getOrNull(idx) ?: return@mapNotNull null
                    val dir = hourlyDto.windDirection10m.getOrNull(idx) ?: 0
                    val gust = hourlyDto.windGusts10m.getOrNull(idx)
                    HourlyWindForecastItem(
                        timeIso = iso,
                        speedKmh = spd.coerceAtLeast(0.0),
                        directionDeg = ((dir % 360) + 360) % 360,
                        gustsKmh = gust?.coerceAtLeast(0.0)
                    )
                }
            } else {
                emptyList()
            }

            val dailyMax = resp.daily?.windSpeed10mMax?.firstOrNull()
            val hourlyMax = hourlyItems.maxOfOrNull { it.speedKmh }
            val expectedMax = dailyMax?.coerceAtLeast(hourlyMax ?: 0.0) ?: hourlyMax

            val resolvedSpeed = cur?.windSpeed10m?.coerceAtLeast(0.0) ?: fallbackSpeedKmh
            val resolvedDir = ((cur?.windDirection10m ?: fallbackDirectionDeg) % 360 + 360) % 360
            val resolvedGust = cur?.windGusts10m?.coerceAtLeast(0.0) ?: fallbackGustsKmh

            val entry = CachedWindPoint(
                fetchedAtMillis = now,
                currentSpeedKmh = resolvedSpeed,
                currentDirectionDeg = resolvedDir,
                currentGustsKmh = resolvedGust,
                expectedMaxSpeedKmh = expectedMax,
                hourly = hourlyItems
            )
            synchronized(cache) {
                cache[k] = entry
                while (cache.size > MAX_ENTRIES) {
                    val eldest = cache.entries.firstOrNull()?.key ?: break
                    cache.remove(eldest)
                }
            }

            Result.success(
                WindLocationDetail(
                    locationName = locationName,
                    latitude = lat,
                    longitude = lon,
                    isActiveCity = false,
                    currentSpeedKmh = resolvedSpeed,
                    currentDirectionDeg = resolvedDir,
                    currentGustsKmh = resolvedGust,
                    expectedMaxSpeedKmh = expectedMax,
                    hourlyForecast = hourlyItems,
                    isObserved = false,
                    sourceLabel = "",
                    isLoadingDetails = false
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun fromWeatherBundle(
        bundle: WeatherBundle,
        isActiveCity: Boolean
    ): WindLocationDetail {
        val cur = bundle.current
        val hourlyItems = bundle.hourly.take(24).map { h ->
            HourlyWindForecastItem(
                timeIso = h.timeIso,
                speedKmh = h.windSpeedKmh.coerceAtLeast(0.0),
                directionDeg = ((h.windDirectionDeg % 360) + 360) % 360,
                gustsKmh = null
            )
        }
        val dailyMax = bundle.daily.firstOrNull()?.windSpeedMaxKmh
        val hourlyMax = hourlyItems.maxOfOrNull { it.speedKmh }
        val expectedMax = listOfNotNull(dailyMax, hourlyMax, cur.windSpeedKmh).maxOrNull()
        return WindLocationDetail(
            locationName = bundle.location.name,
            subtitle = bundle.location.subtitle.takeIf { it.isNotBlank() },
            latitude = bundle.location.latitude,
            longitude = bundle.location.longitude,
            isActiveCity = isActiveCity,
            currentSpeedKmh = cur.windSpeedKmh.coerceAtLeast(0.0),
            currentDirectionDeg = ((cur.windDirectionDeg % 360) + 360) % 360,
            currentGustsKmh = cur.windGustsKmh.takeIf { it > 0.0 },
            expectedMaxSpeedKmh = expectedMax,
            hourlyForecast = hourlyItems,
            isObserved = false,
            sourceLabel = "",
            isLoadingDetails = false
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WindDetailsBottomSheet(
    detail: WindLocationDetail,
    windUnit: WindUnit,
    use24Hour: Boolean,
    onDismiss: () -> Unit
) {
    val palette = LocalSkyPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetBg = if (palette.isLightSurface) Color(0xF5F6FAFF) else Color(0xE80D2038)
    val tileBg = if (palette.isLightSurface) Color(0x140F172A) else Color(0x28FFFFFF)
    val borderColor = if (palette.isLightSurface) Color(0x1F0F172A) else Color(0x38FFFFFF)
    val bandColor = windSpeedColor(detail.currentSpeedKmh)
    val compass = windCompass8(detail.currentDirectionDeg)
    val conditionDesc = windConditionDescription(detail.currentSpeedKmh)
    val coordsLabel = remember(detail.latitude, detail.longitude) {
        val ns = if (detail.latitude >= 0) "N" else "S"
        val ew = if (detail.longitude >= 0) "E" else "W"
        String.format(
            Locale.US,
            "%.2f°%s, %.2f°%s",
            kotlin.math.abs(detail.latitude),
            ns,
            kotlin.math.abs(detail.longitude),
            ew
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = palette.onSkyPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.onSkySecondary.copy(alpha = 0.35f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .testTag("wind_details_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = bandColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = detail.locationName,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = palette.onSkyPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (detail.isActiveCity) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x3338BDF8))
                                    .border(0.8.dp, Color(0x8838BDF8), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Selected",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.onSkyPrimary
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    val locationMeta = remember(detail.subtitle, detail.isResolvingPlaceName, coordsLabel) {
                        when {
                            detail.isResolvingPlaceName -> "Finding place name… • $coordsLabel"
                            !detail.subtitle.isNullOrBlank() -> "${detail.subtitle} • $coordsLabel"
                            else -> coordsLabel
                        }
                    }
                    Text(
                        text = locationMeta,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.onSkySecondary.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("wind_details_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close wind details",
                        tint = palette.onSkyPrimary.copy(alpha = 0.85f)
                    )
                }
            }

            if (detail.isLoadingDetails && detail.sourceLabel.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(tileBg)
                        .border(0.8.dp, borderColor, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF93C5FD))
                    )
                    Text(
                        text = detail.sourceLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = palette.onSkyPrimary.copy(alpha = 0.90f)
                    )
                }
            }

            // Main Hero Wind Speed & Compass Dial
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(tileBg)
                    .border(0.9.dp, borderColor, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "CURRENT WIND",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp
                        ),
                        color = palette.onSkySecondary.copy(alpha = 0.78f)
                    )
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = WeatherFormatter.formatWindValueOnly(detail.currentSpeedKmh, windUnit).toString(),
                            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.onSkyPrimary
                        )
                        Text(
                            text = windUnit.symbol,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                            color = palette.onSkySecondary.copy(alpha = 0.85f),
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(bandColor)
                        )
                        Text(
                            text = conditionDesc,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.onSkyPrimary
                        )
                    }
                    Text(
                        text = "From $compass (${detail.currentDirectionDeg}°)",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onSkySecondary.copy(alpha = 0.88f)
                    )
                }

                Spacer(Modifier.width(12.dp))

                WindCompassDial(
                    directionFromDeg = detail.currentDirectionDeg,
                    accentColor = bandColor,
                    isLightSurface = palette.isLightSurface,
                    modifier = Modifier.size(106.dp)
                )
            }

            // Direction convention note
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Explore,
                    contentDescription = null,
                    tint = palette.onSkySecondary.copy(alpha = 0.78f),
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Direction indicates where wind comes from; arrow points downwind.",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.onSkySecondary.copy(alpha = 0.82f)
                )
            }

            // Gusts & Max Expected Wind Speed tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WindStatTile(
                    label = "Wind Gusts",
                    value = detail.currentGustsKmh?.let { WeatherFormatter.formatWind(it, windUnit) } ?: "—",
                    subLabel = if (detail.currentGustsKmh != null) "Current peak gusts" else "Not reported",
                    accentColor = detail.currentGustsKmh?.let { windSpeedColor(it) } ?: bandColor,
                    tileBg = tileBg,
                    borderColor = borderColor,
                    modifier = Modifier.weight(1f)
                )
                WindStatTile(
                    label = "Expected Max",
                    value = detail.expectedMaxSpeedKmh?.let { WeatherFormatter.formatWind(it, windUnit) } ?: "—",
                    subLabel = if (detail.expectedMaxSpeedKmh != null) "Forecast peak speed" else "Loading forecast",
                    accentColor = detail.expectedMaxSpeedKmh?.let { windSpeedColor(it) } ?: bandColor,
                    tileBg = tileBg,
                    borderColor = borderColor,
                    modifier = Modifier.weight(1f)
                )
            }

            // Hourly Wind Forecast section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(tileBg)
                    .border(0.9.dp, borderColor, RoundedCornerShape(20.dp))
                    .padding(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Air,
                            contentDescription = null,
                            tint = palette.onSkyPrimary.copy(alpha = 0.88f),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Hourly Wind Forecast",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.onSkyPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (palette.isLightSurface) Color(0x1F0284C7) else Color(0x2838BDF8))
                            .border(
                                0.7.dp,
                                if (palette.isLightSurface) Color(0x440284C7) else Color(0x5538BDF8),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "FORECAST",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp
                            ),
                            color = if (palette.isLightSurface) Color(0xFF0369A1) else Color(0xFFBAE6FD)
                        )
                    }
                }

                when {
                    detail.isLoadingDetails && detail.hourlyForecast.isEmpty() -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 18.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = palette.onSkyPrimary
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Loading hourly wind forecast…",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onSkySecondary.copy(alpha = 0.85f)
                            )
                        }
                    }
                    detail.hourlyForecast.isEmpty() -> {
                        Text(
                            text = detail.detailError
                                ?: "Detailed gusts & hourly forecast are temporarily unavailable offline. Showing interpolated grid wind above.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.82f),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                    else -> {
                        val chartItems = detail.hourlyForecast.take(18)
                        val maxScaleKmh = remember(chartItems) {
                            val peak = chartItems.maxOfOrNull { maxOf(it.speedKmh, it.gustsKmh ?: 0.0) } ?: 20.0
                            peak.coerceAtLeast(16.0)
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(chartItems, key = { it.timeIso }) { item ->
                                HourlyWindBarColumn(
                                    item = item,
                                    maxScaleKmh = maxScaleKmh,
                                    windUnit = windUnit,
                                    use24Hour = use24Hour
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WindStatTile(
    label: String,
    value: String,
    subLabel: String,
    accentColor: Color,
    tileBg: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(tileBg)
            .border(0.8.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.onSkySecondary.copy(alpha = 0.80f)
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = palette.onSkyPrimary
        )
        Text(
            text = subLabel,
            style = MaterialTheme.typography.labelSmall,
            color = palette.onSkySecondary.copy(alpha = 0.68f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HourlyWindBarColumn(
    item: HourlyWindForecastItem,
    maxScaleKmh: Double,
    windUnit: WindUnit,
    use24Hour: Boolean
) {
    val palette = LocalSkyPalette.current
    val barColor = windSpeedColor(item.speedKmh)
    val speedFrac = (item.speedKmh / maxScaleKmh).toFloat().coerceIn(0.08f, 1f)
    val gustFrac = item.gustsKmh?.let { (it / maxScaleKmh).toFloat().coerceIn(speedFrac, 1f) }
    val spdText = WeatherFormatter.formatWindValueOnly(item.speedKmh, windUnit).toString()
    val compass = windCompass8(item.directionDeg)
    val hourText = WeatherFormatter.formatIsoHourShort(item.timeIso, use24Hour)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(42.dp)
    ) {
        Text(
            text = spdText,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = palette.onSkyPrimary
        )
        Spacer(Modifier.height(2.dp))
        // Mini directional flow arrow (points where wind blows toward)
        Canvas(modifier = Modifier.size(14.dp)) {
            val rad = Math.toRadians(item.directionDeg + 180.0)
            val dx = sin(rad).toFloat()
            val dy = -cos(rad).toFloat()
            val cx = size.width / 2f
            val cy = size.height / 2f
            val len = size.minDimension * 0.36f
            val tip = Offset(cx + dx * len, cy + dy * len)
            val tail = Offset(cx - dx * len, cy - dy * len)
            drawLine(
                color = barColor,
                start = tail,
                end = tip,
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
            val perpX = -dy
            val perpY = dx
            val wingLen = len * 0.65f
            drawLine(
                color = barColor,
                start = tip,
                end = Offset(tip.x - dx * wingLen + perpX * wingLen * 0.65f, tip.y - dy * wingLen + perpY * wingLen * 0.65f),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = barColor,
                start = tip,
                end = Offset(tip.x - dx * wingLen - perpX * wingLen * 0.65f, tip.y - dy * wingLen - perpY * wingLen * 0.65f),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        Spacer(Modifier.height(4.dp))
        Canvas(
            modifier = Modifier
                .width(18.dp)
                .height(64.dp)
        ) {
            val trackBg = if (palette.isLightSurface) Color(0x140F172A) else Color(0x1CFFFFFF)
            val barW = 10.dp.toPx()
            val barLeft = (size.width - barW) / 2f
            drawRoundRect(
                color = trackBg,
                topLeft = Offset(barLeft, 0f),
                size = Size(barW, size.height),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            )
            val filledH = size.height * speedFrac
            drawRoundRect(
                color = barColor.copy(alpha = 0.90f),
                topLeft = Offset(barLeft, size.height - filledH),
                size = Size(barW, filledH),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            )
            if (gustFrac != null && gustFrac > speedFrac + 0.05f) {
                val gustY = size.height * (1f - gustFrac)
                drawCircle(
                    color = windSpeedColor(item.gustsKmh ?: item.speedKmh),
                    radius = 2.6.dp.toPx(),
                    center = Offset(size.width / 2f, gustY)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = compass,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Medium),
            color = palette.onSkySecondary.copy(alpha = 0.78f)
        )
        Text(
            text = hourText,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = palette.onSkySecondary.copy(alpha = 0.68f),
            maxLines = 1
        )
    }
}

@Composable
private fun WindCompassDial(
    directionFromDeg: Int,
    accentColor: Color,
    isLightSurface: Boolean,
    modifier: Modifier = Modifier
) {
    val labelPaint = remember(isLightSurface) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isLightSurface) 0xCC0F172A.toInt() else 0xDDFFFFFF.toInt()
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        }
    }

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = size.minDimension * 0.45f
        val ringColor = if (isLightSurface) Color(0x330F172A) else Color(0x44FFFFFF)
        val tickColor = if (isLightSurface) Color(0x440F172A) else Color(0x55FFFFFF)

        drawCircle(
            color = if (isLightSurface) Color(0x0D0F172A) else Color(0x1E0A1424),
            radius = outerR,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = ringColor,
            radius = outerR,
            center = Offset(cx, cy),
            style = Stroke(width = 1.5.dp.toPx())
        )

        // 8-point ticks
        for (i in 0 until 8) {
            val deg = i * 45.0
            val rad = Math.toRadians(deg)
            val isCard = i % 2 == 0
            val innerR = outerR - (if (isCard) 6.dp.toPx() else 4.dp.toPx())
            drawLine(
                color = tickColor,
                start = Offset(cx + sin(rad).toFloat() * innerR, cy - cos(rad).toFloat() * innerR),
                end = Offset(cx + sin(rad).toFloat() * outerR, cy - cos(rad).toFloat() * outerR),
                strokeWidth = if (isCard) 1.6.dp.toPx() else 1.0.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Cardinal labels N / E / S / W
        labelPaint.textSize = 9.5.dp.toPx()
        val labelOffset = outerR - 13.5.dp.toPx()
        val baselineShift = -(labelPaint.descent() + labelPaint.ascent()) / 2f
        val native = drawContext.canvas.nativeCanvas
        native.drawText("N", cx, cy - labelOffset + baselineShift, labelPaint)
        native.drawText("S", cx, cy + labelOffset + baselineShift, labelPaint)
        native.drawText("E", cx + labelOffset, cy + baselineShift, labelPaint)
        native.drawText("W", cx - labelOffset, cy + baselineShift, labelPaint)

        // Origin marker dot (where wind comes FROM)
        val fromRad = Math.toRadians(directionFromDeg.toDouble())
        val fromX = cx + sin(fromRad).toFloat() * (outerR - 2.dp.toPx())
        val fromY = cy - cos(fromRad).toFloat() * (outerR - 2.dp.toPx())

        // Arrow points toward where wind is blowing (from + 180°)
        val toRad = Math.toRadians(directionFromDeg + 180.0)
        val dx = sin(toRad).toFloat()
        val dy = -cos(toRad).toFloat()
        val shaftHalf = outerR * 0.56f
        val tail = Offset(cx - dx * shaftHalf, cy - dy * shaftHalf)
        val tip = Offset(cx + dx * shaftHalf, cy + dy * shaftHalf)

        drawLine(
            color = accentColor,
            start = tail,
            end = tip,
            strokeWidth = 2.6.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Arrowhead pointing downwind
        val perpX = -dy
        val perpY = dx
        val headLen = 8.5.dp.toPx()
        val headHalfW = 4.8.dp.toPx()
        val headPath = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(tip.x - dx * headLen + perpX * headHalfW, tip.y - dy * headLen + perpY * headHalfW)
            lineTo(tip.x - dx * headLen - perpX * headHalfW, tip.y - dy * headLen - perpY * headHalfW)
            close()
        }
        drawPath(path = headPath, color = accentColor)

        // Small tail ring showing exact "from" side on the dial perimeter
        drawCircle(
            color = Color.White,
            radius = 4.dp.toPx(),
            center = Offset(fromX, fromY)
        )
        drawCircle(
            color = accentColor,
            radius = 2.4.dp.toPx(),
            center = Offset(fromX, fromY)
        )
        // Center pivot
        drawCircle(
            color = if (isLightSurface) Color(0xFF0F172A) else Color.White,
            radius = 2.6.dp.toPx(),
            center = Offset(cx, cy)
        )
    }
}
