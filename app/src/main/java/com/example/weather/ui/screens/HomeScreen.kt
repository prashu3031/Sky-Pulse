package com.example.weather.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldGood
import com.example.ui.theme.LocalContentBottomPadding
import com.example.ui.theme.LocalSkyPalette
import com.example.weather.astronomy.CompleteMoonSnapshot
import com.example.weather.model.AlertSeverity
import com.example.weather.model.InsightCategory
import com.example.weather.model.TempUnit
import com.example.weather.model.UserPreferences
import com.example.weather.model.WeatherBundle
import com.example.weather.model.WeatherFormatter
import com.example.weather.ui.WeatherUiState
import com.example.weather.ui.components.AqiSpectrumBar
import com.example.weather.ui.components.ForecastViewMode
import com.example.weather.ui.components.IosDailyModeCard
import com.example.weather.ui.components.IosHourlyModeCard
import com.example.weather.ui.components.MoonOverviewCard
import com.example.weather.ui.components.SolarPathArc
import com.example.weather.ui.components.SunriseSunsetHeroCard
import com.example.weather.ui.components.UvSpectrumBar
import com.example.weather.ui.components.WeatherConditionIcon
import com.example.weather.ui.components.WeatherGlassCard
import com.example.weather.ui.components.WeatherLoadingSkeleton
import com.example.weather.ui.components.WindCompassDial
import com.example.weather.ui.components.pressSpringScale
import com.example.weather.ui.haptics.LocalSkyPulseHaptics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    uiState: WeatherUiState,
    onRefresh: () -> Unit,
    onDetectLocation: () -> Unit,
    onSetTempUnit: (TempUnit) -> Unit,
    onNavigateToForecast: () -> Unit,
    onNavigateToRadar: () -> Unit,
    onNavigateToLocations: () -> Unit,
    onOpenMoonDetail: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bundle = uiState.activeWeather
    val prefs = uiState.preferences

    val viewState = when {
        uiState.isLoading && bundle == null -> HomeViewState.LOADING
        bundle == null && uiState.errorMessage != null -> HomeViewState.ERROR
        bundle != null -> HomeViewState.CONTENT
        else -> HomeViewState.LOADING
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Crossfade(
            targetState = viewState,
            animationSpec = tween(320),
            modifier = Modifier.fillMaxSize(),
            label = "home_load_crossfade"
        ) { state ->
            when (state) {
                HomeViewState.LOADING -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        WeatherLoadingSkeleton(modifier = Modifier.widthIn(max = 720.dp))
                    }
                }
                HomeViewState.ERROR -> {
                    val errorMsg = uiState.errorMessage ?: return@Crossfade
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        ErrorStateCard(
                            message = errorMsg,
                            onRetry = onRefresh,
                            modifier = Modifier
                                .widthIn(max = 520.dp)
                                .padding(24.dp)
                        )
                    }
                }
                HomeViewState.CONTENT -> {
                    val activeBundle = bundle ?: return@Crossfade
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        DashboardContent(
                            bundle = activeBundle,
                            prefs = prefs,
                            moonSnapshot = uiState.activeMoonSnapshot,
                            refreshWarningBanner = uiState.refreshWarningBanner,
                            isRefreshing = uiState.isRefreshing,
                            isDetectingLocation = uiState.isDetectingLocation,
                            onRefresh = onRefresh,
                            onDetectLocation = onDetectLocation,
                            onSetTempUnit = onSetTempUnit,
                            onNavigateToForecast = onNavigateToForecast,
                            onNavigateToLocations = onNavigateToLocations,
                            onOpenMoonDetail = onOpenMoonDetail
                        )
                    }
                }
            }
        }
    }
}

