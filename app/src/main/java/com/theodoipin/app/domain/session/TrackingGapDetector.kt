package com.theodoipin.app.domain.session

import com.theodoipin.app.domain.model.GapReason
import com.theodoipin.app.domain.model.TrackingGap

/**
 * Detects unexpected tracking interruptions (device reboot or OEM background kill)
 * using elapsedRealtime and wall-clock timestamps.
 */
object TrackingGapDetector {

    /**
     * Evaluates whether a tracking gap should be recorded between the last persisted sample
     * and the current observation.
     */
    fun detectGap(
        lastSampleTimestampMs: Long?,
        lastSampleElapsedRealtimeMs: Long?,
        currentTimestampMs: Long,
        currentElapsedRealtimeMs: Long,
        expectedMaxIntervalMs: Long,
        isBootEvent: Boolean
    ): TrackingGap? {
        if (lastSampleTimestampMs == null || currentTimestampMs <= lastSampleTimestampMs) {
            return null
        }

        val elapsedDelta = if (lastSampleElapsedRealtimeMs != null) {
            currentElapsedRealtimeMs - lastSampleElapsedRealtimeMs
        } else {
            null
        }

        if (isBootEvent || (elapsedDelta != null && elapsedDelta < 0L)) {
            return TrackingGap(
                startTimeMs = lastSampleTimestampMs,
                endTimeMs = currentTimestampMs,
                reason = GapReason.REBOOT
            )
        }

        val wallDelta = currentTimestampMs - lastSampleTimestampMs
        if (wallDelta > expectedMaxIntervalMs) {
            return TrackingGap(
                startTimeMs = lastSampleTimestampMs,
                endTimeMs = currentTimestampMs,
                reason = GapReason.KILLED_OR_STOPPED
            )
        }

        return null
    }
}
