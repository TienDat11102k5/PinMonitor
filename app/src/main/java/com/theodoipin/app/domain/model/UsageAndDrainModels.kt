package com.theodoipin.app.domain.model

/**
 * Confidence level of an estimated per-app battery drain metric.
 */
enum class ConfidenceLevel {
    HIGH,
    MEDIUM,
    LOW
}

/**
 * Underlying hardware source used to estimate discharge in an interval.
 */
enum class DrainSource {
    CHARGE_COUNTER,
    CURRENT_INTEGRATION,
    LEVEL_DROP_FALLBACK
}

/**
 * Raw screen or app usage event extracted from UsageStatsManager.queryEvents
 * (represented in pure Kotlin so domain builders stay 100% JVM-testable).
 */
data class RawUsageEvent(
    val packageName: String,
    val eventType: EventKind,
    val timestampMs: Long
) {
    enum class EventKind {
        SCREEN_INTERACTIVE,
        SCREEN_NON_INTERACTIVE,
        ACTIVITY_RESUMED,
        ACTIVITY_PAUSED,
        ACTIVITY_STOPPED,
        DEVICE_STARTUP,
        DEVICE_SHUTDOWN
    }
}

/**
 * Continuous screen-on session split at midnight boundaries.
 */
data class ScreenSession(
    val id: Long = 0L,
    val dateKey: String,
    val startTimeMs: Long,
    val endTimeMs: Long
) {
    val durationMs: Long
        get() = (endTimeMs - startTimeMs).coerceAtLeast(0L)
}

/**
 * Continuous foreground usage session for a single package.
 */
data class AppUsageSession(
    val id: Long = 0L,
    val packageName: String,
    val startTimeMs: Long,
    val endTimeMs: Long
) {
    val durationMs: Long
        get() = (endTimeMs - startTimeMs).coerceAtLeast(0L)
}

/**
 * Estimated battery consumption for a single app over a queried period.
 * Always represents an ESTIMATE while screen is on and device is unplugged.
 */
data class AppDrainEstimate(
    val packageName: String,
    val foregroundDurationMs: Long,
    val estimatedMah: Double?,
    val estimatedCapacityPercent: Double?,
    val confidence: ConfidenceLevel
)

/**
 * Aggregated discharge breakdown for a queried period.
 */
data class PeriodDrainSummary(
    val fullCapacityMah: Double?,
    val isCapacityManual: Boolean,
    val totalScreenOnMs: Long,
    val totalDischargeMah: Double?,
    val offScreenDrainMah: Double?,
    val appEstimates: List<AppDrainEstimate>
)

/**
 * Estimated battery wear & remaining health computed from estimated full capacity vs design capacity.
 */
data class BatteryHealthEstimate(
    val currentFullMah: Double,
    val designCapacityMah: Double,
    val wearPercent: Double,
    val healthPercent: Double,
    val isCurrentFullManual: Boolean
)
