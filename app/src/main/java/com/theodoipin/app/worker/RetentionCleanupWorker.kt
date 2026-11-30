package com.theodoipin.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.theodoipin.app.TheoDoiPinApplication

/**
 * Daily maintenance worker retaining 7 days of detailed battery samples/sessions
 * and 12 months of aggregated daily summaries.
 */
class RetentionCleanupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as TheoDoiPinApplication).appContainer
        container.batteryTrackingRepository.pruneExpiredData()
        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "retention_cleanup_daily"
    }
}
