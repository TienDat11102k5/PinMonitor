package com.theodoipin.app.domain.model

import com.theodoipin.app.domain.estimator.UnitNormalizer

/**
 * Power source detected from BatteryManager.EXTRA_PLUGGED.
 */
enum class ChargeSource {
    AC,
    USB,
    WIRELESS,
    UNKNOWN
}

/**
 * Reason why a tracking gap occurred in recorded history.
 */
enum class GapReason {
    REBOOT,
    KILLED_OR_STOPPED,
    ULTRA_SAVER_GAP
}

/**
 * Raw hardware battery reading collected at a point in time.
 * Null fields indicate hardware/OS did not provide the metric (never fabricated as 0).
 */
data class BatteryReading(
    val timestampMs: Long,
    val elapsedRealtimeMs: Long,
    val level: Int?,
    val scale: Int?,
    val levelPercent: Int?,
    val chargeCounterUah: Long?,
    val currentNowUa: Long?,
    val voltageMv: Int?,
    val temperatureTenthsC: Int?,
    val status: Int,
    val plugged: Int,
    val isPlugged: Boolean,
    val isCharging: Boolean,
    val chargeSource: ChargeSource,
    val isScreenOn: Boolean,
    val cycleCount: Int?
) {
    val chargeCounterMah: Double?
        get() = UnitNormalizer.toChargeCounterMah(chargeCounterUah, levelPercent)

    val temperatureCelsius: Float?
        get() = temperatureTenthsC?.let { it / 10f }
}

/**
 * Domain model representing a charging session (merged if replugged within 60 seconds).
 */
data class ChargingSession(
    val id: Long = 0L,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val startLevel: Int,
    val endLevel: Int,
    val startMah: Double?,
    val endMah: Double?,
    val maxTempTenthsC: Int?,
    val chargeSource: ChargeSource,
    val isOngoing: Boolean,
    val reportedCycleCount: Int?
) {
    val chargedPercent: Int
        get() = (endLevel - startLevel).coerceAtLeast(0)

    val chargedMah: Double?
        get() = if (startMah != null && endMah != null) {
            (endMah - startMah).coerceAtLeast(0.0)
        } else {
            null
        }
}

/**
 * Aggregated charging metrics for day/week/month views.
 * Equivalent cycles are strictly separated from raw plug-in count.
 */
data class ChargingPeriodStats(
    val plugInCount: Int,
    val totalChargedPercent: Float,
    val equivalentCycles: Float,
    val latestReportedCycleCount: Int?
)

/**
 * Recorded time window where tracking was interrupted (reboot, OS background kill, or ultra-saver gap).
 */
data class TrackingGap(
    val id: Long = 0L,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val reason: GapReason
)
