package com.theodoipin.app

import com.theodoipin.app.domain.estimator.AppDrainAllocator
import com.theodoipin.app.domain.model.AppUsageSession
import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.ChargeSource
import com.theodoipin.app.domain.model.ConfidenceLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppDrainAllocatorTest {

    @Test
    fun allocatesByForegroundDuration_separatesOffScreen_and_lowersConfidenceOnOverlap() {
        val t0 = 1_000_000L
        val samples = listOf(
            // Interval 1: screen ON, 60s, single app A -> 10 mAh
            reading(ts = t0, level = 80, counterMah = 4000.0, screenOn = true, plugged = false),
            reading(ts = t0 + 60_000L, level = 80, counterMah = 3990.0, screenOn = true, plugged = false),
            // Interval 2: screen ON, 120s, 4 apps equally -> 20 mAh -> LOW confidence
            reading(ts = t0 + 180_000L, level = 79, counterMah = 3970.0, screenOn = true, plugged = false),
            // Interval 3: screen OFF, 300s -> 15 mAh goes strictly to offScreenDrainMah
            reading(ts = t0 + 480_000L, level = 79, counterMah = 3955.0, screenOn = false, plugged = false),
            // Interval 4: plugged in -> excluded from discharge!
            reading(ts = t0 + 540_000L, level = 81, counterMah = 4050.0, screenOn = true, plugged = true)
        )

        val appSessions = listOf(
            AppUsageSession(packageName = "app.a", startTimeMs = t0, endTimeMs = t0 + 60_000L),
            AppUsageSession(packageName = "app.b", startTimeMs = t0 + 60_000L, endTimeMs = t0 + 90_000L),
            AppUsageSession(packageName = "app.c", startTimeMs = t0 + 90_000L, endTimeMs = t0 + 120_000L),
            AppUsageSession(packageName = "app.d", startTimeMs = t0 + 120_000L, endTimeMs = t0 + 150_000L),
            AppUsageSession(packageName = "app.e", startTimeMs = t0 + 150_000L, endTimeMs = t0 + 180_000L)
        )

        val summary = AppDrainAllocator.calculatePeriodDrain(
            samples = samples,
            appSessions = appSessions,
            totalScreenOnMs = 180_000L,
            manualCapacityMah = 5000.0
        )

        assertEquals(45.0, summary.totalDischargeMah!!, 0.01)
        assertEquals(15.0, summary.offScreenDrainMah!!, 0.01)

        val appA = summary.appEstimates.first { it.packageName == "app.a" }
        assertEquals(10.0, appA.estimatedMah!!, 0.01)
        assertEquals(0.2, appA.estimatedCapacityPercent!!, 0.001)
        assertEquals(ConfidenceLevel.HIGH, appA.confidence)

        val appB = summary.appEstimates.first { it.packageName == "app.b" }
        assertEquals(5.0, appB.estimatedMah!!, 0.01)
        assertEquals(ConfidenceLevel.LOW, appB.confidence)
    }

    @Test
    fun missingHardwareSensorsAndNoManualCapacity_returnsNullInsteadOfZero() {
        val t0 = 2_000_000L
        val samples = listOf(
            reading(ts = t0, level = 80, counterMah = null, screenOn = true, plugged = false),
            reading(ts = t0 + 60_000L, level = 79, counterMah = null, screenOn = true, plugged = false)
        )
        val appSessions = listOf(
            AppUsageSession(packageName = "app.hidden", startTimeMs = t0, endTimeMs = t0 + 60_000L)
        )

        val summary = AppDrainAllocator.calculatePeriodDrain(
            samples = samples,
            appSessions = appSessions,
            totalScreenOnMs = 60_000L,
            manualCapacityMah = null
        )

        assertNull(summary.fullCapacityMah)
        assertNull(summary.totalDischargeMah)
        assertNull(summary.offScreenDrainMah)
        assertEquals(1, summary.appEstimates.size)
        assertNull(summary.appEstimates[0].estimatedMah)
        assertNull(summary.appEstimates[0].estimatedCapacityPercent)
    }

    @Test
    fun fallsBackToCurrentIntegration_and_levelDropWithLowConfidence() {
        val t0 = 3_000_000L
        // Interval 1 (30 min = 0.5h): no CHARGE_COUNTER, CURRENT_NOW = -600_000 µA (600 mA * 0.5h = 300 mAh)
        val currentSamples = listOf(
            BatteryReading(t0, t0, 80, 100, 80, null, -600_000L, 4000, 350, 3, 0, false, false, ChargeSource.UNKNOWN, true, null),
            BatteryReading(t0 + 1_800_000L, t0 + 1_800_000L, 74, 100, 74, null, -600_000L, 3950, 350, 3, 0, false, false, ChargeSource.UNKNOWN, true, null)
        )
        val currentSummary = AppDrainAllocator.calculatePeriodDrain(
            samples = currentSamples,
            appSessions = listOf(
                AppUsageSession(packageName = "app.current", startTimeMs = t0, endTimeMs = t0 + 1_800_000L)
            ),
            totalScreenOnMs = 1_800_000L,
            manualCapacityMah = 5000.0
        )
        val appCurrent = currentSummary.appEstimates.first { it.packageName == "app.current" }
        assertEquals(300.0, appCurrent.estimatedMah!!, 0.1)
        assertEquals(6.0, appCurrent.estimatedCapacityPercent!!, 0.01)

        // Interval 2 (30 min): neither CHARGE_COUNTER nor CURRENT_NOW, level drops 2% of 5000 mAh = 100 mAh -> LOW confidence
        val levelSamples = listOf(
            BatteryReading(t0, t0, 74, 100, 74, null, null, 3950, 350, 3, 0, false, false, ChargeSource.UNKNOWN, true, null),
            BatteryReading(t0 + 1_800_000L, t0 + 1_800_000L, 72, 100, 72, null, null, 3920, 350, 3, 0, false, false, ChargeSource.UNKNOWN, true, null)
        )
        val levelSummary = AppDrainAllocator.calculatePeriodDrain(
            samples = levelSamples,
            appSessions = listOf(
                AppUsageSession(packageName = "app.level", startTimeMs = t0, endTimeMs = t0 + 1_800_000L)
            ),
            totalScreenOnMs = 1_800_000L,
            manualCapacityMah = 5000.0
        )
        val appLevel = levelSummary.appEstimates.first { it.packageName == "app.level" }
        assertEquals(100.0, appLevel.estimatedMah!!, 0.1)
        assertEquals(ConfidenceLevel.LOW, appLevel.confidence)
    }

    private fun reading(
        ts: Long,
        level: Int,
        counterMah: Double?,
        screenOn: Boolean,
        plugged: Boolean
    ): BatteryReading {
        return BatteryReading(
            timestampMs = ts,
            elapsedRealtimeMs = ts,
            level = level,
            scale = 100,
            levelPercent = level,
            chargeCounterUah = counterMah?.let { (it * 1000.0).toLong() },
            currentNowUa = null,
            voltageMv = 4000,
            temperatureTenthsC = 350,
            status = if (plugged) 2 else 3,
            plugged = if (plugged) 1 else 0,
            isPlugged = plugged,
            isCharging = plugged,
            chargeSource = if (plugged) ChargeSource.USB else ChargeSource.UNKNOWN,
            isScreenOn = screenOn,
            cycleCount = null
        )
    }
}
