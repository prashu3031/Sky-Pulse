package com.example.weather.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.data.provider.RegionalGridRepository
import com.example.weather.model.CityLocation
import com.example.weather.model.CurrentWeather
import com.example.weather.model.RadarLayer
import com.example.weather.model.RadarTimeline
import com.example.weather.model.RegionalWeatherGrid
import com.example.weather.model.TempUnit
import com.example.weather.model.WeatherBundle
import com.example.weather.model.WeatherFormatter
import com.example.weather.model.WindUnit
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.IntOffset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.tan

private const val DEFAULT_ZOOM = 6f
private const val MIN_ZOOM_FLOOR = 2.5f
private const val MAX_ZOOM = 9f
private const val MAX_RAINVIEWER_ZOOM = 7
private const val MIN_MERCATOR_LAT = -82.0
private const val MAX_MERCATOR_LAT = 82.0
private const val OSM_USER_AGENT = "SkyPulseWeather/1.0 (Android; com.aistudio.skypulse.qxwvmn)"

private fun lonToMercatorX(lon: Double): Double = (lon + 180.0) / 360.0

private fun mercatorXToLon(normX: Double): Double {
    val wrapped = ((normX % 1.0) + 1.0) % 1.0
    return wrapped * 360.0 - 180.0
}

private fun latToMercatorY(lat: Double): Double {
    val clamped = lat.coerceIn(-85.05112878, 85.05112878)
    val latRad = Math.toRadians(clamped)
    return (1.0 - asinh(tan(latRad)) / PI) / 2.0
}

private fun mercatorYToLat(normY: Double): Double {
    val clamped = normY.coerceIn(0.0, 1.0)
    val n = PI - 2.0 * PI * clamped
    return Math.toDegrees(atan(sinh(n)))
}

private data class VisibleTile(
    val zoom: Int,
    val rawTx: Int,
    val wrappedTx: Int,
    val ty: Int,
    val leftPx: Int,
    val topPx: Int,
    val widthPx: Int,
    val heightPx: Int
)

private fun computeVisibleTiles(
    centerNormX: Double,
    centerNormY: Double,
    viewWidthPx: Double,
    viewHeightPx: Double,
    worldSizePx: Double,
    tileZoom: Int
): List<VisibleTile> {
    if (viewWidthPx <= 0.0 || viewHeightPx <= 0.0) return emptyList()
    val n = 1 shl tileZoom
    val scaledTilePx = worldSizePx / n
    if (scaledTilePx <= 1.0) return emptyList()

    val halfW = viewWidthPx / 2.0
    val halfH = viewHeightPx / 2.0
    val centerTileX = centerNormX * n
    val centerTileY = centerNormY * n

    val minRawTx = floor(centerTileX - halfW / scaledTilePx).toInt()
    val maxRawTx = (ceil(centerTileX + halfW / scaledTilePx).toInt() - 1)
        .coerceAtLeast(minRawTx)
        .coerceAtMost(minRawTx + 12)
    val minTy = floor(centerTileY - halfH / scaledTilePx).toInt().coerceIn(0, n - 1)
    val maxTy = (ceil(centerTileY + halfH / scaledTilePx).toInt() - 1)
        .coerceIn(minTy, n - 1)
        .coerceAtMost(minTy + 12)

    val result = ArrayList<VisibleTile>((maxRawTx - minRawTx + 1) * (maxTy - minTy + 1))
    for (ty in minTy..maxTy) {
        val topPx = (halfH + (ty - centerTileY) * scaledTilePx).roundToInt()
        val bottomPx = (halfH + (ty + 1 - centerTileY) * scaledTilePx).roundToInt()
        val hPx = (bottomPx - topPx).coerceAtLeast(1)
        for (rawTx in minRawTx..maxRawTx) {
            val leftPx = (halfW + (rawTx - centerTileX) * scaledTilePx).roundToInt()
            val rightPx = (halfW + (rawTx + 1 - centerTileX) * scaledTilePx).roundToInt()
            val wPx = (rightPx - leftPx).coerceAtLeast(1)
            val wrappedTx = ((rawTx % n) + n) % n
            result.add(
                VisibleTile(
                    zoom = tileZoom,
                    rawTx = rawTx,
                    wrappedTx = wrappedTx,
                    ty = ty,
                    leftPx = leftPx,
                    topPx = topPx,
                    widthPx = wPx,
                    heightPx = hPx
                )
            )
        }
    }
    return result
}

private fun Modifier.exactTileBounds(tile: VisibleTile): Modifier = this.layout { measurable, _ ->
    val placeable = measurable.measure(Constraints.fixed(tile.widthPx, tile.heightPx))
    layout(placeable.width, placeable.height) {
        placeable.place(tile.leftPx, tile.topPx)
    }
}

private fun clampMercatorCenterY(
    normY: Double,
    viewHeightPx: Double,
    worldSizePx: Double
): Double {
    val halfViewNormY = (viewHeightPx / 2.0) / worldSizePx
    val minNormY = halfViewNormY.coerceAtMost(0.5)
    val maxNormY = (1.0 - halfViewNormY).coerceAtLeast(0.5)
    return normY.coerceIn(minNormY, maxNormY)
}

/**
 * Transforms standard light OpenStreetMap tiles into an Apple Weather-inspired dark slate map
 * (charcoal land, deep navy water, soft silver labels) via invert + 180-deg hue rotation.
 */
private val DarkMapColorFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.505f, -1.258f, -0.127f, 0f, 232f,
            -0.375f, -0.378f, -0.127f, 0f, 238f,
            -0.375f, -1.258f, 0.753f, 0f, 250f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

