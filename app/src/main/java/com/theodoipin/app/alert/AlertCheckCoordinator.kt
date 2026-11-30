package com.theodoipin.app.alert

import com.theodoipin.app.data.local.db.AlertHistoryEntity
import com.theodoipin.app.data.local.db.BatterySampleEntity
import com.theodoipin.app.data.local.db.PinDatabase
import com.theodoipin.app.data.local.prefs.UserPreferencesRepository
import com.theodoipin.app.domain.alert.BatteryAlertEvaluator
import com.theodoipin.app.domain.estimator.AppDrainAllocator
import com.theodoipin.app.domain.model.AppUsageSession
import com.theodoipin.app.domain.model.BatteryReading
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId

/**
 * Coordinates thread-safe alert evaluation on battery events and usage syncs,
 * persisting triggered alerts to Room and updating cooldown state in DataStore.
 */
class AlertCheckCoordinator(
    private val db: PinDatabase,
    private val prefsRepository: UserPreferencesRepository,
    private val alertNotifier: AlertNotifier,
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() }
) {
    private val evaluationMutex = Mutex()
    private val sampleDao = db.batterySampleDao()
    private val appUsageDao = db.appUsageSessionDao()
    private val alertHistoryDao = db.alertHistoryDao()

    suspend fun evaluate(
        latestReading: BatteryReading?,
        includeAppUsage: Boolean,
        nowMs: Long = latestReading?.timestampMs ?: System.currentTimeMillis()
    ) {
        evaluationMutex.withLock {
            val zone = zoneIdProvider()
            val config = prefsRepository.getAlertConfig()
            val cooldown = prefsRepository.getAlertCooldownState()
            val language = prefsRepository.getSavedLanguage()

            val recentLookbackMs = nowMs - 90L * 60L * 1000L
            val recentSamples = sampleDao.getSamplesSince(recentLookbackMs).map { it.toReading() }

            val todayAppEstimates = if (includeAppUsage && config.highAppUsageEnabled) {
                val todayStartMs = Instant.ofEpochMilli(nowMs)
                    .atZone(zone)
                    .toLocalDate()
                    .atStartOfDay(zone)
                    .toInstant()
                    .toEpochMilli()
                val todaySamples = sampleDao.getSamplesSince(todayStartMs).map { it.toReading() }
                val todayApps = appUsageDao.getSince(todayStartMs).map {
                    AppUsageSession(
                        id = it.id,
                        packageName = it.packageName,
                        startTimeMs = it.startTimeMs,
                        endTimeMs = it.endTimeMs
                    )
                }
                val manualCap = prefsRepository.getManualCapacityMah()
                AppDrainAllocator.calculatePeriodDrain(
                    samples = todaySamples,
                    appSessions = todayApps,
                    totalScreenOnMs = 0L,
                    manualCapacityMah = manualCap
                ).appEstimates
            } else {
                emptyList()
            }

            val result = BatteryAlertEvaluator.evaluate(
                latestReading = latestReading,
                recentUnpluggedSamples = recentSamples,
                todayAppEstimates = todayAppEstimates,
                config = config,
                cooldownState = cooldown,
                nowMs = nowMs,
                zoneId = zone
            )

            prefsRepository.saveAlertCooldownState(result.updatedCooldown)

            if (result.triggered.isNotEmpty()) {
                alertHistoryDao.insertAll(
                    result.triggered.map {
                        AlertHistoryEntity(
                            type = it.type,
                            timestampMs = it.timestampMs,
                            measuredValue = it.measuredValueTextArg,
                            packageName = it.packageName
                        )
                    }
                )
                result.triggered.forEach { alert ->
                    alertNotifier.notifyAlert(alert, language)
                }
            }
        }
    }
}

private fun BatterySampleEntity.toReading(): BatteryReading =
    BatteryReading(
        timestampMs = timestampMs,
        elapsedRealtimeMs = elapsedRealtimeMs,
        level = levelPercent,
        scale = if (levelPercent != null) 100 else null,
        levelPercent = levelPercent,
        chargeCounterUah = chargeCounterUah,
        currentNowUa = currentNowUa,
        voltageMv = voltageMv,
        temperatureTenthsC = temperatureTenthsC,
        status = status,
        plugged = plugged,
        isPlugged = isPlugged,
        isCharging = isCharging,
        chargeSource = chargeSource,
        isScreenOn = isScreenOn,
        cycleCount = cycleCount
    )
