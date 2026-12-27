package com.example.weather.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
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
import com.example.weather.model.CurrentWeather
import com.example.weather.model.RadarLayer
import com.example.weather.model.RadarTimeline
import com.example.weather.model.RegionalWeatherGrid
import com.example.weather.model.TempUnit
import com.example.weather.model.WindUnit
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import kotlinx.coroutines.delay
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
    isPlaying: Boolean,
    isLoading: Boolean,
    use24Hour: Boolean,
    locationTimeZone: TimeZone = TimeZone.getDefault(),
    radarError: String? = null,
    onTogglePlay: () -> Unit,
    onFrameIndexChange: (Int) -> Unit,
    tempUnit: TempUnit = TempUnit.FAHRENHEIT,
    windUnit: WindUnit = WindUnit.MPH,
    mapHeight: Dp = 320.dp,
    compactControls: Boolean = false,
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

    // Recenter smoothly when the active city changes
    LaunchedEffect(latitude, longitude) {
        centerLat = latitude.coerceIn(MIN_MERCATOR_LAT, MAX_MERCATOR_LAT)
        centerLon = longitude
        zoomFloat = DEFAULT_ZOOM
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

    // Live multi-point Open-Meteo regional grid state for Cloud Cover, Temperature, and Wind Speed layers
    var regionalGrid by remember { mutableStateOf<RegionalWeatherGrid?>(null) }
    var isGridLoading by remember { mutableStateOf(false) }
    var gridError by remember { mutableStateOf<String?>(null) }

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

            // Continuous pan & pinch-zoom surface (pointerInput never restarts mid-drag)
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

                // 2. Dynamic RainViewer Precipitation Radar Tiles (aligned 1:1 in Web Mercator space)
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

                // 3. Map-anchored live regional overlays for Cloud Cover / Temperature / Wind Speed
                if (selectedLayer != RadarLayer.PRECIPITATION && regionalGrid != null) {
                    RegionalRadarLayerOverlay(
                        grid = regionalGrid!!,
                        selectedLayer = selectedLayer,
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
                        latToMercatorY = ::latToMercatorY
                    )
                }

                // 4. Current location pin projected cleanly onto the exact lat/lon coordinate (Precipitation tab only; other layers render active city marker)
                if (selectedLayer == RadarLayer.PRECIPITATION) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (pinScreenX in -32f..(size.width + 32f) && pinScreenY in -32f..(size.height + 32f)) {
                            val pos = Offset(pinScreenX, pinScreenY)
                            drawCircle(color = Color(0x442D8CFF), radius = 22f, center = pos)
                            drawCircle(color = Color.White, radius = 9f, center = pos)
                            drawCircle(color = Color(0xFF2D8CFF), radius = 6f, center = pos)
                        }
                    }
                }
            }

            // Top-left live timestamp & city badge
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .padding(end = 60.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xB80A1424))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(activeBadgeColor)
                )
                Text(
                    text = if (selectedLayer == RadarLayer.PRECIPITATION) {
                        "$cityName • $frameTimeLabel"
                    } else {
                        gridTimeLabel
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Right-side Zoom & Recenter controls
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xB80A1424)),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                IconButton(
                    onClick = {
                        haptics.tick()
                        zoomFloat = (zoomFloat.roundToInt() + 1).toFloat().coerceAtMost(MAX_ZOOM)
                    },
                    modifier = Modifier.testTag("radar_zoom_in")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Zoom in radar", tint = Color.White, modifier = Modifier.size(18.dp))
                }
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
                    Icon(Icons.Rounded.Remove, contentDescription = "Zoom out radar", tint = Color.White, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        haptics.confirm()
                        centerLat = latitude.coerceIn(MIN_MERCATOR_LAT, MAX_MERCATOR_LAT)
                        centerLon = longitude
                        zoomFloat = DEFAULT_ZOOM
                    },
                    modifier = Modifier.testTag("radar_recenter")
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = "Recenter map", tint = Color(0xFF7CC4FF), modifier = Modifier.size(18.dp))
                }
            }

            // Bottom-right OpenStreetMap & RainViewer attribution badge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x990A1424))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (selectedLayer == RadarLayer.PRECIPITATION) {
                        "© OpenStreetMap • RainViewer"
                    } else {
                        "© OpenStreetMap • Open-Meteo"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f)
                )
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

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.chipBg)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Radar History • $activeTimeLabel",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.onSkyPrimary.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xB80A1424))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = statusBadgeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = statusBadgeColor
                            )
                        }
                    }
                    SlimRadarSlider(
                        value = safeIndex.toFloat(),
                        valueRange = 0f..(frames.lastIndex.toFloat()),
                        activeColor = palette.accent,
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
                            color = palette.onSkySecondary.copy(alpha = 0.80f)
                        )
                        Text(
                            text = "Drag to rewind radar",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onSkySecondary.copy(alpha = 0.68f)
                        )
                        Text(
                            text = endLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onSkySecondary.copy(alpha = 0.80f)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.chipBg)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isLoading) "Loading radar timeline…" else "Pan map to explore",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onSkyPrimary.copy(alpha = 0.90f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xB80A1424))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = statusBadgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = statusBadgeColor
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.chipBg)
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
                    color = palette.onSkyPrimary.copy(alpha = 0.90f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xB80A1424))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = activeBadgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = activeBadgeColor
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