@Composable
fun InteractiveRadarMap(
    latitude: Double,
    longitude: Double,
    cityName: String,
    currentWeather: CurrentWeather?,
    radarTimeline: RadarTimeline?,
    selectedLayer: RadarLayer,
    frameIndex: Int,
    isLoading: Boolean,
    use24Hour: Boolean,
    locationTimeZone: TimeZone = TimeZone.getDefault(),
    radarError: String? = null,
    onFrameIndexChange: (Int) -> Unit,
    tempUnit: TempUnit = TempUnit.FAHRENHEIT,
    windUnit: WindUnit = WindUnit.MPH,
    mapHeight: Dp = 320.dp,
    compactControls: Boolean = false,
    activeWeather: WeatherBundle? = null,
    savedLocationsWeather: Map<String, WeatherBundle> = emptyMap(),
    focusedLocation: CityLocation? = null,
    focusedRequestToken: Long = 0L,
    onClearFocusedLocation: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val haptics = LocalSkyPulseHaptics.current
    val context = LocalContext.current
    val density = LocalDensity.current

    // Dynamic slippy-map camera anchored to real Web Mercator coordinates
    var centerLat by remember { mutableDoubleStateOf(latitude.coerceIn(MIN_MERCATOR_LAT, MAX_MERCATOR_LAT)) }
    var centerLon by remember { mutableDoubleStateOf(longitude) }
    var zoomFloat by remember { mutableFloatStateOf(DEFAULT_ZOOM) }

    // Recenter smoothly when the active city changes (unless exploring a searched location)
    LaunchedEffect(latitude, longitude) {
        if (focusedLocation == null) {
            centerLat = latitude.coerceIn(MIN_MERCATOR_LAT, MAX_MERCATOR_LAT)
            centerLon = longitude
            zoomFloat = DEFAULT_ZOOM
        }
    }

    val frames = radarTimeline?.frames.orEmpty()
    val safeIndex = if (frames.isEmpty()) 0 else frameIndex.coerceIn(0, frames.lastIndex)
    val activeFrame = frames.getOrNull(safeIndex)
    val isLiveFresh = radarTimeline?.isFreshLive() == true && radarError == null
    val statusBadgeText = when {
        activeFrame == null -> if (isLoading) "LOADING" else "OFFLINE"
        activeFrame.isForecast -> "NOWCAST"
        isLiveFresh -> "LIVE"
        radarTimeline?.isFromCache == true -> "CACHED"
        else -> "STALE"
    }
    val statusBadgeColor = when (statusBadgeText) {
        "LIVE" -> Color(0xFF34D399)
        "NOWCAST" -> Color(0xFFFFD166)
        "CACHED", "STALE" -> Color(0xFFF59E0B)
        "LOADING" -> Color(0xFF93C5FD)
        else -> Color(0xFFEF4444)
    }

    val frameTimeLabel = remember(activeFrame, use24Hour, locationTimeZone, statusBadgeText) {
        if (activeFrame == null) {
            if (isLoading) "Loading radar…" else "No radar frames"
        } else {
            val pattern = if (use24Hour) "HH:mm" else "h:mm a"
            val fmt = SimpleDateFormat(pattern, Locale.getDefault()).apply { timeZone = locationTimeZone }
            val tag = when {
                activeFrame.isForecast -> "Nowcast"
                statusBadgeText == "CACHED" -> "Cached"
                statusBadgeText == "STALE" -> "Stale"
                else -> "Radar"
            }
            "$tag • ${fmt.format(Date(activeFrame.timeEpoch * 1000L))}"
        }
    }

    // Live multi-point regional grid state for Cloud Cover, Temperature, and Wind Speed layers
    var regionalGrid by remember { mutableStateOf<RegionalWeatherGrid?>(null) }
    var isGridLoading by remember { mutableStateOf(false) }
    var gridError by remember { mutableStateOf<String?>(null) }
    var inspectedPoint by remember { mutableStateOf<InspectedMapPoint?>(null) }
    var isWindAnimating by remember { mutableStateOf(true) }
    var selectedWindDetail by remember { mutableStateOf<WindLocationDetail?>(null) }
    var pinnedWindDetail by remember { mutableStateOf<WindLocationDetail?>(null) }
    var windFetchRequest by remember { mutableStateOf<WindLocationDetail?>(null) }
    var nextWindRequestId by remember { mutableLongStateOf(1L) }

    val displayCityName = focusedLocation?.name ?: cityName
    val displayAnchorLat = focusedLocation?.latitude ?: latitude
    val displayAnchorLon = focusedLocation?.longitude ?: longitude

    LaunchedEffect(selectedLayer) {
        if (selectedLayer == RadarLayer.PRECIPITATION) {
            inspectedPoint = null
        }
        if (selectedLayer != RadarLayer.WIND) {
            selectedWindDetail = null
            windFetchRequest = null
        }
    }

    // Pan smoothly to a searched location and, on the Wind layer, open its wind details automatically
    LaunchedEffect(focusedLocation?.latitude, focusedLocation?.longitude, focusedRequestToken) {
        val target = focusedLocation ?: return@LaunchedEffect
        centerLat = target.latitude.coerceIn(MIN_MERCATOR_LAT, MAX_MERCATOR_LAT)
        centerLon = target.longitude
        zoomFloat = DEFAULT_ZOOM.coerceAtLeast(6.5f)
        inspectedPoint = null
        if (selectedLayer == RadarLayer.WIND) {
            val reqId = nextWindRequestId++
            val matchedSaved = savedLocationsWeather.values.firstOrNull { b ->
                kotlin.math.abs(b.location.latitude - target.latitude) < 0.25 &&
                    kotlin.math.abs(b.location.longitude - target.longitude) < 0.25
            }
            if (matchedSaved != null) {
                val detail = WindPointRepository.fromWeatherBundle(
                    matchedSaved,
                    isActiveCity = matchedSaved.location.name.equals(cityName, ignoreCase = true)
                ).copy(
                    locationName = target.name,
                    subtitle = target.subtitle.takeIf { it.isNotBlank() } ?: matchedSaved.location.subtitle.takeIf { it.isNotBlank() },
                    requestId = reqId
                )
                pinnedWindDetail = detail
                selectedWindDetail = detail
                windFetchRequest = null
            } else {
                val grid = regionalGrid
                val sample = grid?.let { sampleRegionalPointAt(it, target.latitude, target.longitude, ::latToMercatorY) }
                val initial = WindLocationDetail(
                    locationName = target.name,
                    subtitle = target.subtitle.takeIf { it.isNotBlank() },
                    latitude = target.latitude,
                    longitude = target.longitude,
                    isActiveCity = false,
                    currentSpeedKmh = sample?.windSpeedKmh ?: 0.0,
                    currentDirectionDeg = sample?.windDirectionDeg ?: 0,
                    currentGustsKmh = sample?.windGustsKmh,
                    expectedMaxSpeedKmh = null,
                    hourlyForecast = emptyList(),
                    isObserved = false,
                    sourceLabel = "Loading wind details…",
                    isLoadingDetails = true,
                    isResolvingPlaceName = false,
                    requestId = reqId
                )
                pinnedWindDetail = initial
                selectedWindDetail = initial
                windFetchRequest = initial
            }
        }
    }

    LaunchedEffect(windFetchRequest) {
        val req = windFetchRequest ?: return@LaunchedEffect
        if (!req.isLoadingDetails && !req.isResolvingPlaceName) return@LaunchedEffect
        val reqId = req.requestId

        if (req.isResolvingPlaceName) {
            launch {
                val resolved = WindPointRepository.reverseGeocodeLocation(context, req.latitude, req.longitude)
                val resolvedName = resolved?.first
                val resolvedSub = resolved?.second?.takeIf { it.isNotBlank() }
                val curOpen = selectedWindDetail
                if (curOpen != null && curOpen.requestId == reqId) {
                    selectedWindDetail = curOpen.copy(
                        locationName = resolvedName ?: curOpen.locationName,
                        subtitle = resolvedSub ?: curOpen.subtitle,
                        isResolvingPlaceName = false
                    )
                }
                val curPin = pinnedWindDetail
                if (curPin != null && curPin.requestId == reqId) {
                    pinnedWindDetail = curPin.copy(
                        locationName = resolvedName ?: curPin.locationName,
                        subtitle = resolvedSub ?: curPin.subtitle,
                        isResolvingPlaceName = false
                    )
                }
            }
        }

        if (req.isLoadingDetails) {
            WindPointRepository.fetchPointWind(
                locationName = req.locationName,
                lat = req.latitude,
                lon = req.longitude,
                fallbackSpeedKmh = req.currentSpeedKmh,
                fallbackDirectionDeg = req.currentDirectionDeg,
                fallbackGustsKmh = req.currentGustsKmh
            ).fold(
                onSuccess = { loaded ->
                    val curOpen = selectedWindDetail
                    if (curOpen != null && curOpen.requestId == reqId) {
                        selectedWindDetail = loaded.copy(
                            locationName = curOpen.locationName,
                            subtitle = curOpen.subtitle,
                            isResolvingPlaceName = curOpen.isResolvingPlaceName,
                            isActiveCity = curOpen.isActiveCity,
                            requestId = reqId
                        )
                    }
                    val curPin = pinnedWindDetail
                    if (curPin != null && curPin.requestId == reqId) {
                        pinnedWindDetail = loaded.copy(
                            locationName = curPin.locationName,
                            subtitle = curPin.subtitle,
                            isResolvingPlaceName = curPin.isResolvingPlaceName,
                            isActiveCity = curPin.isActiveCity,
                            requestId = reqId
                        )
                    }
                },
                onFailure = {
                    val curOpen = selectedWindDetail
                    if (curOpen != null && curOpen.requestId == reqId) {
                        selectedWindDetail = curOpen.copy(
                            isLoadingDetails = false,
                            detailError = "Detailed gusts & hourly forecast are unavailable offline. Showing interpolated wind speed and direction."
                        )
                    }
                    val curPin = pinnedWindDetail
                    if (curPin != null && curPin.requestId == reqId) {
                        pinnedWindDetail = curPin.copy(isLoadingDetails = false)
                    }
                }
            )
        }
    }

    val gridBadgeText = when {
        regionalGrid == null -> if (isGridLoading) "LOADING" else "OFFLINE"
        isGridLoading -> "UPDATING"
        gridError != null -> "CACHED"
        else -> "LIVE"
    }
    val gridBadgeColor = when (gridBadgeText) {
        "LIVE" -> Color(0xFF34D399)
        "UPDATING", "LOADING" -> Color(0xFF93C5FD)
        "CACHED" -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }

    val activeBadgeText = if (selectedLayer == RadarLayer.PRECIPITATION) statusBadgeText else gridBadgeText
    val activeBadgeColor = if (selectedLayer == RadarLayer.PRECIPITATION) statusBadgeColor else gridBadgeColor
    val gridTimeLabel = remember(regionalGrid?.fetchedAtMillis, use24Hour, locationTimeZone, selectedLayer, isGridLoading) {
        val g = regionalGrid
        if (g == null) {
            if (isGridLoading) "Loading ${selectedLayer.label.lowercase()}…" else "${selectedLayer.label} unavailable"
        } else {
            val pattern = if (use24Hour) "HH:mm" else "h:mm a"
            val fmt = SimpleDateFormat(pattern, Locale.getDefault()).apply { timeZone = locationTimeZone }
            val prefix = if (isGridLoading) "Updating" else selectedLayer.label
            "$prefix • ${fmt.format(Date(g.fetchedAtMillis))}"
        }
    }

    val baseTileSizePx = with(density) { 192.dp.toPx().toDouble() }
    val mapBgColor = if (palette.isLightSurface) Color(0xFFD8E4F0) else Color(0xFF0E1B2B)
    val gridLineColor = if (palette.isLightSurface) Color(0x18000000) else Color(0x1494A3B8)

    Column(modifier = modifier.fillMaxWidth()) {
        // Dynamic Slippy-Tile Web Mercator Map Viewport
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(mapHeight)
                .clip(RoundedCornerShape(18.dp))
                .background(mapBgColor)
        ) {
            val viewWidthPx = with(density) { maxWidth.toPx().toDouble() }
            val viewHeightPx = with(density) { maxHeight.toPx().toDouble() }
            val minAllowedZoom = remember(viewHeightPx, baseTileSizePx) {
                val fitWorldZoom = if (viewHeightPx > 0 && baseTileSizePx > 0) {
                    log2(viewHeightPx / baseTileSizePx).toFloat()
                } else {
                    MIN_ZOOM_FLOOR
                }
                fitWorldZoom.coerceAtLeast(MIN_ZOOM_FLOOR)
            }

            val latestWidth by rememberUpdatedState(viewWidthPx)
            val latestHeight by rememberUpdatedState(viewHeightPx)
            val latestMinZoom by rememberUpdatedState(minAllowedZoom)
            val latestBaseTilePx by rememberUpdatedState(baseTileSizePx)

            val worldSizePx = latestBaseTilePx * 2.0.pow(zoomFloat.toDouble())
            val centerNormX = lonToMercatorX(centerLon)
            val centerNormY = latToMercatorY(centerLat)
            val baseTileZoom = zoomFloat.roundToInt().coerceIn(2, MAX_ZOOM.toInt())
            val radarTileZoom = baseTileZoom.coerceAtMost(MAX_RAINVIEWER_ZOOM)

            val baseTiles = remember(centerNormX, centerNormY, viewWidthPx, viewHeightPx, worldSizePx, baseTileZoom) {
                computeVisibleTiles(
                    centerNormX = centerNormX,
                    centerNormY = centerNormY,
                    viewWidthPx = viewWidthPx,
                    viewHeightPx = viewHeightPx,
                    worldSizePx = worldSizePx,
                    tileZoom = baseTileZoom
                )
            }

            val radarTiles = remember(
                selectedLayer,
                activeFrame?.path,
                centerNormX,
                centerNormY,
                viewWidthPx,
                viewHeightPx,
                worldSizePx,
                radarTileZoom
            ) {
                if (selectedLayer == RadarLayer.PRECIPITATION && activeFrame != null && radarTimeline != null) {
                    computeVisibleTiles(
                        centerNormX = centerNormX,
                        centerNormY = centerNormY,
                        viewWidthPx = viewWidthPx,
                        viewHeightPx = viewHeightPx,
                        worldSizePx = worldSizePx,
                        tileZoom = radarTileZoom
                    )
                } else {
                    emptyList()
                }
            }

            // Visible geographic bounding box derived from current camera (drives live Open-Meteo regional grid)
            val halfWNorm = (viewWidthPx / 2.0) / worldSizePx
            val halfHNorm = (viewHeightPx / 2.0) / worldSizePx
            val viewMinLon = mercatorXToLon(centerNormX - halfWNorm)
            val viewSpanLon = (halfWNorm * 2.0 * 360.0).coerceIn(0.4, 170.0)
            val viewMaxLon = viewMinLon + viewSpanLon
            val viewMaxLat = mercatorYToLat((centerNormY - halfHNorm).coerceIn(0.0, 1.0))
            val viewMinLat = mercatorYToLat((centerNormY + halfHNorm).coerceIn(0.0, 1.0))

            // Quantized camera key so tiny finger micro-jitter doesn't spam HTTP calls while panning fetches new regions smoothly
            val qLat = (centerLat * 4.0).roundToInt()
            val qLon = (centerLon * 4.0).roundToInt()
            val qZoom = (zoomFloat * 2.0).roundToInt()
            val fetchNonPrecip = selectedLayer != RadarLayer.PRECIPITATION
            LaunchedEffect(fetchNonPrecip, qLat, qLon, qZoom) {
                if (!fetchNonPrecip || viewWidthPx <= 0.0 || viewHeightPx <= 0.0) return@LaunchedEffect
                isGridLoading = true
                gridError = null
                delay(280L)
                RegionalGridRepository.fetchGrid(
                    minLat = viewMinLat,
                    maxLat = viewMaxLat,
                    minLon = viewMinLon,
                    maxLon = viewMaxLon
                ).fold(
                    onSuccess = { fetched ->
                        regionalGrid = fetched
                        gridError = null
                    },
                    onFailure = { err ->
                        gridError = err.localizedMessage ?: "Grid unavailable"
                    }
                )
                isGridLoading = false
            }

            // Active city pin screen coordinates relative to current camera center
            val pinNormX = lonToMercatorX(longitude)
            val pinNormY = latToMercatorY(latitude)
            var deltaNormX = pinNormX - centerNormX
            if (deltaNormX > 0.5) deltaNormX -= 1.0
            if (deltaNormX < -0.5) deltaNormX += 1.0
            val pinScreenX = (viewWidthPx / 2.0 + deltaNormX * worldSizePx).toFloat()
            val pinScreenY = (viewHeightPx / 2.0 + (pinNormY - centerNormY) * worldSizePx).toFloat()

            val latestCenterLon by rememberUpdatedState(centerLon)
            val latestCenterLat by rememberUpdatedState(centerLat)
            val latestZoom by rememberUpdatedState(zoomFloat)
            val latestSelectedLayer by rememberUpdatedState(selectedLayer)
            val latestGrid by rememberUpdatedState(regionalGrid)
            val latestActiveWeather by rememberUpdatedState(activeWeather)
            val latestSavedWeather by rememberUpdatedState(savedLocationsWeather)
            val latestCityName by rememberUpdatedState(cityName)
            val latestActiveLat by rememberUpdatedState(latitude)
            val latestActiveLon by rememberUpdatedState(longitude)
            val cityHitRadiusPx = with(density) { 30.dp.toPx() }

            // Continuous pan & pinch-zoom + tap-to-inspect surface
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { centroid, pan, gestureZoom, _ ->
                            val w = latestWidth
                            val h = latestHeight
                            if (w <= 0.0 || h <= 0.0) return@detectTransformGestures

                            val curZoom = zoomFloat
                            val curWorld = latestBaseTilePx * 2.0.pow(curZoom.toDouble())
                            val curCenterX = lonToMercatorX(centerLon)
                            val curCenterY = latToMercatorY(centerLat)

                            val nextZoom = if (gestureZoom != 1f) {
                                (curZoom + log2(gestureZoom)).coerceIn(latestMinZoom, MAX_ZOOM)
                            } else {
                                curZoom
                            }
                            val nextWorld = latestBaseTilePx * 2.0.pow(nextZoom.toDouble())

                            val anchorOffsetX = centroid.x.toDouble() - w / 2.0
                            val anchorOffsetY = centroid.y.toDouble() - h / 2.0
                            val anchorNormX = curCenterX + anchorOffsetX / curWorld
                            val anchorNormY = curCenterY + anchorOffsetY / curWorld

                            val nextNormX = anchorNormX - anchorOffsetX / nextWorld - pan.x.toDouble() / nextWorld
                            val nextNormY = clampMercatorCenterY(
                                normY = anchorNormY - anchorOffsetY / nextWorld - pan.y.toDouble() / nextWorld,
                                viewHeightPx = h,
                                worldSizePx = nextWorld
                            )

                            zoomFloat = nextZoom
                            centerLon = mercatorXToLon(nextNormX)
                            centerLat = mercatorYToLat(nextNormY).coerceIn(MIN_MERCATOR_LAT, MAX_MERCATOR_LAT)
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val grid = latestGrid
                            if (latestSelectedLayer == RadarLayer.PRECIPITATION || grid == null) return@detectTapGestures
                            val w = latestWidth
                            val h = latestHeight
                            if (w <= 0.0 || h <= 0.0) return@detectTapGestures
                            val curWorld = latestBaseTilePx * 2.0.pow(latestZoom.toDouble())
                            val cNormX = lonToMercatorX(latestCenterLon)
                            val cNormY = latToMercatorY(latestCenterLat)

                            if (latestSelectedLayer == RadarLayer.WIND) {
                                val tappedCity = findTappedMapCity(
                                    tapX = offset.x,
                                    tapY = offset.y,
                                    centerNormX = cNormX,
                                    centerNormY = cNormY,
                                    viewWidthPx = w,
                                    viewHeightPx = h,
                                    worldSizePx = curWorld,
                                    activeCityName = latestCityName,
                                    activeLat = latestActiveLat,
                                    activeLon = latestActiveLon,
                                    lonToMercatorX = ::lonToMercatorX,
                                    latToMercatorY = ::latToMercatorY,
                                    maxDistPx = cityHitRadiusPx
                                )

                                val targetLat: Double
                                val targetLon: Double
                                val targetName: String
                                val needsReverseGeocode: Boolean
                                if (tappedCity != null) {
                                    targetLat = tappedCity.latitude
                                    targetLon = tappedCity.longitude
                                    targetName = tappedCity.name
                                    needsReverseGeocode = false
                                } else {
                                    val nx = cNormX + (offset.x.toDouble() - w / 2.0) / curWorld
                                    val ny = (cNormY + (offset.y.toDouble() - h / 2.0) / curWorld)
                                        .coerceIn(0.02, 0.98)
                                    targetLat = mercatorYToLat(ny)
                                    targetLon = mercatorXToLon(nx)
                                    targetName = "Dropped Pin"
                                    needsReverseGeocode = true
                                }

                                inspectedPoint = null
                                haptics.confirm()
                                val reqId = nextWindRequestId++

                                // Reuse real full weather bundle when tapping active city or a saved location
                                val activeBundle = latestActiveWeather
                                if (tappedCity?.isActive == true && activeBundle != null) {
                                    val detail = WindPointRepository.fromWeatherBundle(activeBundle, isActiveCity = true)
                                        .copy(requestId = reqId)
                                    pinnedWindDetail = detail
                                    selectedWindDetail = detail
                                    windFetchRequest = null
                                    return@detectTapGestures
                                }

                                val matchedSaved = latestSavedWeather.values.firstOrNull { b ->
                                    kotlin.math.abs(b.location.latitude - targetLat) < 0.25 &&
                                        kotlin.math.abs(b.location.longitude - targetLon) < 0.25
                                }
                                if (matchedSaved != null) {
                                    val detail = WindPointRepository.fromWeatherBundle(
                                        matchedSaved,
                                        isActiveCity = matchedSaved.location.name.equals(latestCityName, ignoreCase = true)
                                    ).copy(requestId = reqId)
                                    pinnedWindDetail = detail
                                    selectedWindDetail = detail
                                    windFetchRequest = null
                                    return@detectTapGestures
                                }

                                // Immediate real interpolated grid wind while resolving exact place name + gusts & hourly forecast
                                val sample = sampleRegionalPointAt(grid, targetLat, targetLon, ::latToMercatorY)
                                val initial = WindLocationDetail(
                                    locationName = targetName,
                                    latitude = targetLat,
                                    longitude = targetLon,
                                    isActiveCity = false,
                                    currentSpeedKmh = sample.windSpeedKmh,
                                    currentDirectionDeg = sample.windDirectionDeg,
                                    currentGustsKmh = sample.windGustsKmh,
                                    expectedMaxSpeedKmh = null,
                                    hourlyForecast = emptyList(),
                                    isObserved = false,
                                    sourceLabel = "Loading wind details…",
                                    isLoadingDetails = true,
                                    isResolvingPlaceName = needsReverseGeocode,
                                    requestId = reqId
                                )
                                pinnedWindDetail = initial
                                selectedWindDetail = initial
                                windFetchRequest = initial
                                return@detectTapGestures
                            }

                            val nx = cNormX + (offset.x.toDouble() - w / 2.0) / curWorld
                            val ny = (cNormY + (offset.y.toDouble() - h / 2.0) / curWorld)
                                .coerceIn(0.02, 0.98)
                            val tapLat = mercatorYToLat(ny)
                            val tapLon = mercatorXToLon(nx)
                            inspectedPoint = sampleRegionalPointAt(
                                grid = grid,
                                lat = tapLat,
                                lon = tapLon,
                                latToMercatorY = ::latToMercatorY
                            )
                            haptics.tick()
                        }
                    }
            ) {
                // Subtle background tile grid while newly panned map tiles load
                Canvas(modifier = Modifier.fillMaxSize()) {
                    for (tile in baseTiles) {
                        val x = tile.leftPx.toFloat()
                        val y = tile.topPx.toFloat()
                        drawLine(gridLineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                        drawLine(gridLineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    }
                }

                // 1. Dynamic OpenStreetMap Base Tiles (loads new tiles seamlessly while panning)
                val baseColorFilter = if (palette.isLightSurface) null else DarkMapColorFilter
                for (tile in baseTiles) {
                    key(tile.zoom, tile.rawTx, tile.ty) {
                        val baseUrl = "https://tile.openstreetmap.org/${tile.zoom}/${tile.wrappedTx}/${tile.ty}.png"
                        AsyncImage(
                            model = remember(baseUrl) {
                                ImageRequest.Builder(context)
                                    .data(baseUrl)
                                    .addHeader("User-Agent", OSM_USER_AGENT)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .diskCachePolicy(CachePolicy.ENABLED)
                                    .crossfade(false)
                                    .build()
                            },
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            colorFilter = baseColorFilter,
                            modifier = Modifier.exactTileBounds(tile)
                        )
                    }
                }

                // 2. Smooth crossfade between Precipitation Radar Tiles and Cloud/Temp/Wind regional overlays
                AnimatedContent(
                    targetState = selectedLayer,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(260)) togetherWith fadeOut(animationSpec = tween(200))
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "radar_layer_crossfade"
                ) { layer ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (layer == RadarLayer.PRECIPITATION) {
                            if (activeFrame != null && radarTimeline != null) {
                                for (tile in radarTiles) {
                                    key(tile.zoom, tile.rawTx, tile.ty) {
                                        val radarUrl = "${radarTimeline.host}${activeFrame.path}/256/${tile.zoom}/${tile.wrappedTx}/${tile.ty}/2/1_1.png"
                                        AsyncImage(
                                            model = remember(radarUrl) {
                                                ImageRequest.Builder(context)
                                                    .data(radarUrl)
                                                    .addHeader("User-Agent", OSM_USER_AGENT)
                                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                                    .diskCachePolicy(CachePolicy.ENABLED)
                                                    .crossfade(false)
                                                    .build()
                                            },
                                            contentDescription = null,
                                            contentScale = ContentScale.FillBounds,
                                            alpha = 0.80f,
                                            modifier = Modifier.exactTileBounds(tile)
                                        )
                                    }
                                }
                            }
                        } else if (regionalGrid != null) {
                            RegionalRadarLayerOverlay(
                                grid = regionalGrid!!,
                                selectedLayer = layer,
                                tempUnit = tempUnit,
                                windUnit = windUnit,
                                activeCityName = cityName,
                                activeLat = latitude,
                                activeLon = longitude,
                                currentWeather = currentWeather,
                                centerNormX = centerNormX,
                                centerNormY = centerNormY,
                                viewWidthPx = viewWidthPx,
                                viewHeightPx = viewHeightPx,
                                worldSizePx = worldSizePx,
                                lonToMercatorX = ::lonToMercatorX,
                                latToMercatorY = ::latToMercatorY,
                                animateWindParticles = isWindAnimating
                            )
                        }
                    }
                }

                // 4. Current/focused location pin + tapped inspect marker + persistent labeled wind pin
                val activeInspected = inspectedPoint
                val activePin = if (selectedLayer == RadarLayer.WIND) pinnedWindDetail else null
                if (selectedLayer == RadarLayer.PRECIPITATION || activeInspected != null || activePin != null || focusedLocation != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (selectedLayer == RadarLayer.PRECIPITATION) {
                            var fdx = lonToMercatorX(displayAnchorLon) - centerNormX
                            if (fdx > 0.5) fdx -= 1.0
                            if (fdx < -0.5) fdx += 1.0
                            val fx = (viewWidthPx / 2.0 + fdx * worldSizePx).toFloat()
                            val fy = (viewHeightPx / 2.0 + (latToMercatorY(displayAnchorLat) - centerNormY) * worldSizePx).toFloat()
                            if (fx in -32f..(size.width + 32f) && fy in -32f..(size.height + 32f)) {
                                val pos = Offset(fx, fy)
                                drawCircle(color = Color(0x442D8CFF), radius = 22f, center = pos)
                                drawCircle(color = Color.White, radius = 9f, center = pos)
                                drawCircle(color = Color(0xFF2D8CFF), radius = 6f, center = pos)
                            }
                        }
                        if (activeInspected != null && selectedLayer != RadarLayer.PRECIPITATION) {
                            var dx = lonToMercatorX(activeInspected.longitude) - centerNormX
                            if (dx > 0.5) dx -= 1.0
                            if (dx < -0.5) dx += 1.0
                            val ix = (viewWidthPx / 2.0 + dx * worldSizePx).toFloat()
                            val iy = (viewHeightPx / 2.0 + (latToMercatorY(activeInspected.latitude) - centerNormY) * worldSizePx).toFloat()
                            if (ix in -20f..(size.width + 20f) && iy in -20f..(size.height + 20f)) {
                                val pos = Offset(ix, iy)
                                drawCircle(color = Color(0x5538BDF8), radius = 16f, center = pos)
                                drawCircle(color = Color.White, radius = 7f, center = pos)
                                drawCircle(color = Color(0xFF0EA5E9), radius = 4.2f, center = pos)
                            }
                        }
                        if (activePin != null) {
                            var pdx = lonToMercatorX(activePin.longitude) - centerNormX
                            if (pdx > 0.5) pdx -= 1.0
                            if (pdx < -0.5) pdx += 1.0
                            val px = (viewWidthPx / 2.0 + pdx * worldSizePx).toFloat()
                            val py = (viewHeightPx / 2.0 + (latToMercatorY(activePin.latitude) - centerNormY) * worldSizePx).toFloat()
                            if (px in -24f..(size.width + 24f) && py in -24f..(size.height + 24f)) {
                                val pos = Offset(px, py)
                                val pinColor = windSpeedColor(activePin.currentSpeedKmh)
                                drawCircle(color = pinColor.copy(alpha = 0.36f), radius = 21f, center = pos)
                                drawCircle(color = Color.White, radius = 8.5f, center = pos)
                                drawCircle(color = pinColor, radius = 5.4f, center = pos)
                            }
                        }
                    }
                }

                // Floating frosted label pill above the selected Wind pin so the user always knows which place is selected
                if (activePin != null && !activePin.isActiveCity) {
                    var pdx = lonToMercatorX(activePin.longitude) - centerNormX
                    if (pdx > 0.5) pdx -= 1.0
                    if (pdx < -0.5) pdx += 1.0
                    val px = (viewWidthPx / 2.0 + pdx * worldSizePx).toFloat()
                    val py = (viewHeightPx / 2.0 + (latToMercatorY(activePin.latitude) - centerNormY) * worldSizePx).toFloat()
                    if (px in 12f..(viewWidthPx.toFloat() - 12f) && py in 54f..(viewHeightPx.toFloat() - 28f)) {
                        val pinWindText = WeatherFormatter.formatWind(activePin.currentSpeedKmh, windUnit)
                        val pinLabelText = if (activePin.isResolvingPlaceName) {
                            "Locating… • $pinWindText"
                        } else {
                            "${activePin.locationName} • $pinWindText"
                        }
                        val offsetX = (px - with(density) { 80.dp.toPx() })
                            .coerceIn(with(density) { 8.dp.toPx() }, (viewWidthPx.toFloat() - with(density) { 172.dp.toPx() }).coerceAtLeast(8f))
                            .roundToInt()
                        val offsetY = (py - with(density) { 42.dp.toPx() }).roundToInt()
                        Row(
                            modifier = Modifier
                                .offset { IntOffset(offsetX, offsetY) }
                                .clip(CircleShape)
                                .background(Color(0xD80A1C33))
                                .border(0.9.dp, windSpeedColor(activePin.currentSpeedKmh).copy(alpha = 0.85f), CircleShape)
                                .clickable {
                                    haptics.tick()
                                    selectedWindDetail = activePin
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("radar_selected_wind_pin_pill"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = windSpeedColor(activePin.currentSpeedKmh),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = pinLabelText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Top-left live timestamp & city badge (frosted capsule matching Home top bar)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .padding(end = 60.dp)
                    .clip(CircleShape)
                    .background(Color(0x780B1E36))
                    .border(0.9.dp, Color(0x52FFFFFF), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(activeBadgeColor)
                )
                Text(
                    text = if (selectedLayer == RadarLayer.PRECIPITATION) {
                        "$displayCityName • $frameTimeLabel"
                    } else if (focusedLocation != null) {
                        "${focusedLocation.name} • $gridTimeLabel"
                    } else {
                        gridTimeLabel
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Right-side Zoom & Recenter capsule matching Home glass controls
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0x780B1E36))
                    .border(0.9.dp, Color(0x52FFFFFF), RoundedCornerShape(24.dp)),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                IconButton(
                    onClick = {
                        haptics.tick()
                        zoomFloat = (zoomFloat.roundToInt() + 1).toFloat().coerceAtMost(MAX_ZOOM)
                    },
                    modifier = Modifier.testTag("radar_zoom_in")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Zoom in radar", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Box(
                    modifier = Modifier
                        .width(26.dp)
                        .height(0.8.dp)
                        .background(Color(0x33FFFFFF))
                )
                IconButton(
                    onClick = {
                        haptics.tick()
                        val nextZoom = (zoomFloat.roundToInt() - 1).toFloat().coerceAtLeast(minAllowedZoom)
                        val nextWorld = baseTileSizePx * 2.0.pow(nextZoom.toDouble())
                        val clampedNormY = clampMercatorCenterY(
                            normY = latToMercatorY(centerLat),
                            viewHeightPx = viewHeightPx,
                            worldSizePx = nextWorld
                        )
                        zoomFloat = nextZoom
                        centerLat = mercatorYToLat(clampedNormY).coerceIn(MIN_MERCATOR_LAT, MAX_MERCATOR_LAT)
                    },
                    modifier = Modifier.testTag("radar_zoom_out")
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Zoom out radar", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Box(
                    modifier = Modifier
                        .width(26.dp)
                        .height(0.8.dp)
                        .background(Color(0x33FFFFFF))
                )
                IconButton(
                    onClick = {
                        haptics.confirm()
                        onClearFocusedLocation?.invoke()
                        centerLat = latitude.coerceIn(MIN_MERCATOR_LAT, MAX_MERCATOR_LAT)
                        centerLon = longitude
                        zoomFloat = DEFAULT_ZOOM
                    },
                    modifier = Modifier.testTag("radar_recenter")
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = "Recenter map", tint = Color.White, modifier = Modifier.size(19.dp))
                }
            }

            // Bottom-left contextual overlays: Tap-to-inspect tooltip, Back to City pill, or Clear-sky hint
            val isCityOffscreen = viewWidthPx > 0.0 && viewHeightPx > 0.0 &&
                (pinScreenX !in 0f..viewWidthPx.toFloat() || pinScreenY !in 0f..viewHeightPx.toFloat())
            val isCloudClearView = remember(regionalGrid, selectedLayer, qLat, qLon, qZoom, currentWeather?.cloudCoverPct) {
                val g = regionalGrid
                if (selectedLayer == RadarLayer.CLOUDS && g != null) {
                    isViewportClearOfClouds(
                        grid = g,
                        minLat = viewMinLat,
                        maxLat = viewMaxLat,
                        minLon = viewMinLon,
                        maxLon = viewMaxLon,
                        activeCloudPct = if (!isCityOffscreen) currentWeather?.cloudCoverPct else null,
                        latToMercatorY = ::latToMercatorY
                    )
                } else {
                    false
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 8.dp, bottom = 34.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnimatedVisibility(
                    visible = inspectedPoint != null && selectedLayer != RadarLayer.PRECIPITATION,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    val pt = inspectedPoint
                    if (pt != null) {
                        val tempStr = WeatherFormatter.formatTemp(pt.temperatureC, tempUnit)
                        val windStr = "${WeatherFormatter.formatWind(pt.windSpeedKmh, windUnit)} ${WeatherFormatter.compassDirection(pt.windDirectionDeg)}"
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xDC0A1424))
                                .clickable { inspectedPoint = null }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("radar_inspect_tooltip"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "$tempStr • ${pt.cloudCoverPct}% • $windStr",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss readout",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isCloudClearView && inspectedPoint == null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xCC0A1424))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                            .testTag("radar_clear_skies_hint"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = Color(0xFFFFD166),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Clear skies in view",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = (isCityOffscreen || focusedLocation != null) && inspectedPoint == null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xD80A2540))
                            .clickable {
                                haptics.confirm()
                                onClearFocusedLocation?.invoke()
                                centerLat = latitude.coerceIn(MIN_MERCATOR_LAT, MAX_MERCATOR_LAT)
                                centerLon = longitude
                                zoomFloat = DEFAULT_ZOOM
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("radar_back_to_city"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = null,
                            tint = Color(0xFF7CC4FF),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Back to $cityName",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val showSpinner = if (selectedLayer == RadarLayer.PRECIPITATION) {
                isLoading && frames.isEmpty()
            } else {
                isGridLoading && regionalGrid == null
            }
            if (showSpinner) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center).size(32.dp),
                    color = Color.White,
                    strokeWidth = 2.5.dp
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Sleek labeled radar history scrubber for RainViewer precipitation frames
        if (selectedLayer == RadarLayer.PRECIPITATION) {
            if (frames.size > 1) {
                val timeFmt = remember(use24Hour, locationTimeZone) {
                    val pattern = if (use24Hour) "HH:mm" else "h:mm a"
                    SimpleDateFormat(pattern, Locale.getDefault()).apply { timeZone = locationTimeZone }
                }
                val startTimeLabel = remember(frames.firstOrNull()?.timeEpoch, timeFmt) {
                    frames.firstOrNull()?.let { timeFmt.format(Date(it.timeEpoch * 1000L)) } ?: ""
                }
                val activeTimeLabel = remember(activeFrame?.timeEpoch, timeFmt) {
                    activeFrame?.let { timeFmt.format(Date(it.timeEpoch * 1000L)) } ?: ""
                }
                val endLabel = if (frames.lastOrNull()?.isForecast == true) {
                    timeFmt.format(Date(frames.last().timeEpoch * 1000L))
                } else {
                    "Now"
                }

                val scrubberShape = RoundedCornerShape(18.dp)
                val sliderActiveColor = if (palette.isLightSurface) palette.accent else Color(0xFFD8ECFF)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(scrubberShape)
                        .background(palette.chipBg)
                        .border(0.85.dp, palette.cardBorder, scrubberShape)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Radar History • $activeTimeLabel",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.onSkyPrimary.copy(alpha = 0.94f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.chipActiveBg)
                                .border(0.75.dp, palette.cardBorder, CircleShape)
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(statusBadgeColor)
                            )
                            Text(
                                text = statusBadgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.onSkyPrimary
                            )
                        }
                    }
                    SlimRadarSlider(
                        value = safeIndex.toFloat(),
                        valueRange = 0f..(frames.lastIndex.toFloat()),
                        activeColor = sliderActiveColor,
                        trackColor = palette.onSkyPrimary.copy(alpha = 0.24f),
                        onValueChange = { raw ->
                            val nextIdx = raw.toInt()
                            if (nextIdx != safeIndex) {
                                haptics.tick()
                                onFrameIndexChange(nextIdx)
                            }
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = startTimeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onSkySecondary.copy(alpha = 0.82f)
                        )
                        Text(
                            text = "Drag to rewind radar",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onSkySecondary.copy(alpha = 0.72f)
                        )
                        Text(
                            text = endLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onSkySecondary.copy(alpha = 0.82f)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(palette.chipBg)
                        .border(0.85.dp, palette.cardBorder, CircleShape)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isLoading) "Loading radar timeline…" else "Pan map to explore",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onSkyPrimary.copy(alpha = 0.92f)
                    )
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.chipActiveBg)
                            .border(0.75.dp, palette.cardBorder, CircleShape)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(statusBadgeColor)
                        )
                        Text(
                            text = statusBadgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.onSkyPrimary
                        )
                    }
                }
            }
        } else if (selectedLayer == RadarLayer.WIND) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(palette.chipBg)
                    .border(0.85.dp, palette.cardBorder, CircleShape)
                    .padding(start = 4.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = {
                        haptics.tick()
                        isWindAnimating = !isWindAnimating
                    },
                    modifier = Modifier.testTag("radar_wind_play_pause")
                ) {
                    Icon(
                        imageVector = if (isWindAnimating) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isWindAnimating) "Pause wind flow animation" else "Play wind flow animation",
                        tint = palette.onSkyPrimary
                    )
                }
                Text(
                    text = when {
                        isGridLoading -> "Updating wind field…"
                        gridError != null && regionalGrid == null -> "Unable to load wind data"
                        !isWindAnimating -> "Wind paused • Tap any city for details"
                        else -> "Tap city or location for wind details"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onSkyPrimary.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.chipActiveBg)
                        .border(0.75.dp, palette.cardBorder, CircleShape)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(activeBadgeColor)
                    )
                    Text(
                        text = activeBadgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = palette.onSkyPrimary
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(palette.chipBg)
                    .border(0.85.dp, palette.cardBorder, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when {
                        isGridLoading -> "Updating ${selectedLayer.label.lowercase()}…"
                        gridError != null && regionalGrid == null -> "Unable to load ${selectedLayer.label.lowercase()}"
                        else -> "Pan map to explore"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onSkyPrimary.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.chipActiveBg)
                        .border(0.75.dp, palette.cardBorder, CircleShape)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(activeBadgeColor)
                    )
                    Text(
                        text = activeBadgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = palette.onSkyPrimary
                    )
                }
            }
        }

        if (!compactControls) {
            Spacer(Modifier.height(10.dp))
            RadarLayerLegend(
                selectedLayer = selectedLayer,
                tempUnit = tempUnit,
                windUnit = windUnit
            )
        }
    }

    val activeWindSheet = selectedWindDetail
    if (activeWindSheet != null && selectedLayer == RadarLayer.WIND) {
        WindDetailsBottomSheet(
            detail = activeWindSheet,
            windUnit = windUnit,
            use24Hour = use24Hour,
            onDismiss = {
                selectedWindDetail = null
                windFetchRequest = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SlimRadarSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    activeColor: Color,
    trackColor: Color,
    onValueChange: (Float) -> Unit
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-4f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        modifier = Modifier
            .fillMaxWidth(),
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = activeColor,
            inactiveTrackColor = trackColor
        ),
        thumb = {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        },
        track = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(trackColor)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(activeColor)
                )
            }
        }
    )
}
