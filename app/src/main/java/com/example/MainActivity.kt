package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.runtime.CompositionLocalProvider
import com.example.ui.theme.LocalContentBottomPadding
import com.example.ui.theme.LocalSkyPalette
import com.example.ui.theme.ResolvedThemeStyle
import com.example.ui.theme.SkyPulseTheme
import com.example.weather.ui.WeatherViewModel
import com.example.weather.ui.components.DynamicWeatherBackdrop
import com.example.weather.ui.haptics.ProvideSkyPulseHaptics
import com.example.weather.ui.screens.ForecastScreen
import com.example.weather.ui.screens.HomeScreen
import com.example.weather.ui.screens.LocationsScreen
import com.example.weather.ui.screens.MoonDetailScreen
import com.example.weather.ui.screens.RadarScreen
import com.example.weather.ui.screens.SettingsScreen

const val ROUTE_MOON_DETAIL = "moon_detail"

enum class SkyPulseDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    FORECAST("forecast", "Forecast", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    RADAR("radar", "Radar", Icons.Rounded.Radar, Icons.Outlined.Radar),
    LOCATIONS("locations", "Locations", Icons.Rounded.LocationCity, Icons.Outlined.LocationCity),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        val initialLocationId = intent?.getStringExtra("extra_location_id")
        val initialOpenMoon = intent?.getBooleanExtra("extra_open_moon", false) == true
        setContent {
            SkyPulseApp(
                initialLocationId = initialLocationId,
                initialOpenMoon = initialOpenMoon
            )
        }
    }
}

@Composable
fun SkyPulseApp(
    initialLocationId: String? = null,
    initialOpenMoon: Boolean = false,
    viewModel: WeatherViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: SkyPulseDestination.HOME.route

    // If launched by tapping a native home-screen widget, jump directly to its city (and Moon screen for Moon widgets)
    LaunchedEffect(initialLocationId, initialOpenMoon) {
        if (!initialLocationId.isNullOrBlank()) {
            viewModel.selectLocation(initialLocationId)
        }
        if (initialOpenMoon) {
            navController.navigate(ROUTE_MOON_DETAIL) {
                launchSingleTop = true
            }
        }
    }

    // Keep active weather fresh on resume and pause weather animations when app goes to background
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppInForeground by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isAppInForeground = true
                Lifecycle.Event.ON_STOP -> isAppInForeground = false
                Lifecycle.Event.ON_RESUME -> {
                    isAppInForeground = true
                    viewModel.onAppResumed()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.detectCurrentLocation(silent = false)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.runLiveNotificationCheck()
    }

    val requestDetectLocation: () -> Unit = {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        )
    }

    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val navigateTo: (SkyPulseDestination) -> Unit = { dest ->
        if (dest == SkyPulseDestination.HOME) {
            if (currentRoute != SkyPulseDestination.HOME.route) {
                val popped = navController.popBackStack(SkyPulseDestination.HOME.route, inclusive = false)
                if (!popped) {
                    navController.navigate(SkyPulseDestination.HOME.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            inclusive = false
                            saveState = false
                        }
                        launchSingleTop = true
                        restoreState = false
                    }
                }
            }
        } else {
            val shouldSaveState = currentRoute != ROUTE_MOON_DETAIL
            navController.navigate(dest.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = shouldSaveState
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    SkyPulseTheme(
        themeMode = uiState.preferences.themeMode,
        skyMood = uiState.activeSkyMood,
        temperatureC = uiState.activeWeather?.current?.temperatureC
    ) {
        ProvideSkyPulseHaptics(enabled = uiState.preferences.hapticFeedbackEnabled) {
        val palette = LocalSkyPalette.current
        val view = LocalView.current
        SideEffect {
            val window = (view.context as? ComponentActivity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = palette.isLightSurface
            insetsController.isAppearanceLightNavigationBars = palette.isLightSurface
        }

        val isDetailOrDataRoute = currentRoute != SkyPulseDestination.HOME.route
        Box(modifier = Modifier.fillMaxSize()) {
            DynamicWeatherBackdrop(
                skyMood = uiState.activeSkyMood,
                temperatureC = uiState.activeWeather?.current?.temperatureC,
                weatherCode = uiState.activeWeather?.current?.weatherCode,
                precipitationMm = uiState.activeWeather?.current?.precipitationMm,
                windSpeedKmh = uiState.activeWeather?.current?.windSpeedKmh,
                animationsActive = isAppInForeground && uiState.preferences.animatedWeatherEnabled,
                subtleMode = isDetailOrDataRoute,
                modifier = Modifier.fillMaxSize()
            )

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 720.dp

                if (useNavigationRail) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.displayCutout)
                    ) {
                        SkyPulseNavigationRail(
                            currentRoute = currentRoute,
                            onSelect = navigateTo
                        )
                        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        CompositionLocalProvider(LocalContentBottomPadding provides (navBarBottom + 24.dp)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .statusBarsPadding()
                            ) {
                                SkyPulseNavHost(
                                    navController = navController,
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onRequestLocation = requestDetectLocation,
                                    onRequestNotifications = requestNotifications,
                                    onNavigate = navigateTo
                                )
                            }
                        }
                    }
                } else {
                    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val isFloatingGlass = palette.style == ResolvedThemeStyle.LIQUID_GLASS
                    val bottomClearance = if (isFloatingGlass) {
                        navBarBottom + 96.dp
                    } else {
                        navBarBottom + 80.dp
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        CompositionLocalProvider(LocalContentBottomPadding provides bottomClearance) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .statusBarsPadding()
                            ) {
                                SkyPulseNavHost(
                                    navController = navController,
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onRequestLocation = requestDetectLocation,
                                    onRequestNotifications = requestNotifications,
                                    onNavigate = navigateTo
                                )
                            }
                        }
                        SkyPulseBottomBar(
                            currentRoute = currentRoute,
                            onSelect = navigateTo,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
        }
    }
}