private enum class HomeViewState { LOADING, ERROR, CONTENT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardContent(
    bundle: WeatherBundle,
    prefs: UserPreferences,
    moonSnapshot: CompleteMoonSnapshot?,
    refreshWarningBanner: String?,
    isRefreshing: Boolean,
    isDetectingLocation: Boolean,
    onRefresh: () -> Unit,
    onDetectLocation: () -> Unit,
    onSetTempUnit: (TempUnit) -> Unit,
    onNavigateToForecast: () -> Unit,
    onNavigateToLocations: () -> Unit,
    onOpenMoonDetail: () -> Unit
) {
    val palette = LocalSkyPalette.current
    val bottomClearance = LocalContentBottomPadding.current
    val haptics = LocalSkyPulseHaptics.current
    val cur = bundle.current
    var forecastMode by remember { mutableStateOf(ForecastViewMode.CONDITIONS) }
    var showSolarSheet by remember { mutableStateOf(false) }

    val nowMillis by produceState(initialValue = System.currentTimeMillis(), bundle.fetchedAtMillis) {
        while (true) {
            delay(60_000L)
            value = System.currentTimeMillis()
        }
    }
    val isStaleOrCached = bundle.isFromCache || WeatherFormatter.isDataStale(bundle.fetchedAtMillis, nowMillis)
    val updatedText = remember(bundle.fetchedAtMillis, nowMillis, bundle.isFromCache) {
        val age = WeatherFormatter.formatAgeShort(bundle.fetchedAtMillis, nowMillis)
        val status = when {
            bundle.isFromCache -> "Cached"
            WeatherFormatter.isDataStale(bundle.fetchedAtMillis, nowMillis) -> "Stale"
            else -> "Live"
        }
        "$status • Updated $age"
    }

    val localDateDisplay = remember(cur.observationTimeIso, prefs.use24HourTime) {
        val datePart = cur.observationTimeIso.substringBefore("T")
        val timePart = WeatherFormatter.formatIsoClock(cur.observationTimeIso, prefs.use24HourTime)
        val parsed = runCatching {
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(datePart)
            if (d != null) SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(d) else datePart
        }.getOrDefault(datePart)
        "$parsed • $timePart"
    }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val heroParallaxSpanPx = with(density) { 210.dp.toPx() }

    val heroScrollProgress by remember(heroParallaxSpanPx) {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex >= 2 -> 1f
                listState.firstVisibleItemIndex == 1 -> {
                    (listState.firstVisibleItemScrollOffset / heroParallaxSpanPx).coerceIn(0f, 1f)
                }
                else -> {
                    ((listState.firstVisibleItemScrollOffset * 0.45f) / heroParallaxSpanPx).coerceIn(0f, 1f)
                }
            }
        }
    }
    val heroRawScrollPx by remember {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex >= 2 -> heroParallaxSpanPx
                listState.firstVisibleItemIndex == 1 -> listState.firstVisibleItemScrollOffset.toFloat()
                else -> listState.firstVisibleItemScrollOffset * 0.35f
            }
        }
    }
    val showCompactHeader by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex >= 2 ||
                (listState.firstVisibleItemIndex == 1 && listState.firstVisibleItemScrollOffset > heroParallaxSpanPx * 0.52f)
        }
    }

    val tempDisplayInt = WeatherFormatter.convertTempNumber(cur.temperatureC, prefs.tempUnit).roundToInt()

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 820.dp)
            .align(Alignment.TopCenter),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 10.dp,
            bottom = bottomClearance
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Top utility bar: GPS pill + Last updated + Refresh
        item {
            val switcherInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .pressSpringScale(switcherInteraction, pressedScale = 0.94f)
                        .clip(CircleShape)
                        .background(palette.chipBg)
                        .border(0.9.dp, palette.cardBorder, CircleShape)
                        .clickable(
                            interactionSource = switcherInteraction,
                            indication = androidx.compose.material3.ripple(),
                            onClick = onNavigateToLocations
                        )
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("home_city_switcher"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isStaleOrCached) AmberWarning else Color(0xFF34D399))
                    )
                    Text(
                        text = updatedText,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.onSkyPrimary
                    )
                }

                Row(
                    modifier = Modifier.offset(x = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((-6).dp)
                ) {
                    // Compact Quick °F | °C Toggle Pill with spring-sliding active thumb
                    val unitPillShape = RoundedCornerShape(18.dp)
                    val isF = prefs.tempUnit == TempUnit.FAHRENHEIT
                    val thumbPos by animateFloatAsState(
                        targetValue = if (isF) 0f else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 460f),
                        label = "unit_toggle_slide"
                    )
                    var unitPillWidthPx by remember { mutableIntStateOf(0) }
                    val halfWidthDp = with(density) { (unitPillWidthPx / 2f).toDp() }
                    val textColorF by animateColorAsState(
                        targetValue = if (isF) palette.onSkyPrimary else palette.onSkySecondary.copy(alpha = 0.72f),
                        animationSpec = tween(200),
                        label = "unit_f_color"
                    )
                    val textColorC by animateColorAsState(
                        targetValue = if (!isF) palette.onSkyPrimary else palette.onSkySecondary.copy(alpha = 0.72f),
                        animationSpec = tween(200),
                        label = "unit_c_color"
                    )

                    Box(
                        modifier = Modifier
                            .padding(end = 7.dp)
                            .clip(unitPillShape)
                            .background(palette.chipBg)
                            .border(0.8.dp, palette.cardBorder, unitPillShape)
                            .padding(2.dp)
                            .onSizeChanged { unitPillWidthPx = it.width }
                    ) {
                        if (unitPillWidthPx > 0) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .graphicsLayer {
                                        translationX = thumbPos * (unitPillWidthPx / 2f)
                                    }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(halfWidthDp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(palette.chipActiveBg)
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        haptics.confirm()
                                        onSetTempUnit(TempUnit.FAHRENHEIT)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("home_temp_unit_f")
                            ) {
                                Text(
                                    text = "°F",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isF) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = textColorF
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        haptics.confirm()
                                        onSetTempUnit(TempUnit.CELSIUS)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("home_temp_unit_c")
                            ) {
                                Text(
                                    text = "°C",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (!isF) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = textColorC
                                )
                            }
                        }
                    }

                    val gpsInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = onDetectLocation,
                        interactionSource = gpsInteraction,
                        modifier = Modifier.testTag("home_gps_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .pressSpringScale(gpsInteraction, pressedScale = 0.88f)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(palette.chipBg)
                                .border(0.8.dp, palette.cardBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isDetectingLocation) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = palette.onSkyPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.MyLocation,
                                    contentDescription = "Detect current location",
                                    tint = palette.onSkyPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    val refreshInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = onRefresh,
                        interactionSource = refreshInteraction,
                        modifier = Modifier.testTag("home_refresh_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .pressSpringScale(refreshInteraction, pressedScale = 0.88f)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(palette.chipBg)
                                .border(0.8.dp, palette.cardBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = palette.onSkyPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "Refresh live weather",
                                    tint = palette.onSkyPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Hero Apple Weather Temperature Section — GPU parallax + rolling digits
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val p = heroScrollProgress
                        translationY = heroRawScrollPx * 0.28f
                        val scale = 1f - (p * 0.14f)
                        scaleX = scale
                        scaleY = scale
                        alpha = (1f - p * 1.18f).coerceIn(0f, 1f)
                    }
                    .padding(top = 4.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedContent(
                    targetState = bundle.location.id to bundle.location.name,
                    transitionSpec = {
                        (fadeIn(tween(260)) + slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 4 }) togetherWith
                            (fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 4 })
                    },
                    label = "hero_city_name"
                ) { (_, cityName) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (bundle.location.isCurrentLocation) {
                            Icon(
                                Icons.Rounded.MyLocation,
                                contentDescription = "GPS Location",
                                tint = palette.onSkyPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = cityName,
                            style = MaterialTheme.typography.headlineLarge,
                            color = palette.onSkyPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (bundle.location.subtitle.isNotBlank()) {
                    Text(
                        text = bundle.location.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onSkySecondary.copy(alpha = 0.82f)
                    )
                }

                Spacer(Modifier.height(4.dp))

                AnimatedContent(
                    targetState = tempDisplayInt,
                    transitionSpec = {
                        if (targetState > initialState) {
                            (slideInVertically(tween(300, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(240))) togetherWith
                                (slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { -it / 3 } + fadeOut(tween(180)))
                        } else {
                            (slideInVertically(tween(300, easing = FastOutSlowInEasing)) { -it / 3 } + fadeIn(tween(240))) togetherWith
                                (slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { it / 3 } + fadeOut(tween(180)))
                        }
                    },
                    label = "hero_temp_roll"
                ) { tempVal ->
                    Text(
                        text = "$tempVal°",
                        style = MaterialTheme.typography.displayLarge,
                        color = palette.onSkyPrimary,
                        modifier = Modifier.testTag("hero_temperature")
                    )
                }

                AnimatedContent(
                    targetState = Triple(cur.condition, cur.isDay, cur.condition.label),
                    transitionSpec = {
                        (scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.86f) + fadeIn(tween(240))) togetherWith
                            (scaleOut(tween(180), targetScale = 0.90f) + fadeOut(tween(160)))
                    },
                    label = "hero_condition_swap"
                ) { (cond, isDay, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WeatherConditionIcon(cond, isDay, size = 24.dp, windSpeedKmh = cur.windSpeedKmh)
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.onSkyPrimary
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                AnimatedContent(
                    targetState = "H:${WeatherFormatter.formatTemp(cur.todayHighC, prefs.tempUnit)}   " +
                        "L:${WeatherFormatter.formatTemp(cur.todayLowC, prefs.tempUnit)}   •   " +
                        "Feels like ${WeatherFormatter.formatTemp(cur.feelsLikeC, prefs.tempUnit)}",
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                    label = "hero_hl_fade"
                ) { hlText ->
                    Text(
                        text = hlText,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.onSkySecondary
                    )
                }

                Spacer(Modifier.height(3.dp))

                Text(
                    text = localDateDisplay,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.onSkySecondary.copy(alpha = 0.84f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Soft non-blocking freshness warning when live refresh fails while cached data is retained
        if (refreshWarningBanner != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AmberWarning.copy(alpha = 0.18f))
                        .border(0.8.dp, AmberWarning.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = AmberWarning,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = refreshWarningBanner,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.onSkyPrimary
                    )
                }
            }
        }

        // 3. Active Weather Alerts Banner (distinguishes Official NWS Alerts vs Model Advisories)
        if (bundle.alerts.isNotEmpty()) {
            item {
                val alert = bundle.alerts.first()
                val severityColor = when {
                    !alert.isOfficialAlert -> Color(0xFF60A5FA)
                    alert.severity == AlertSeverity.EXTREME || alert.severity == AlertSeverity.WARNING -> CoralAlert
                    alert.severity == AlertSeverity.WATCH -> AmberWarning
                    else -> Color(0xFF60A5FA)
                }
                val badgeLabel = if (alert.isOfficialAlert) {
                    "OFFICIAL • ${alert.severity.name}"
                } else {
                    "ADVISORY"
                }
                WeatherGlassCard(
                    title = alert.title,
                    titleIcon = Icons.Rounded.WarningAmber,
                    trailingHeader = {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(severityColor.copy(alpha = 0.25f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = severityColor
                            )
                        }
                    }
                ) {
                    Text(
                        text = alert.headline,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.onSkyPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = alert.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.onSkySecondary.copy(alpha = 0.85f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 4. Smart Weather Insights (from real live forecast data)
        if (bundle.insights.isNotEmpty()) {
            item {
                WeatherGlassCard(
                    title = "Smart Weather Insights",
                    titleIcon = Icons.Rounded.Lightbulb
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val insights = bundle.insights.take(3)
                        insights.forEachIndexed { idx, insight ->
                            val (icon, tint) = when (insight.category) {
                                InsightCategory.RAIN -> Icons.Rounded.Umbrella to Color(0xFF38BDF8)
                                InsightCategory.UV -> Icons.Rounded.WbSunny to Color(0xFFFBBF24)
                                InsightCategory.WIND -> Icons.Rounded.Air to Color(0xFF2DD4BF)
                                InsightCategory.TEMP_DROP -> Icons.Rounded.DeviceThermostat to AmberWarning
                                InsightCategory.AQI -> Icons.Rounded.Grain to EmeraldGood
                                else -> Icons.Rounded.Lightbulb to palette.accent
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(tint.copy(alpha = if (palette.isLightSurface) 0.16f else 0.20f))
                                        .border(0.8.dp, tint.copy(alpha = 0.35f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = insight.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = palette.onSkyPrimary
                                    )
                                    Text(
                                        text = insight.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.onSkySecondary.copy(alpha = 0.88f)
                                    )
                                }
                            }
                            if (idx < insights.lastIndex) {
                                HorizontalDivider(color = palette.divider)
                            }
                        }
                    }
                }
            }
        }

        // 5. iOS Weather-Style Hourly Card with 3-Mode Toggle (Conditions / Precipitation / Wind)
        item {
            IosHourlyModeCard(
                bundle = bundle,
                prefs = prefs,
                selectedMode = forecastMode,
                onSelectMode = { forecastMode = it }
            )
        }

        // 6. Synchronized 10-Day Forecast Card (switches between Temp Range / Rain Capsules / Wind Sparkline)
        item {
            IosDailyModeCard(
                bundle = bundle,
                prefs = prefs,
                selectedMode = forecastMode,
                onOpenFullForecast = onNavigateToForecast
            )
        }

        // 8. Air Quality Full Card (when supported)
        bundle.airQuality?.let { aqi ->
            item {
                WeatherGlassCard(
                    title = "Air Quality (US AQI)",
                    titleIcon = Icons.Rounded.Grain
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${aqi.usAqi} • ${aqi.category}",
                                style = MaterialTheme.typography.headlineSmall,
                                color = palette.onSkyPrimary
                            )
                            Text(
                                text = aqi.healthRecommendation,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.onSkySecondary.copy(alpha = 0.84f)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    AqiSpectrumBar(usAqi = aqi.usAqi)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        PollutantChip("PM2.5", aqi.pm25?.let { String.format("%.1f", it) } ?: "—")
                        PollutantChip("PM10", aqi.pm10?.let { String.format("%.1f", it) } ?: "—")
                        PollutantChip("O₃", aqi.ozone?.let { String.format("%.0f", it) } ?: "—")
                        PollutantChip("NO₂", aqi.nitrogenDioxide?.let { String.format("%.1f", it) } ?: "—")
                    }
                }
            }
        }

        // 9. Apple Weather Uniform Bento Metrics Grid (2x4 identical-shape tiles)
        item {
            val tileHeight = 188.dp
            val gridGap = 12.dp
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(gridGap)
            ) {
                // Row 1: UV Index & Sunrise/Sunset
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gridGap)
                ) {
                    val (uvCat, uvAdvice) = WeatherFormatter.uvCategory(cur.uvIndex)
                    WeatherGlassCard(
                        title = "UV Index",
                        titleIcon = Icons.Rounded.WbSunny,
                        modifier = Modifier
                            .weight(1f)
                            .height(tileHeight)
                    ) {
                        Text(
                            text = "${cur.uvIndex.roundToInt()}",
                            style = MaterialTheme.typography.headlineLarge,
                            color = palette.onSkyPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = uvCat,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.accent,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(8.dp))
                        UvSpectrumBar(cur.uvIndex)
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = uvAdvice,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    WeatherGlassCard(
                        title = "Sunrise & Sunset",
                        titleIcon = Icons.Rounded.WbTwilight,
                        trailingHeader = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Open detailed solar path",
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        onClick = {
                            haptics.confirm()
                            showSolarSheet = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(tileHeight)
                            .testTag("home_sunrise_grid_card")
                    ) {
                        Text(
                            text = WeatherFormatter.formatIsoClock(cur.sunsetIso, prefs.use24HourTime),
                            style = MaterialTheme.typography.headlineSmall,
                            color = palette.onSkyPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "Sunset",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onSkySecondary.copy(alpha = 0.82f),
                            maxLines = 1
                        )
                        Spacer(Modifier.height(2.dp))
                        SolarPathArc(
                            nowIso = cur.observationTimeIso,
                            sunriseIso = cur.sunriseIso,
                            sunsetIso = cur.sunsetIso
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "Sunrise: ${WeatherFormatter.formatIsoClock(cur.sunriseIso, prefs.use24HourTime)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Row 2: Wind & Feels Like
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gridGap)
                ) {
                    WeatherGlassCard(
                        title = "Wind",
                        titleIcon = Icons.Rounded.Air,
                        modifier = Modifier
                            .weight(1f)
                            .height(tileHeight)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            WindCompassDial(
                                windDirectionDeg = cur.windDirectionDeg,
                                windSpeedText = WeatherFormatter.formatWind(cur.windSpeedKmh, prefs.windUnit),
                                dialSize = 94.dp
                            )
                        }
                        Text(
                            text = "Gusts: ${WeatherFormatter.formatWind(cur.windGustsKmh, prefs.windUnit)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val diffC = cur.feelsLikeC - cur.temperatureC
                    val feelsNote = when {
                        abs(diffC) < 1.2 -> "Similar to the actual temperature."
                        diffC < 0 -> "Wind is making it feel cooler than actual."
                        else -> "Humidity is making it feel warmer."
                    }
                    WeatherGlassCard(
                        title = "Feels Like",
                        titleIcon = Icons.Rounded.DeviceThermostat,
                        modifier = Modifier
                            .weight(1f)
                            .height(tileHeight)
                    ) {
                        Text(
                            text = WeatherFormatter.formatTemp(cur.feelsLikeC, prefs.tempUnit),
                            style = MaterialTheme.typography.headlineLarge,
                            color = palette.onSkyPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "Actual: ${WeatherFormatter.formatTemp(cur.temperatureC, prefs.tempUnit, true)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.accent,
                            maxLines = 1
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = feelsNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Row 3: Humidity & Visibility
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gridGap)
                ) {
                    WeatherGlassCard(
                        title = "Humidity",
                        titleIcon = Icons.Rounded.WaterDrop,
                        modifier = Modifier
                            .weight(1f)
                            .height(tileHeight)
                    ) {
                        Text(
                            text = "${cur.humidityPct}%",
                            style = MaterialTheme.typography.headlineLarge,
                            color = palette.onSkyPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = when {
                                cur.humidityPct >= 75 -> "Humid"
                                cur.humidityPct <= 30 -> "Dry air"
                                else -> "Comfortable"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.accent,
                            maxLines = 1
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "The dew point is ${WeatherFormatter.formatTemp(cur.dewPointC, prefs.tempUnit, true)} right now.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    WeatherGlassCard(
                        title = "Visibility",
                        titleIcon = Icons.Rounded.Visibility,
                        modifier = Modifier
                            .weight(1f)
                            .height(tileHeight)
                    ) {
                        Text(
                            text = WeatherFormatter.formatVisibility(cur.visibilityKm, prefs.windUnit),
                            style = MaterialTheme.typography.headlineLarge,
                            color = palette.onSkyPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = when {
                                cur.visibilityKm >= 12.0 -> "Clear"
                                cur.visibilityKm >= 6.0 -> "Good"
                                else -> "Low visibility"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.accent,
                            maxLines = 1
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = when {
                                cur.visibilityKm >= 12.0 -> "Perfectly clear view."
                                cur.visibilityKm >= 6.0 -> "Good visibility."
                                else -> "Reduced visibility due to mist or haze."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Row 4: Pressure & Cloud Cover
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gridGap)
                ) {
                    WeatherGlassCard(
                        title = "Pressure",
                        titleIcon = Icons.Rounded.Compress,
                        modifier = Modifier
                            .weight(1f)
                            .height(tileHeight)
                    ) {
                        Text(
                            text = "${cur.pressureHpa.roundToInt()}",
                            style = MaterialTheme.typography.headlineLarge,
                            color = palette.onSkyPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "hPa",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.accent,
                            maxLines = 1
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = when {
                                cur.pressureHpa >= 1020 -> "High pressure • Settled skies"
                                cur.pressureHpa <= 1005 -> "Low pressure • Unsettled system"
                                else -> "Normal atmospheric pressure"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    WeatherGlassCard(
                        title = "Cloud Cover",
                        titleIcon = Icons.Rounded.WbSunny,
                        modifier = Modifier
                            .weight(1f)
                            .height(tileHeight)
                    ) {
                        Text(
                            text = "${cur.cloudCoverPct}%",
                            style = MaterialTheme.typography.headlineLarge,
                            color = palette.onSkyPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = when {
                                cur.cloudCoverPct >= 80 -> "Overcast"
                                cur.cloudCoverPct >= 40 -> "Partly cloudy"
                                else -> "Mostly clear"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.accent,
                            maxLines = 1
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "Precip now: ${String.format("%.1f", cur.precipitationMm)} mm",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.onSkySecondary.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 10. Moon & Astronomy Overview Card (shares identical snapshot with MoonDetailScreen)
        item {
            MoonOverviewCard(
                bundle = bundle,
                prefs = prefs,
                sharedSnapshot = moonSnapshot,
                onOpenMoonDetail = onOpenMoonDetail
            )
        }
    }

    // Compact Sticky Glass Header — glides in smoothly when hero scrolls out of view
    AnimatedVisibility(
        visible = showCompactHeader,
        enter = fadeIn(tween(220)) + slideInVertically(
            spring(dampingRatio = 0.80f, stiffness = 420f)
        ) { -it / 2 },
        exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { -it / 2 },
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 8.dp, start = 16.dp, end = 16.dp)
            .widthIn(max = 520.dp)
    ) {
        val headerInteraction = remember { MutableInteractionSource() }
        val isGlassStyle = palette.style == com.example.ui.theme.ResolvedThemeStyle.LIQUID_GLASS
        Row(
            modifier = Modifier
                .pressSpringScale(headerInteraction, pressedScale = 0.96f)
                .clip(CircleShape)
                .background(
                    if (isGlassStyle) {
                        Brush.linearGradient(
                            colors = listOf(Color(0x5A0A1A30), Color(0x460D213B))
                        )
                    } else {
                        Brush.verticalGradient(listOf(palette.navBarBg, palette.navBarBg))
                    }
                )
                .border(
                    width = 0.95.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            if (isGlassStyle) Color(0x99FFFFFF) else palette.cardBorder,
                            if (isGlassStyle) Color(0x30FFFFFF) else palette.cardBorderSecondary,
                            if (isGlassStyle) Color(0x66FFFFFF) else palette.cardBorder
                        )
                    ),
                    shape = CircleShape
                )
                .clickable(
                    interactionSource = headerInteraction,
                    indication = androidx.compose.material3.ripple()
                ) {
                    haptics.tick()
                    coroutineScope.launch {
                        listState.animateScrollToItem(0)
                    }
                }
                .padding(horizontal = 16.dp, vertical = 9.dp)
                .testTag("home_compact_sticky_header"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (bundle.location.isCurrentLocation) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = null,
                    tint = if (isGlassStyle) Color.White else palette.onSkyPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = bundle.location.name,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (isGlassStyle) Color.White else palette.onSkyPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "•",
                style = MaterialTheme.typography.labelMedium,
                color = (if (isGlassStyle) Color.White else palette.onSkySecondary).copy(alpha = 0.55f)
            )
            WeatherConditionIcon(cur.condition, cur.isDay, size = 18.dp, windSpeedKmh = cur.windSpeedKmh)
            AnimatedContent(
                targetState = tempDisplayInt,
                transitionSpec = {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                },
                label = "sticky_temp_fade"
            ) { t ->
                Text(
                    text = "$t°",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isGlassStyle) Color.White else palette.onSkyPrimary
                )
            }
        }
    }
    }
    }

    // Detailed Interactive Solar Visualization Sheet opened from the Sunrise & Sunset Conditions card
    if (showSolarSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSolarSheet = false },
            sheetState = sheetState,
            containerColor = if (palette.isLightSurface) Color(0xFFF3F8FE) else Color(0xFF0C1829),
            contentColor = palette.onSkyPrimary,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Solar Path & Daylight",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = palette.onSkyPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                SunriseSunsetHeroCard(
                    bundle = bundle,
                    prefs = prefs,
                    sharedSolar = moonSnapshot?.solar
                )
                Text(
                    text = "Drag across the curve to explore solar altitude, golden hour, and countdown times.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onSkySecondary.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun PollutantChip(label: String, value: String) {
    val palette = LocalSkyPalette.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.chipBg)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = palette.onSkySecondary.copy(alpha = 0.78f))
        Text(value, style = MaterialTheme.typography.labelLarge, color = palette.onSkyPrimary)
    }
}

@Composable
fun ErrorStateCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    WeatherGlassCard(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(36.dp))
            Text("Weather Feed Unavailable", style = MaterialTheme.typography.titleLarge, color = palette.onSkyPrimary)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = palette.onSkySecondary, textAlign = TextAlign.Center)
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0E2A4D)),
                modifier = Modifier.testTag("error_retry_button")
            ) {
                Text("Retry Live Fetch", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

fun formatDayShort(dateIso: String): String {
    return runCatching {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIso)
        if (parsed != null) SimpleDateFormat("EEE", Locale.getDefault()).format(parsed) else dateIso
    }.getOrDefault(dateIso)
}

fun formatDayAndDate(dateIso: String): String {
    return runCatching {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIso)
        if (parsed != null) SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(parsed) else dateIso
    }.getOrDefault(dateIso)
}
