package com.theodoipin.app.domain.model

/**
 * Filter periods for charging, apps, and summary tabs.
 */
enum class StatsPeriod(val days: Long?) {
    DAY(1L),
    WEEK(7L),
    MONTH(30L),
    ALL_TIME(null)
}

/**
 * Metric displayed on the Top 10 apps horizontal bar chart.
 */
enum class TopAppChartMetric {
    MAH,
    PERCENT,
    TIME
}

/**
 * Single point in the 24-hour battery level line chart.
 */
data class BatteryChartPoint(
    val timestampMs: Long,
    val levelPercent: Int,
    val isPlugged: Boolean
)

/**
 * Combined 24h chart dataset including recorded gaps.
 */
data class Battery24hChartData(
    val windowStartMs: Long,
    val windowEndMs: Long,
    val points: List<BatteryChartPoint>,
    val gaps: List<TrackingGap>
)

/**
 * Single day bar entry for the 7-day / 30-day charging count & screen-on time chart.
 */
data class DailyChartStat(
    val dateKey: String,
    val epochDay: Long,
    val chargeCount: Int,
    val equivalentCycles: Float,
    val screenOnMs: Long
)

/**
 * Display-ready entry for the Top 10 horizontal bar chart.
 */
data class TopAppChartEntry(
    val packageName: String,
    val displayName: String,
    val foregroundDurationMs: Long,
    val estimatedMah: Double?,
    val estimatedCapacityPercent: Double?,
    val confidence: ConfidenceLevel
)