private fun tabOrderIndex(route: String?): Int =
    SkyPulseDestination.entries.indexOfFirst { it.route == route }

@Composable
private fun SkyPulseNavHost(
    navController: androidx.navigation.NavHostController,
    viewModel: WeatherViewModel,
    uiState: com.example.weather.ui.WeatherUiState,
    onRequestLocation: () -> Unit,
    onRequestNotifications: () -> Unit,
    onNavigate: (SkyPulseDestination) -> Unit
) {
    NavHost(
        navController = navController,
        startDestination = SkyPulseDestination.HOME.route,
        modifier = Modifier.fillMaxSize(),
        enterTransition = {
            val fromIdx = tabOrderIndex(initialState.destination.route)
            val toIdx = tabOrderIndex(targetState.destination.route)
            if (targetState.destination.route == ROUTE_MOON_DETAIL) {
                slideInVertically(tween(340, easing = FastOutSlowInEasing)) { it / 10 } +
                    scaleIn(tween(340, easing = FastOutSlowInEasing), initialScale = 0.96f) +
                    fadeIn(tween(260))
            } else if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                val dir = if (toIdx > fromIdx) 1 else -1
                slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { (it * 0.14f).toInt() * dir } +
                    fadeIn(tween(230))
            } else {
                fadeIn(tween(240))
            }
        },
        exitTransition = {
            val fromIdx = tabOrderIndex(initialState.destination.route)
            val toIdx = tabOrderIndex(targetState.destination.route)
            if (targetState.destination.route == ROUTE_MOON_DETAIL) {
                scaleOut(tween(300, easing = FastOutSlowInEasing), targetScale = 0.96f) +
                    fadeOut(tween(220))
            } else if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                val dir = if (toIdx > fromIdx) -1 else 1
                slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { (it * 0.10f).toInt() * dir } +
                    fadeOut(tween(190))
            } else {
                fadeOut(tween(200))
            }
        },
        popEnterTransition = {
            if (initialState.destination.route == ROUTE_MOON_DETAIL) {
                scaleIn(tween(300, easing = FastOutSlowInEasing), initialScale = 0.96f) +
                    fadeIn(tween(240))
            } else {
                fadeIn(tween(220))
            }
        },
        popExitTransition = {
            if (initialState.destination.route == ROUTE_MOON_DETAIL) {
                slideOutVertically(tween(300, easing = FastOutSlowInEasing)) { it / 10 } +
                    scaleOut(tween(280, easing = FastOutSlowInEasing), targetScale = 0.97f) +
                    fadeOut(tween(210))
            } else {
                fadeOut(tween(190))
            }
        }
    ) {
        composable(SkyPulseDestination.HOME.route) {
            HomeScreen(
                uiState = uiState,
                onRefresh = viewModel::refreshActiveWeather,
                onDetectLocation = onRequestLocation,
                onSetTempUnit = viewModel::setTempUnit,
                onNavigateToForecast = { onNavigate(SkyPulseDestination.FORECAST) },
                onNavigateToRadar = { onNavigate(SkyPulseDestination.RADAR) },
                onNavigateToLocations = { onNavigate(SkyPulseDestination.LOCATIONS) },
                onOpenMoonDetail = {
                    navController.navigate(ROUTE_MOON_DETAIL) {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable(ROUTE_MOON_DETAIL) {
            MoonDetailScreen(
                uiState = uiState,
                onBack = { navController.popBackStack() }
            )
        }
        composable(SkyPulseDestination.FORECAST.route) {
            ForecastScreen(
                uiState = uiState,
                onRefresh = viewModel::refreshActiveWeather
            )
        }
        composable(SkyPulseDestination.RADAR.route) {
            RadarScreen(
                uiState = uiState,
                onSelectLayer = viewModel::selectRadarLayer,
                onFrameIndexChange = viewModel::setRadarFrameIndex,
                onReloadRadar = viewModel::loadRadarTimeline,
                onDetectLocation = onRequestLocation,
                onSearchLocations = viewModel::searchRadarLocations
            )
        }
        composable(SkyPulseDestination.LOCATIONS.route) {
            LocationsScreen(
                uiState = uiState,
                onSearchQueryChange = viewModel::onSearchQueryChange,
                onAddCity = { city ->
                    viewModel.addAndSelectCity(city)
                    onNavigate(SkyPulseDestination.HOME)
                },
                onSelectCity = { id ->
                    viewModel.selectLocation(id)
                    onNavigate(SkyPulseDestination.HOME)
                },
                onRemoveCity = viewModel::removeSavedCity,
                onDetectLocation = onRequestLocation
            )
        }
        composable(SkyPulseDestination.SETTINGS.route) {
            SettingsScreen(
                uiState = uiState,
                onSetTempUnit = viewModel::setTempUnit,
                onSetWindUnit = viewModel::setWindUnit,
                onSetUse24Hour = viewModel::setUse24HourTime,
                onSetThemeMode = viewModel::setThemeMode,
                onSetAutoDetectLocation = viewModel::setAutoDetectLocation,
                onSetDefaultLocation = viewModel::setDefaultLocation,
                onSetRefreshInterval = viewModel::setRefreshInterval,
                onSetHapticFeedbackEnabled = viewModel::setHapticFeedbackEnabled,
                onSetAnimatedWeatherEnabled = viewModel::setAnimatedWeatherEnabled,
                onUpdateNotifications = viewModel::updateNotifications,
                onUpdateWidgetPreferences = viewModel::updateWidgetPreferences,
                onPinNativeWidget = viewModel::pinNativeWidget,
                onSyncWidgetsNow = viewModel::syncWidgetsNow,
                onNavigateToLocations = { onNavigate(SkyPulseDestination.LOCATIONS) },
                onRequestNotificationPermission = onRequestNotifications,
                onTestLiveNotificationCheck = viewModel::runLiveNotificationCheck,
                onClearCache = viewModel::clearWeatherCache
            )
        }
    }
}

@Composable
private fun SkyPulseBottomBar(
    currentRoute: String,
    onSelect: (SkyPulseDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSkyPalette.current
    val isGlass = palette.style == ResolvedThemeStyle.LIQUID_GLASS

    if (isGlass) {
        // Floating Apple Liquid Glass Pill Dock with spring-sliding active capsule
        Box(
            modifier = modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            val pillShape = RoundedCornerShape(28.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(10.dp, pillShape, ambientColor = Color(0x30000000), spotColor = Color(0x30000000))
                    .clip(pillShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0x52FFFFFF), palette.navBarBg, Color(0x66091729))
                        )
                    )
                    .border(
                        width = 1.1.dp,
                        brush = Brush.linearGradient(
                            listOf(palette.navBarBorder, Color(0x22FFFFFF), palette.navBarBorder)
                        ),
                        shape = pillShape
                    )
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                BottomBarItemsWithSlidingPill(currentRoute, onSelect, isGlass = true)
            }
        }
    } else {
        // Crisp Light or Sleek Dark Dock with spring-sliding active capsule
        Box(
            modifier = modifier
                .fillMaxWidth()
                .shadow(10.dp, ambientColor = Color(0x28000000), spotColor = Color(0x28000000))
                .background(palette.navBarBg)
                .border(width = 0.6.dp, color = palette.navBarBorder)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                BottomBarItemsWithSlidingPill(currentRoute, onSelect, isGlass = false)
            }
        }
    }
}

