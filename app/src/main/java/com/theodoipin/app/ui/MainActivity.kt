package com.theodoipin.app.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.theodoipin.app.R
import com.theodoipin.app.TheoDoiPinApplication
import com.theodoipin.app.domain.model.TrackingMode
import com.theodoipin.app.ui.navigation.PinDestination
import com.theodoipin.app.ui.screens.AlertsScreen
import com.theodoipin.app.ui.screens.AppsScreen
import com.theodoipin.app.ui.screens.ChargingScreen
import com.theodoipin.app.ui.screens.OverviewScreen
import com.theodoipin.app.ui.screens.SettingsScreen
import com.theodoipin.app.ui.theme.PinTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val appContainer by lazy {
        (application as TheoDoiPinApplication).appContainer
    }

    private val mainViewModel: PinMainViewModel by viewModels {
        PinMainViewModel.Factory(appContainer)
    }

    private var hasUsagePermissionState by mutableStateOf(false)
    private var hasNotificationPermissionState by mutableStateOf(true)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermissionState = granted || appContainer.alertNotifier.hasNotificationPermission()
    }

    override fun onStart() {
        super.onStart()
        hasUsagePermissionState = appContainer.usageEventsReader.hasUsageAccessPermission()
        hasNotificationPermissionState = appContainer.alertNotifier.hasNotificationPermission()
        lifecycleScope.launch(Dispatchers.IO) {
            appContainer.trackingCoordinator.onAppForegrounded()
        }
    }

    override fun onResume() {
        super.onResume()
        val usageGranted = appContainer.usageEventsReader.hasUsageAccessPermission()
        if (usageGranted != hasUsagePermissionState) {
            hasUsagePermissionState = usageGranted
            if (usageGranted) {
                mainViewModel.syncUsageNow()
            }
        }
        hasNotificationPermissionState = appContainer.alertNotifier.hasNotificationPermission()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val languageManager = appContainer.languageManager
        val usageReader = appContainer.usageEventsReader
        hasUsagePermissionState = usageReader.hasUsageAccessPermission()
        hasNotificationPermissionState = appContainer.alertNotifier.hasNotificationPermission()

        setContent {
            val activeLanguage by mainViewModel.activeLanguage.collectAsStateWithLifecycle()
            val activeTheme by mainViewModel.activeTheme.collectAsStateWithLifecycle()
            val trackingMode by mainViewModel.trackingMode.collectAsStateWithLifecycle()
            val hasSeenAccurateDialog by mainViewModel.hasSeenAccurateDialog.collectAsStateWithLifecycle()

            LaunchedEffect(activeLanguage) {
                Locale.setDefault(activeLanguage.toLocale())
                languageManager.applyLanguage(activeLanguage)
            }

            PinTheme(themeMode = activeTheme) {
                if (!hasSeenAccurateDialog && trackingMode == TrackingMode.ACCURATE) {
                    AlertDialog(
                        onDismissRequest = { mainViewModel.markAccurateExplanationSeen() },
                        title = { Text(stringResource(R.string.dialog_accurate_first_title)) },
                        text = { Text(stringResource(R.string.dialog_accurate_first_body)) },
                        confirmButton = {
                            TextButton(onClick = { mainViewModel.markAccurateExplanationSeen() }) {
                                Text(stringResource(R.string.action_got_it))
                            }
                        }
                    )
                }

                TheoDoiPinAppShell(
                    viewModel = mainViewModel,
                    hasUsagePermission = hasUsagePermissionState,
                    hasNotificationPermission = hasNotificationPermissionState,
                    onOpenUsageSettings = {
                        try {
                            startActivity(usageReader.buildUsageAccessSettingsIntent())
                        } catch (_: ActivityNotFoundException) {
                            startActivity(usageReader.buildFallbackUsageAccessIntent())
                        }
                    },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun TheoDoiPinAppShell(
    viewModel: PinMainViewModel,
    hasUsagePermission: Boolean,
    hasNotificationPermission: Boolean,
    onOpenUsageSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val activeLanguage by viewModel.activeLanguage.collectAsStateWithLifecycle()
    val activeTheme by viewModel.activeTheme.collectAsStateWithLifecycle()
    val trackingMode by viewModel.trackingMode.collectAsStateWithLifecycle()
    val samplingIntervalSeconds by viewModel.samplingIntervalSeconds.collectAsStateWithLifecycle()
    val manualCapacityMah by viewModel.manualCapacityMah.collectAsStateWithLifecycle()
    val designCapacityMah by viewModel.designCapacityMah.collectAsStateWithLifecycle()
    val latestReading by viewModel.latestReading.collectAsStateWithLifecycle()
    val sampleCount by viewModel.sampleCount.collectAsStateWithLifecycle()
    val gapCount by viewModel.gapCount.collectAsStateWithLifecycle()
    val battery24hChart by viewModel.battery24hChart.collectAsStateWithLifecycle()
    val selectedChargingPeriod by viewModel.selectedChargingPeriod.collectAsStateWithLifecycle()
    val periodChargingStats by viewModel.periodChargingStats.collectAsStateWithLifecycle()
    val overviewStats7d by viewModel.overviewStats7d.collectAsStateWithLifecycle()
    val recentChargingSessions by viewModel.recentChargingSessions.collectAsStateWithLifecycle()
    val selectedBarWindowDays by viewModel.selectedBarWindowDays.collectAsStateWithLifecycle()
    val dailyBarStats by viewModel.dailyBarStats.collectAsStateWithLifecycle()
    val selectedAppsPeriod by viewModel.selectedAppsPeriod.collectAsStateWithLifecycle()
    val drainSummaryForApps by viewModel.drainSummaryForApps.collectAsStateWithLifecycle()
    val overviewDrainSummary7d by viewModel.overviewDrainSummary7d.collectAsStateWithLifecycle()
    val batteryHealthEstimate by viewModel.batteryHealthEstimate.collectAsStateWithLifecycle()
    val topAppsChartEntries by viewModel.topAppsChartEntries.collectAsStateWithLifecycle()
    val selectedTopAppMetric by viewModel.selectedTopAppMetric.collectAsStateWithLifecycle()
    val alertConfig by viewModel.alertConfig.collectAsStateWithLifecycle()
    val recentAlerts by viewModel.recentAlerts.collectAsStateWithLifecycle()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar {
                        PinDestination.entries.forEach { destination ->
                            val label = stringResource(destination.labelRes)
                            val tabCd = stringResource(R.string.cd_nav_tab_format, label)
                            val selected = currentDestination?.hierarchy?.any {
                                it.route == destination.route
                            } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(navController, destination) },
                                icon = {
                                    Icon(
                                        painter = painterResource(destination.iconRes),
                                        contentDescription = null
                                    )
                                },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.5.sp,
                                            lineHeight = 13.sp
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.semantics { contentDescription = tabCd }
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
                if (useNavigationRail) {
                    NavigationRail {
                        PinDestination.entries.forEach { destination ->
                            val label = stringResource(destination.labelRes)
                            val tabCd = stringResource(R.string.cd_nav_tab_format, label)
                            val selected = currentDestination?.hierarchy?.any {
                                it.route == destination.route
                            } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(navController, destination) },
                                icon = {
                                    Icon(
                                        painter = painterResource(destination.iconRes),
                                        contentDescription = null
                                    )
                                },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.semantics { contentDescription = tabCd }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = PinDestination.OVERVIEW.route,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(PinDestination.OVERVIEW.route) {
                        OverviewScreen(
                            latestReading = latestReading,
                            chart24hData = battery24hChart,
                            stats7d = overviewStats7d,
                            drainSummary = overviewDrainSummary7d,
                            batteryHealth = batteryHealthEstimate,
                            designCapacityMah = designCapacityMah,
                            sampleCount = sampleCount,
                            gapCount = gapCount,
                            trackingMode = trackingMode,
                            activeLanguage = activeLanguage,
                            onRefreshNow = { viewModel.refreshNow() },
                            onSaveDesignCapacity = { viewModel.setDesignCapacityMah(it) }
                        )
                    }
                    composable(PinDestination.CHARGING.route) {
                        ChargingScreen(
                            sessions = recentChargingSessions,
                            selectedPeriod = selectedChargingPeriod,
                            periodStats = periodChargingStats,
                            dailyBarStats = dailyBarStats,
                            selectedBarWindowDays = selectedBarWindowDays,
                            activeLanguage = activeLanguage,
                            onSelectPeriod = { viewModel.selectChargingPeriod(it) },
                            onSelectBarWindowDays = { viewModel.selectBarWindowDays(it) }
                        )
                    }
                    composable(PinDestination.APPS.route) {
                        AppsScreen(
                            hasUsagePermission = hasUsagePermission,
                            selectedPeriod = selectedAppsPeriod,
                            drainSummary = drainSummaryForApps,
                            topAppsChartEntries = topAppsChartEntries,
                            selectedMetric = selectedTopAppMetric,
                            activeLanguage = activeLanguage,
                            appInfoResolver = viewModel.appInfoResolver,
                            onSelectPeriod = { viewModel.selectAppsPeriod(it) },
                            onSelectMetric = { viewModel.selectTopAppMetric(it) },
                            onOpenUsageSettings = onOpenUsageSettings,
                            onSyncNow = { viewModel.syncUsageNow() }
                        )
                    }
                    composable(PinDestination.ALERTS.route) {
                        AlertsScreen(
                            alertConfig = alertConfig,
                            recentAlerts = recentAlerts,
                            hasNotificationPermission = hasNotificationPermission,
                            activeLanguage = activeLanguage,
                            appInfoResolver = viewModel.appInfoResolver,
                            onRequestNotificationPermission = onRequestNotificationPermission,
                            onUpdateAlertConfig = { viewModel.updateAlertConfig(it) }
                        )
                    }
                    composable(PinDestination.SETTINGS.route) {
                        SettingsScreen(
                            activeLanguage = activeLanguage,
                            activeTheme = activeTheme,
                            trackingMode = trackingMode,
                            samplingIntervalSeconds = samplingIntervalSeconds,
                            manualCapacityMah = manualCapacityMah,
                            designCapacityMah = designCapacityMah,
                            onSelectLanguage = { viewModel.selectLanguage(it) },
                            onSelectTheme = { viewModel.selectTheme(it) },
                            onSelectTrackingMode = { viewModel.selectTrackingMode(it) },
                            onSelectSamplingInterval = { viewModel.setSamplingIntervalSeconds(it) },
                            onSaveManualCapacity = { viewModel.setManualCapacityMah(it) },
                            onSaveDesignCapacity = { viewModel.setDesignCapacityMah(it) },
                            onClearAllData = { viewModel.clearAllData() }
                        )
                    }
                }
            }
        }
    }
}

private fun navigateToTab(
    navController: NavHostController,
    destination: PinDestination
) {
    navController.navigate(destination.route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
