package com.theodoipin.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.theodoipin.app.data.local.prefs.LanguageManager
import com.theodoipin.app.data.local.prefs.UserPreferencesRepository
import com.theodoipin.app.data.repository.AppUsageDrainRepository
import com.theodoipin.app.data.repository.BatteryTrackingRepository
import com.theodoipin.app.data.system.AppInfoResolver
import com.theodoipin.app.data.system.BatteryReader
import com.theodoipin.app.di.AppContainer
import com.theodoipin.app.domain.estimator.CapacityEstimator
import com.theodoipin.app.domain.model.AlertConfig
import com.theodoipin.app.domain.model.AlertHistoryItem
import com.theodoipin.app.domain.model.AppLanguage
import com.theodoipin.app.domain.model.AppThemeMode
import com.theodoipin.app.domain.model.Battery24hChartData
import com.theodoipin.app.domain.model.BatteryHealthEstimate
import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.ChargingPeriodStats
import com.theodoipin.app.domain.model.ChargingSession
import com.theodoipin.app.domain.model.DailyChartStat
import com.theodoipin.app.domain.model.PeriodDrainSummary
import com.theodoipin.app.domain.model.StatsPeriod
import com.theodoipin.app.domain.model.TopAppChartEntry
import com.theodoipin.app.domain.model.TopAppChartMetric
import com.theodoipin.app.domain.model.TrackingMode
import com.theodoipin.app.service.TrackingCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class PinMainViewModel(
    private val prefs: UserPreferencesRepository,
    private val languageManager: LanguageManager,
    private val batteryRepo: BatteryTrackingRepository,
    private val usageRepo: AppUsageDrainRepository,
    private val coordinator: TrackingCoordinator,
    private val batteryReader: BatteryReader,
    val appInfoResolver: AppInfoResolver
) : ViewModel() {

    val activeLanguage: StateFlow<AppLanguage> = prefs.languageFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), languageManager.currentAppliedLanguage())

    val activeTheme: StateFlow<AppThemeMode> = prefs.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), AppThemeMode.SYSTEM)

    val trackingMode: StateFlow<TrackingMode> = prefs.trackingModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), TrackingMode.ACCURATE)

    val samplingIntervalSeconds: StateFlow<Int> = prefs.samplingIntervalSecondsFlow
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000L),
            UserPreferencesRepository.DEFAULT_SAMPLING_SECONDS
        )

    val manualCapacityMah: StateFlow<Double?> = prefs.manualCapacityMahFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    val designCapacityMah: StateFlow<Double?> = prefs.designCapacityMahFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    val hasSeenAccurateDialog: StateFlow<Boolean> = prefs.hasSeenAccurateExplanationFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), true)

    val latestReading: StateFlow<BatteryReading?> = batteryRepo.observeLatestReading()
        .onStart {
            val immediate = withContext(Dispatchers.IO) { batteryReader.readCurrent() }
            if (immediate != null) emit(immediate)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    val sampleCount: StateFlow<Int> = batteryRepo.observeSampleCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    val gapCount: StateFlow<Int> = batteryRepo.observeGapCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    val battery24hChart: StateFlow<Battery24hChartData> = batteryRepo.observeBattery24hChartData()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000L),
            Battery24hChartData(0L, 0L, emptyList(), emptyList())
        )

    private val _selectedChargingPeriod = MutableStateFlow(StatsPeriod.WEEK)
    val selectedChargingPeriod: StateFlow<StatsPeriod> = _selectedChargingPeriod.asStateFlow()

    val periodChargingStats: StateFlow<ChargingPeriodStats> = _selectedChargingPeriod
        .flatMapLatest { period -> batteryRepo.observePeriodChargingStats(period) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000L),
            ChargingPeriodStats(0, 0f, 0f, null)
        )

    val overviewStats7d: StateFlow<ChargingPeriodStats> = batteryRepo.observePeriodChargingStats(StatsPeriod.WEEK)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000L),
            ChargingPeriodStats(0, 0f, 0f, null)
        )

    val recentChargingSessions: StateFlow<List<ChargingSession>> = batteryRepo.observeRecentChargingSessions(limit = 60)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _selectedBarWindowDays = MutableStateFlow(7)
    val selectedBarWindowDays: StateFlow<Int> = _selectedBarWindowDays.asStateFlow()

    val dailyBarStats: StateFlow<List<DailyChartStat>> = _selectedBarWindowDays
        .flatMapLatest { days -> batteryRepo.observeDailyChartStats(days) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _selectedAppsPeriod = MutableStateFlow(StatsPeriod.DAY)
    val selectedAppsPeriod: StateFlow<StatsPeriod> = _selectedAppsPeriod.asStateFlow()

    val drainSummaryForApps: StateFlow<PeriodDrainSummary> = _selectedAppsPeriod
        .flatMapLatest { period -> usageRepo.observePeriodDrainSummary(period) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000L),
            PeriodDrainSummary(null, false, 0L, null, null, emptyList())
        )

    val overviewDrainSummary7d: StateFlow<PeriodDrainSummary> = usageRepo.observePeriodDrainSummary(StatsPeriod.WEEK)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000L),
            PeriodDrainSummary(null, false, 0L, null, null, emptyList())
        )

    val batteryHealthEstimate: StateFlow<BatteryHealthEstimate?> = combine(
        overviewDrainSummary7d,
        designCapacityMah
    ) { summary, designMah ->
        CapacityEstimator.calculateBatteryHealth(
            currentFullMah = summary.fullCapacityMah,
            isCurrentFullManual = summary.isCapacityManual,
            designCapacityMah = designMah
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    val topAppsChartEntries: StateFlow<List<TopAppChartEntry>> = drainSummaryForApps
        .map { summary ->
            summary.appEstimates.map { est ->
                TopAppChartEntry(
                    packageName = est.packageName,
                    displayName = appInfoResolver.resolve(est.packageName).displayName,
                    foregroundDurationMs = est.foregroundDurationMs,
                    estimatedMah = est.estimatedMah,
                    estimatedCapacityPercent = est.estimatedCapacityPercent,
                    confidence = est.confidence
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _selectedTopAppMetric = MutableStateFlow(TopAppChartMetric.MAH)
    val selectedTopAppMetric: StateFlow<TopAppChartMetric> = _selectedTopAppMetric.asStateFlow()

    val alertConfig: StateFlow<AlertConfig> = prefs.alertConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), AlertConfig())

    val recentAlerts: StateFlow<List<AlertHistoryItem>> = batteryRepo.observeRecentAlerts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    fun selectChargingPeriod(period: StatsPeriod) {
        _selectedChargingPeriod.value = period
    }

    fun selectAppsPeriod(period: StatsPeriod) {
        _selectedAppsPeriod.value = period
    }

    fun selectBarWindowDays(days: Int) {
        _selectedBarWindowDays.value = if (days == 30) 30 else 7
    }

    fun selectTopAppMetric(metric: TopAppChartMetric) {
        _selectedTopAppMetric.value = metric
    }

    fun refreshNow() {
        viewModelScope.launch(Dispatchers.IO) {
            coordinator.syncSnapshotNow(isBootEvent = false)
        }
    }

    fun syncUsageNow() {
        viewModelScope.launch(Dispatchers.IO) {
            usageRepo.syncUsageEvents()
        }
    }

    fun markAccurateExplanationSeen() {
        viewModelScope.launch {
            prefs.setAccurateExplanationSeen()
        }
    }

    fun selectLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefs.setLanguage(language)
            Locale.setDefault(language.toLocale())
            languageManager.applyLanguage(language)
        }
    }

    fun selectTheme(theme: AppThemeMode) {
        viewModelScope.launch {
            prefs.setThemeMode(theme)
        }
    }

    fun selectTrackingMode(mode: TrackingMode) {
        viewModelScope.launch(Dispatchers.IO) {
            prefs.setTrackingMode(mode)
            coordinator.applyMode(mode, fromBootOrBackground = false)
        }
    }

    fun setSamplingIntervalSeconds(seconds: Int) {
        viewModelScope.launch {
            prefs.setSamplingIntervalSeconds(seconds)
        }
    }

    fun setManualCapacityMah(capacityMah: Double?) {
        viewModelScope.launch {
            prefs.setManualCapacityMah(capacityMah)
        }
    }

    fun setDesignCapacityMah(capacityMah: Double?) {
        viewModelScope.launch {
            prefs.setDesignCapacityMah(capacityMah)
        }
    }

    fun updateAlertConfig(transform: (AlertConfig) -> AlertConfig) {
        viewModelScope.launch {
            prefs.updateAlertConfig(transform)
        }
    }

    fun clearAllData() {
        viewModelScope.launch(Dispatchers.IO) {
            batteryRepo.clearAllData()
            prefs.resetTrackingMetadataOnClearData()
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PinMainViewModel(
                prefs = container.userPreferencesRepository,
                languageManager = container.languageManager,
                batteryRepo = container.batteryTrackingRepository,
                usageRepo = container.appUsageDrainRepository,
                coordinator = container.trackingCoordinator,
                batteryReader = container.batteryReader,
                appInfoResolver = container.appInfoResolver
            ) as T
        }
    }
}
