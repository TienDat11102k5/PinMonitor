package com.theodoipin.app.domain.model

/**
 * Supported battery alert types.
 */
enum class AlertType {
    LOW_BATTERY,
    CHARGE_TARGET,
    HIGH_TEMPERATURE,
    FAST_DRAIN,
    HIGH_APP_USAGE
}

/**
 * User-configurable alert thresholds, toggles, and quiet hours.
 */
data class AlertConfig(
    val lowBatteryEnabled: Boolean = true,
    val lowBatteryThresholdPct: Int = 20,
    val chargeTargetEnabled: Boolean = true,
    val chargeTargetThresholdPct: Int = 80,
    val highTempEnabled: Boolean = true,
    val highTempThresholdC: Float = 42.0f,
    val fastDrainEnabled: Boolean = true,
    val fastDrainThresholdPctPerHour: Int = 15,
    val highAppUsageEnabled: Boolean = true,
    val highAppUsageThresholdPct: Int = 20,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 22,
    val quietEndHour: Int = 7
)

/**
 * Cooldown/deduplication state persisted offline across process restarts.
 */
data class AlertCooldownState(
    val lastTriggeredByTypeMs: Map<AlertType, Long> = emptyMap(),
    val chargeTargetArmed: Boolean = true,
    val lastHighAppAlertDateKey: String? = null,
    val alertedAppPackagesToday: Set<String> = emptySet()
)

/**
 * Alert emitted when a rule passes threshold, quiet-hour, and anti-repeat checks.
 */
data class TriggeredAlert(
    val type: AlertType,
    val timestampMs: Long,
    val measuredValueTextArg: Double,
    val packageName: String? = null
)

/**
 * Persisted alert event shown in the Alerts log.
 */
data class AlertHistoryItem(
    val id: Long = 0L,
    val type: AlertType,
    val timestampMs: Long,
    val measuredValue: Double,
    val packageName: String?
)
