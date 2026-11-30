package com.theodoipin.app

import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.ChargeSource
import com.theodoipin.app.domain.model.ChargingSession
import com.theodoipin.app.domain.session.ChargingSessionMerger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargingSessionMergerTest {

    @Test
    fun replugWithin60Seconds_mergesIntoPreviousSession() {
        val t0 = 1_000_000L
        val plug1 = reading(ts = t0, level = 20, plugged = true, source = ChargeSource.AC, mah = 800.0, temp = 340)
        val insertOutcome = ChargingSessionMerger.processReading(plug1, null) as ChargingSessionMerger.MergeOutcome.Insert
        val session1 = insertOutcome.session.copy(id = 1L)
        assertTrue(session1.isOngoing)

        val unplug = reading(ts = t0 + 120_000L, level = 55, plugged = false, source = ChargeSource.UNKNOWN, mah = 2200.0, temp = 385)
        val closeOutcome = ChargingSessionMerger.processReading(unplug, session1) as ChargingSessionMerger.MergeOutcome.Update
        val closed = closeOutcome.session
        assertFalse(closed.isOngoing)
        assertEquals(385, closed.maxTempTenthsC)

        // Replug exactly 60_000ms after unplug -> MUST merge
        val replug = reading(ts = t0 + 180_000L, level = 54, plugged = true, source = ChargeSource.USB, mah = 2160.0, temp = 370)
        val mergeOutcome = ChargingSessionMerger.processReading(replug, closed) as ChargingSessionMerger.MergeOutcome.Update
        val merged = mergeOutcome.session

        assertEquals(1L, merged.id)
        assertTrue(merged.isOngoing)
        assertEquals(t0, merged.startTimeMs)
        assertEquals(20, merged.startLevel)
        assertEquals(800.0, merged.startMah!!, 0.01)
        assertEquals(54, merged.endLevel)
        assertEquals(385, merged.maxTempTenthsC)
    }

    @Test
    fun replugAfter60Seconds_startsNewSession() {
        val t0 = 2_000_000L
        val closed = ChargingSession(
            id = 5L,
            startTimeMs = t0,
            endTimeMs = t0 + 60_000L,
            startLevel = 30,
            endLevel = 60,
            startMah = null,
            endMah = null,
            maxTempTenthsC = 360,
            chargeSource = ChargeSource.AC,
            isOngoing = false,
            reportedCycleCount = null
        )

        val replug = reading(ts = t0 + 120_001L, level = 59, plugged = true, source = ChargeSource.AC, mah = null, temp = 350)
        val outcome = ChargingSessionMerger.processReading(replug, closed)
        assertTrue(outcome is ChargingSessionMerger.MergeOutcome.Insert)
        val inserted = (outcome as ChargingSessionMerger.MergeOutcome.Insert).session
        assertEquals(0L, inserted.id)
        assertEquals(59, inserted.startLevel)
        assertNull(inserted.startMah)
        assertNull(inserted.reportedCycleCount)
    }

    @Test
    fun computePeriodStats_separatesPlugInCountFromEquivalentCycles() {
        val sessions = listOf(
            ChargingSession(
                id = 1L,
                startTimeMs = 1000L,
                endTimeMs = 2000L,
                startLevel = 20,
                endLevel = 80,
                startMah = 800.0,
                endMah = 3200.0,
                maxTempTenthsC = 390,
                chargeSource = ChargeSource.AC,
                isOngoing = false,
                reportedCycleCount = null
            ),
            ChargingSession(
                id = 2L,
                startTimeMs = 5000L,
                endTimeMs = 9000L,
                startLevel = 50,
                endLevel = 100,
                startMah = 2000.0,
                endMah = 4000.0,
                maxTempTenthsC = 380,
                chargeSource = ChargeSource.WIRELESS,
                isOngoing = false,
                reportedCycleCount = 123
            )
        )

        val stats = ChargingSessionMerger.computePeriodStats(sessions, latestReportedCycleCount = null)
        assertEquals(2, stats.plugInCount)
        assertEquals(110f, stats.totalChargedPercent, 0.01f)
        assertEquals(1.10f, stats.equivalentCycles, 0.001f)
        assertEquals(123, stats.latestReportedCycleCount)
    }

    private fun reading(
        ts: Long,
        level: Int,
        plugged: Boolean,
        source: ChargeSource,
        mah: Double?,
        temp: Int?
    ): BatteryReading {
        return BatteryReading(
            timestampMs = ts,
            elapsedRealtimeMs = ts,
            level = level,
            scale = 100,
            levelPercent = level,
            chargeCounterUah = mah?.let { (it * 1000).toLong() },
            currentNowUa = null,
            voltageMv = 4100,
            temperatureTenthsC = temp,
            status = if (plugged) 2 else 3,
            plugged = if (plugged) 1 else 0,
            isPlugged = plugged,
            isCharging = plugged,
            chargeSource = source,
            isScreenOn = true,
            cycleCount = null
        )
    }
}
