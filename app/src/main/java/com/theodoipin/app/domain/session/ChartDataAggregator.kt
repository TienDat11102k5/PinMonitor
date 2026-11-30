package com.theodoipin.app.domain.session

import com.theodoipin.app.domain.model.Battery24hChartData
import com.theodoipin.app.domain.model.BatteryChartPoint
import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.ChargingSession
import com.theodoipin.app.domain.model.DailyChartStat
import com.theodoipin.app.domain.model.ScreenSession
import com.theodoipin.app.domain.model.TrackingGap
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure Kotlin aggregators preparing chart-ready datasets for the 24h battery line chart
 * and the 7/30-day charging + screen-on bar chart.
 */
object ChartDataAggregator {

    private const val HOURS_24_MS = 24L * 60L * 60L * 1000L
    private const val MAX_24H_POINTS = 240

    data class ArchivedDaySummary(
        val dateKey: String,
        val epochDay: Long,
        val plugInCount: Int,
        val totalChargedPercent: Float,
        val screenOnMs: Long
    )

    fun build24hChartData(
        samples: List<BatteryReading>,
        gaps: List<TrackingGap>,
        nowMs: Long
    ): Battery24hChartData {
        val windowStart = nowMs - HOURS_24_MS
        val rawPoints = samples
            .asSequence()
            .filter { it.timestampMs in windowStart..nowMs && it.levelPercent != null }
            .sortedBy { it.timestampMs }
            .map {
                BatteryChartPoint(
                    timestampMs = it.timestampMs,
                    levelPercent = it.levelPercent!!,
                    isPlugged = it.isPlugged
                )
            }
            .toList()

        val points = downsamplePoints(rawPoints, MAX_24H_POINTS)

        val clippedGaps = gaps.mapNotNull { gap ->
            val start = maxOf(gap.startTimeMs, windowStart)
            val end = minOf(gap.endTimeMs, nowMs)
            if (end > start) gap.copy(startTimeMs = start, endTimeMs = end) else null
        }.sortedBy { it.startTimeMs }

        return Battery24hChartData(
            windowStartMs = windowStart,
            windowEndMs = nowMs,
            points = points,
            gaps = clippedGaps
        )
    }

    fun buildDailyChartStats(
        daysCount: Int,
        today: LocalDate,
        chargingSessions: List<ChargingSession>,
        screenSessions: List<ScreenSession>,
        archivedSummaries: List<ArchivedDaySummary>,
        zoneId: ZoneId
    ): List<DailyChartStat> {
        if (daysCount <= 0) return emptyList()

        val summaryByDate = archivedSummaries.associateBy { it.dateKey }
        val chargesByDate = chargingSessions.groupBy { session ->
            Instant.ofEpochMilli(session.startTimeMs).atZone(zoneId).toLocalDate().toString()
        }
        val screenByDate = screenSessions.groupBy { it.dateKey }

        val startDate = today.minusDays((daysCount - 1).toLong())
        return (0 until daysCount).map { offset ->
            val date = startDate.plusDays(offset.toLong())
            val key = date.toString()
            val archived = summaryByDate[key]
            val dayCharges = chargesByDate[key]
            val dayScreen = screenByDate[key]

            val chargeCount = dayCharges?.size ?: archived?.plugInCount ?: 0
            val chargedPct = dayCharges?.sumOf { it.chargedPercent }?.toFloat()
                ?: archived?.totalChargedPercent
                ?: 0f
            val screenMs = if (!dayScreen.isNullOrEmpty()) {
                dayScreen.sumOf { it.durationMs }
            } else {
                archived?.screenOnMs ?: 0L
            }

            DailyChartStat(
                dateKey = key,
                epochDay = date.toEpochDay(),
                chargeCount = chargeCount,
                equivalentCycles = chargedPct / 100f,
                screenOnMs = screenMs
            )
        }
    }

    private fun downsamplePoints(
        points: List<BatteryChartPoint>,
        maxPoints: Int
    ): List<BatteryChartPoint> {
        if (points.size <= maxPoints) return points
        val result = ArrayList<BatteryChartPoint>(maxPoints)
        val step = (points.size - 1).toDouble() / (maxPoints - 1).toDouble()
        var lastIndex = -1
        for (i in 0 until maxPoints) {
            val idx = (i * step).toInt().coerceIn(0, points.lastIndex)
            if (idx != lastIndex) {
                result.add(points[idx])
                lastIndex = idx
            }
        }
        return result
    }
}
