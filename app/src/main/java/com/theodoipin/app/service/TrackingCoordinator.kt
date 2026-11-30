package com.theodoipin.app.service

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.theodoipin.app.alert.AlertCheckCoordinator
import com.theodoipin.app.data.local.prefs.UserPreferencesRepository
import com.theodoipin.app.data.repository.AppUsageDrainRepository
import com.theodoipin.app.data.repository.BatteryTrackingRepository
import com.theodoipin.app.data.system.BatteryReader
import com.theodoipin.app.domain.model.TrackingMode
import com.theodoipin.app.worker.RetentionCleanupWorker
import com.theodoipin.app.worker.UltraSaverSyncWorker
import java.util.concurrent.TimeUnit

/**
 * Coordinates switching between Accurate Tracking (specialUse FGS) and Ultra Battery Saver
 * (WorkManager >= 15 min + app-launch sync), plus gap detection and retention scheduling.
 */
class TrackingCoordinator(
    private val appContext: Context,
    private val prefsRepository: UserPreferencesRepository,
    private val batteryReader: BatteryReader,
    private val repository: BatteryTrackingRepository,
    private val appUsageDrainRepository: AppUsageDrainRepository,
    private val alertCheckCoordinator: AlertCheckCoordinator
) {
    private val workManager: WorkManager by lazy {
        WorkManager.getInstance(appContext)
    }

    suspend fun applyMode(mode: TrackingMode, fromBootOrBackground: Boolean = false) {
        ensureRetentionWorkerScheduled()

        when (mode) {
            TrackingMode.ACCURATE -> {
                val started = startMonitorServiceSafely()
                if (started) {
                    workManager.cancelUniqueWork(UltraSaverSyncWorker.UNIQUE_WORK_NAME)
                } else if (fromBootOrBackground) {
                    // Android 15+ or OEM background restriction blocked FGS from BOOT_COMPLETED;
                    // degrade safely to WorkManager until the user next opens the app.
                    scheduleUltraSaverWorker()
                }
            }
            TrackingMode.ULTRA_SAVER -> {
                stopMonitorService()
                scheduleUltraSaverWorker()
                syncSnapshotNow(isBootEvent = false)
            }
        }
    }

    suspend fun onAppForegrounded() {
        ensureRetentionWorkerScheduled()
        val mode = prefsRepository.getTrackingMode()
        val samplingSeconds = prefsRepository.getSamplingIntervalSeconds()

        if (mode == TrackingMode.ACCURATE && !PinMonitorService.isRunning) {
            val expectedMaxGapMs = (samplingSeconds * 3_000L).coerceAtLeast(3 * 60_000L)
            recordGapAndSnapshot(
                expectedMaxIntervalMs = expectedMaxGapMs,
                isBootEvent = false
            )
            applyMode(TrackingMode.ACCURATE, fromBootOrBackground = false)
        } else if (mode == TrackingMode.ULTRA_SAVER) {
            recordGapAndSnapshot(
                expectedMaxIntervalMs = TimeUnit.MINUTES.toMillis(30),
                isBootEvent = false
            )
            scheduleUltraSaverWorker()
        }
        appUsageDrainRepository.syncUsageEvents()
    }

    suspend fun handleDeviceBoot() {
        ensureRetentionWorkerScheduled()
        recordGapAndSnapshot(
            expectedMaxIntervalMs = 0L,
            isBootEvent = true
        )
        val mode = prefsRepository.getTrackingMode()
        applyMode(mode, fromBootOrBackground = true)
    }

    suspend fun syncSnapshotNow(isBootEvent: Boolean) {
        val reading = batteryReader.readCurrent() ?: return
        if (isBootEvent) {
            repository.checkAndRecordGap(
                currentTimestampMs = reading.timestampMs,
                currentElapsedRealtimeMs = reading.elapsedRealtimeMs,
                expectedMaxIntervalMs = 0L,
                isBootEvent = true
            )
        }
        repository.recordBoundaryReading(reading)
        appUsageDrainRepository.syncUsageEvents(nowMs = reading.timestampMs)
        alertCheckCoordinator.evaluate(
            latestReading = reading,
            includeAppUsage = true,
            nowMs = reading.timestampMs
        )
    }

    private suspend fun recordGapAndSnapshot(
        expectedMaxIntervalMs: Long,
        isBootEvent: Boolean
    ) {
        val nowMs = System.currentTimeMillis()
        val elapsedMs = SystemClock.elapsedRealtime()
        repository.checkAndRecordGap(
            currentTimestampMs = nowMs,
            currentElapsedRealtimeMs = elapsedMs,
            expectedMaxIntervalMs = expectedMaxIntervalMs,
            isBootEvent = isBootEvent
        )
        batteryReader.readCurrent(nowMs = nowMs, elapsedRealtimeMs = elapsedMs)?.let {
            repository.recordBoundaryReading(it)
        }
    }

    private fun startMonitorServiceSafely(): Boolean {
        if (PinMonitorService.isRunning) return true
        val intent = Intent(appContext, PinMonitorService::class.java).apply {
            action = PinMonitorService.ACTION_START_MONITORING
        }
        return try {
            ContextCompat.startForegroundService(appContext, intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun stopMonitorService() {
        if (!PinMonitorService.isRunning) return
        val intent = Intent(appContext, PinMonitorService::class.java).apply {
            action = PinMonitorService.ACTION_STOP_MONITORING
        }
        try {
            appContext.startService(intent)
        } catch (_: Exception) {
            appContext.stopService(Intent(appContext, PinMonitorService::class.java))
        }
    }

    private fun scheduleUltraSaverWorker() {
        val request = PeriodicWorkRequestBuilder<UltraSaverSyncWorker>(
            15L,
            TimeUnit.MINUTES
        ).build()
        workManager.enqueueUniquePeriodicWork(
            UltraSaverSyncWorker.UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun ensureRetentionWorkerScheduled() {
        val request = PeriodicWorkRequestBuilder<RetentionCleanupWorker>(
            1L,
            TimeUnit.DAYS
        ).build()
        workManager.enqueueUniquePeriodicWork(
            RetentionCleanupWorker.UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
