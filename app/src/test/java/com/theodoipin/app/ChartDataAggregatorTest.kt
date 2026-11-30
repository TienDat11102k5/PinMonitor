package com.theodoipin.app

import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.ChargeSource
import com.theodoipin.app.domain.model.ChargingSession
import com.theodoipin.app.domain.model.GapReason
import com.theodoipin.app.domain.model.ScreenSession
import com.theodoipin.app.domain.model.TrackingGap
import com.theodoipin.app.domain.session.ChartDataAggregator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ChartDataAggregatorTest {

    @Test
    fun build24hChartData_clipsGapsAndFiltersWindow() {
        val now = 2_000_000_000L
        val h24 = 24L * 60L * 60L * 1000L
        val samples = listOf(
            sample(ts = now - h24 - 60_000L, level = 100), // outside 24h
            sample(ts = now - h24 + 60_000L, level = 95),
            sample(ts = now - 60_000L, level = 60)
        )
        val gaps = listOf(
            TrackingGap(id = 1L, startTimeMs = now - h24 - 10_000L, endTimeMs = now - h24 + 30_000L, reason = GapReason.REBOOT)
        )

        val data = ChartDataAggregator.build24hChartData(samples, gaps, now)
        assertEquals(2, data.points.size)
        assertEquals(95, data.points[0].levelPercent)
        assertEquals(1, data.gaps.size)
        assertEquals(now - h24, data.gaps[0].startTimeMs)
    }

    @Test
    fun buildDailyChartStats_combinesRecentAndArchivedAcross30Days() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 11, 30)
        val archivedDay = today.minusDays(15)
        val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()

        val result = ChartDataAggregator.buildDailyChartStats(
            daysCount = 30,
            today = today,
            chargingSessions = listOf(
                ChargingSession(
                    id = 1L,
                    startTimeMs = todayStart + 3600_000L,
                    endTimeMs = todayStart + 7200_000L,
                    startLevel = 20,
                    endLevel = 80,
                    startMah = null,
                    endMah = null,
                    maxTempTenthsC = null,
                    chargeSource = ChargeSource.AC,
                    isOngoing = false,
                    reportedCycleCount = null
                )
            ),
            screenSessions = listOf(
                ScreenSession(dateKey = today.toString(), startTimeMs = todayStart, endTimeMs = todayStart + 1800_000L)
            ),
            archivedSummaries = listOf(
                ChartDataAggregator.ArchivedDaySummary(
                    dateKey = archivedDay.toString(),
                    epochDay = archivedDay.toEpochDay(),
                    plugInCount = 2,
                    totalChargedPercent = 130f,
                    screenOnMs = 5_400_000L
                )
            ),
            zoneId = zone
        )

        assertEquals(30, result.size)
        val todayStat = result.last()
        assertEquals(1, todayStat.chargeCount)
        assertEquals(0.6f, todayStat.equivalentCycles, 0.001f)
        assertEquals(1800_000L, todayStat.screenOnMs)

        val archivedStat = result.first { it.dateKey == archivedDay.toString() }
        assertEquals(2, archivedStat.chargeCount)
        assertEquals(1.3f, archivedStat.equivalentCycles, 0.001f)
        assertEquals(5_400_000L, archivedStat.screenOnMs)
    }

    private fun sample(ts: Long, level: Int): BatteryReading {
        return BatteryReading(
            timestampMs = ts,
            elapsedRealtimeMs = ts,
            level = level,
            scale = 100,
            levelPercent = level,
            chargeCounterUah = null,
            currentNowUa = null,
            voltageMv = 4000,
            temperatureTenthsC = 340,
            status = 3,
            plugged = 0,
            isPlugged = false,
            isCharging = false,
            chargeSource = ChargeSource.UNKNOWN,
            isScreenOn = true,
            cycleCount = null
        )
    }
}
