package com.theodoipin.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.theodoipin.app.TheoDoiPinApplication
import java.util.concurrent.TimeUnit

/**
 * Periodic WorkManager worker (>= 15 min) used in Ultra Battery Saver mode
 * (or as fallback if OEM/OS blocked starting FGS after reboot).
 */
class UltraSaverSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as TheoDoiPinApplication).appContainer
        val reading = container.batteryReader.readCurrent() ?: return Result.success()

        container.batteryTrackingRepository.checkAndRecordGap(
            currentTimestampMs = reading.timestampMs,
            currentElapsedRealtimeMs = reading.elapsedRealtimeMs,
            expectedMaxIntervalMs = TimeUnit.MINUTES.toMillis(30),
            isBootEvent = false
        )
        container.batteryTrackingRepository.recordBoundaryReading(reading)
        container.appUsageDrainRepository.syncUsageEvents(nowMs = reading.timestampMs)
        container.alertCheckCoordinator.evaluate(
            latestReading = reading,
            includeAppUsage = true,
            nowMs = reading.timestampMs
        )
        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "ultra_saver_battery_sync"
    }
}