@Composable
private fun BottomBarItemsWithSlidingPill(
    currentRoute: String,
    onSelect: (SkyPulseDestination) -> Unit,
    isGlass: Boolean
) {
    val palette = LocalSkyPalette.current
    val density = LocalDensity.current
    val destinations = SkyPulseDestination.entries
    val selectedIdx = destinations.indexOfFirst { it.route == currentRoute }
    val animatedIdx by animateFloatAsState(
        targetValue = selectedIdx.coerceAtLeast(0).toFloat(),
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = 380f
        ),
        label = "nav_sliding_pill_idx"
    )
    val pillAlpha by animateFloatAsState(
        targetValue = if (selectedIdx >= 0) 1f else 0f,
        animationSpec = tween(180),
        label = "nav_sliding_pill_alpha"
    )
    var rowWidthPx by remember { mutableIntStateOf(0) }
    val slotWidthPx = if (rowWidthPx > 0) rowWidthPx.toFloat() / destinations.size else 0f
    val slotWidthDp = with(density) { slotWidthPx.toDp() }
    val activePillShape = RoundedCornerShape(22.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { rowWidthPx = it.width }
    ) {
        // Spring-driven sliding indicator pill behind the 5 equal-width tabs
        if (slotWidthPx > 0f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        translationX = animatedIdx * slotWidthPx
                        alpha = pillAlpha
                    }
            ) {
                Box(
                    modifier = Modifier
                        .width(slotWidthDp)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp)
                        .clip(activePillShape)
                        .background(
                            if (isGlass) {
                                Brush.linearGradient(
                                    colors = listOf(
                                        Color(0x56FFFFFF),
                                        palette.navActivePill,
                                        Color(0x28FFFFFF)
                                    )
                                )
                            } else {
                                Brush.verticalGradient(listOf(palette.navActivePill, palette.navActivePill))
                            }
                        )
                        .let { mod ->
                            if (isGlass) {
                                mod.border(
                                    width = 0.75.dp,
                                    brush = Brush.linearGradient(
                                        listOf(Color(0x99FFFFFF), Color(0x22FFFFFF), Color(0x55FFFFFF))
                                    ),
                                    shape = activePillShape
                                )
                            } else {
                                mod
                            }
                        }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            destinations.forEach { dest ->
                val selected = currentRoute == dest.route
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.10f else 1.0f,
                    animationSpec = spring(
                        dampingRatio = 0.56f,
                        stiffness = 460f
                    ),
                    label = "nav_icon_scale_${dest.route}"
                )
                val contentTint by animateColorAsState(
                    targetValue = if (selected) palette.navActiveContent else palette.navInactiveContent,
                    animationSpec = tween(220),
                    label = "nav_tint_${dest.route}"
                )
                val interactionSource = remember { MutableInteractionSource() }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(activePillShape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) { onSelect(dest) }
                        .padding(vertical = 6.dp, horizontal = 2.dp)
                        .testTag("nav_${dest.route}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = dest.label,
                        tint = contentTint,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = dest.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = contentTint,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }
    }
}

@Composable
private fun SkyPulseNavigationRail(
    currentRoute: String,
    onSelect: (SkyPulseDestination) -> Unit
) {
    val palette = LocalSkyPalette.current
    NavigationRail(
        modifier = Modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .width(88.dp),
        containerColor = palette.navBarBg,
        contentColor = palette.navActiveContent
    ) {
        Spacer(Modifier.height(12.dp))
        SkyPulseDestination.entries.forEach { dest ->
            val selected = currentRoute == dest.route
            NavigationRailItem(
                selected = selected,
                onClick = { onSelect(dest) },
                icon = {
                    Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = dest.label
                    )
                },
                label = {
                    Text(
                        text = dest.label,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = palette.navActiveContent,
                    selectedTextColor = palette.navActiveContent,
                    indicatorColor = palette.navActivePill,
                    unselectedIconColor = palette.navInactiveContent,
                    unselectedTextColor = palette.navInactiveContent
                ),
                modifier = Modifier.testTag("rail_${dest.route}")
            )
        }
    }
}
