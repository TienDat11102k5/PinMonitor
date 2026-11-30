package com.theodoipin.app.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.theodoipin.app.domain.model.AlertType
import com.theodoipin.app.domain.model.ChargeSource
import com.theodoipin.app.domain.model.GapReason

@Entity(
    tableName = "battery_samples",
    indices = [
        Index(value = ["timestampMs"]),
        Index(value = ["isScreenOn", "isPlugged", "timestampMs"])
    ]
)
data class BatterySampleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timestampMs: Long,
    val elapsedRealtimeMs: Long,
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
    val cycleCount: Int?,
    val isBoundary: Boolean
)

@Entity(
    tableName = "charging_sessions",
    indices = [
        Index(value = ["startTimeMs"]),
        Index(value = ["endTimeMs"]),
        Index(value = ["isOngoing"])
    ]
)
data class ChargingSessionEntity(
    @PrimaryKey(autoGenerate = true)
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
)

@Entity(
    tableName = "tracking_gaps",
    indices = [Index(value = ["startTimeMs", "endTimeMs"])]
)
data class TrackingGapEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val reason: GapReason
)

@Entity(
    tableName = "daily_summaries",
    indices = [Index(value = ["dateEpochDay"])]
)
data class DailySummaryEntity(
    @PrimaryKey
    val dateKey: String,
    val dateEpochDay: Long,
    val plugInCount: Int,
    val totalChargedPercent: Float,
    val screenOnMs: Long,
    val totalDrainMah: Double?,
    val offScreenDrainMah: Double?
)

@Entity(
    tableName = "screen_sessions",
    indices = [
        Index(value = ["startTimeMs"], unique = true),
        Index(value = ["dateKey"])
    ]
)
data class ScreenSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val dateKey: String,
    val startTimeMs: Long,
    val endTimeMs: Long
)

@Entity(
    tableName = "app_usage_sessions",
    indices = [
        Index(value = ["packageName", "startTimeMs"], unique = true),
        Index(value = ["startTimeMs", "endTimeMs"])
    ]
)
data class AppUsageSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val packageName: String,
    val startTimeMs: Long,
    val endTimeMs: Long
)

@Entity(
    tableName = "alert_history",
    indices = [Index(value = ["timestampMs"])]
)
data class AlertHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val type: AlertType,
    val timestampMs: Long,
    val measuredValue: Double,
    val packageName: String?
)
