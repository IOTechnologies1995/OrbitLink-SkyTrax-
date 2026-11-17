package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SatelliteAlt
import androidx.compose.material.icons.outlined.SettingsInputAntenna
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.AlertRuleType
import com.example.ui.OrbitLinkViewModel
import com.example.ui.components.ObserverLocationDialog
import com.example.ui.components.OrbitLinkTopBar
import com.example.ui.components.SatelliteInfoModalSheet
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.CatalogScreen
import com.example.ui.screens.DishAlignScreen
import com.example.ui.screens.OrbitScreen
import com.example.ui.theme.OrbitLinkTheme

private const val ROUTE_ORBIT = "orbit"
private const val ROUTE_DISH_ALIGN = "dish_align"
private const val ROUTE_ALERTS = "alerts"
private const val ROUTE_CATALOG = "catalog"

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navItems = listOf(
    NavDestinationItem(
        route = ROUTE_ORBIT,
        labelRes = R.string.nav_orbit,
        selectedIcon = Icons.Filled.Public,
        unselectedIcon = Icons.Outlined.Public,
        testTag = "nav_orbit"
    ),
    NavDestinationItem(
        route = ROUTE_DISH_ALIGN,
        labelRes = R.string.nav_align,
        selectedIcon = Icons.Filled.SettingsInputAntenna,
        unselectedIcon = Icons.Outlined.SettingsInputAntenna,
        testTag = "nav_dish_align"
    ),
    NavDestinationItem(
        route = ROUTE_ALERTS,
        labelRes = R.string.nav_alerts,
        selectedIcon = Icons.Filled.NotificationsActive,
        unselectedIcon = Icons.Outlined.NotificationsActive,
        testTag = "nav_alerts"
    ),
    NavDestinationItem(
        route = ROUTE_CATALOG,
        labelRes = R.string.nav_catalog,
        selectedIcon = Icons.Filled.SatelliteAlt,
        unselectedIcon = Icons.Outlined.SatelliteAlt,
        testTag = "nav_catalog"
    )
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: OrbitLinkViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            OrbitLinkTheme(darkTheme = state.isDarkMode) {
                OrbitLinkAppShell(
                    viewModel = viewModel,
                    state = state
                )
            }
        }
    }
}

@Composable
private fun OrbitLinkAppShell(
    viewModel: OrbitLinkViewModel,
    state: com.example.ui.OrbitLinkUiState
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                OrbitLinkTopBar(
                    currentTimeMillis = state.currentTimeMillis,
                    observer = state.observer,
                    isDarkMode = state.isDarkMode,
                    isSyncing = state.isSyncingTle,
                    onToggleDarkMode = viewModel::toggleDarkMode,
                    onOpenObserverPicker = { viewModel.setObserverDialogVisible(true) },
                    onSyncTle = viewModel::syncLiveTleCatalog
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { item ->
                            val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_ORBIT,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_ORBIT) {
                        OrbitScreen(
                            state = state,
                            onSelectSatellite = viewModel::selectSatellite,
                            onOpenSatelliteInfo = viewModel::openSatelliteInfo,
                            onAlignDish = { noradId ->
                                viewModel.selectDishTarget(noradId)
                                navigateToTab(ROUTE_DISH_ALIGN)
                            },
                            onSetViewMode = viewModel::setOrbitViewMode,
                            onSelectCategory = viewModel::setCategoryFilter,
                            onDismissAlertBanner = viewModel::dismissBannerAlert
                        )
                    }
                    composable(ROUTE_DISH_ALIGN) {
                        DishAlignScreen(
                            state = state,
                            sensorController = viewModel.sensorController,
                            onSelectDishTarget = viewModel::selectDishTarget,
                            onOpenSatelliteInfo = viewModel::openSatelliteInfo,
                            onSetManualGimbal = viewModel::setManualGimbalEnabled,
                            onUpdateManualGimbal = viewModel::updateManualGimbal,
                            onDishLockedPulse = viewModel::triggerDishLockHaptic
                        )
                    }
                    composable(ROUTE_ALERTS) {
                        AlertsScreen(
                            state = state,
                            onToggleSystemNotifications = viewModel::setSystemNotificationsEnabled,
                            onToggleRule = viewModel::toggleAlertRule,
                            onDeleteRule = viewModel::deleteAlertRule,
                            onAddRule = viewModel::addAlertRule,
                            onTriggerTestAlert = viewModel::triggerTestGlobalAlert,
                            onOpenSatelliteInfo = viewModel::openSatelliteInfo
                        )
                    }
                    composable(ROUTE_CATALOG) {
                        CatalogScreen(
                            state = state,
                            onSelectSatellite = viewModel::selectSatellite,
                            onOpenSatelliteInfo = viewModel::openSatelliteInfo,
                            onTogglePin = viewModel::togglePinSatellite,
                            onAlignDish = { noradId ->
                                viewModel.selectDishTarget(noradId)
                                navigateToTab(ROUTE_DISH_ALIGN)
                            },
                            onCreateAlert = { tel ->
                                viewModel.addAlertRule(
                                    title = "${tel.satellite.name} Pass Alert",
                                    type = AlertRuleType.PASS_ELEVATION,
                                    targetNoradId = tel.satellite.noradId,
                                    thresholdValue = 15.0
                                )
                                navigateToTab(ROUTE_ALERTS)
                            }
                        )
                    }
                }
            }
        }
    }

    if (state.showObserverDialog) {
        ObserverLocationDialog(
            currentObserver = state.observer,
            isFetchingGps = state.isFetchingGps,
            onDismiss = { viewModel.setObserverDialogVisible(false) },
            onRequestGps = viewModel::fetchGpsObserverLocation,
            onSaveLocation = viewModel::updateObserverLocation
        )
    }

    state.infoSheetTelemetry?.let { infoTel ->
        SatelliteInfoModalSheet(
            telemetry = infoTel,
            passes = state.selectedPasses,
            currentTimeMillis = state.currentTimeMillis,
            isPinned = state.pinnedNoradIds.contains(infoTel.satellite.noradId),
            onDismiss = viewModel::closeSatelliteInfo,
            onTogglePin = viewModel::togglePinSatellite,
            onAlignDish = { noradId ->
                viewModel.closeSatelliteInfo()
                viewModel.selectDishTarget(noradId)
                navigateToTab(ROUTE_DISH_ALIGN)
            },
            onCreateAlert = { tel ->
                viewModel.closeSatelliteInfo()
                viewModel.addAlertRule(
                    title = "${tel.satellite.name} Pass Alert",
                    type = AlertRuleType.PASS_ELEVATION,
                    targetNoradId = tel.satellite.noradId,
                    thresholdValue = 15.0
                )
                navigateToTab(ROUTE_ALERTS)
            }
        )
    }
}
