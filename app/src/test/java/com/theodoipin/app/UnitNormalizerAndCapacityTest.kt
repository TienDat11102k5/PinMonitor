package com.theodoipin.app

import com.theodoipin.app.domain.estimator.CapacityEstimator
import com.theodoipin.app.domain.estimator.UnitNormalizer
import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.ChargeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitNormalizerAndCapacityTest {

    @Test
    fun unitNormalizer_detectsMicroAmpsAndNegativeDischargeSign() {
        val samples = listOf(
            sample(ts = 1000L, currentNow = -450_000L, plugged = false),
            sample(ts = 2000L, currentNow = -520_000L, plugged = false),
            sample(ts = 3000L, currentNow = 1_800_000L, plugged = true)
        )

        val profile = UnitNormalizer.inferProfile(samples)
        assertEquals(UnitNormalizer.CurrentUnit.MICRO_AMPS, profile.unit)
        assertEquals(UnitNormalizer.DischargeSign.NEGATIVE_WHEN_DISCHARGING, profile.dischargeSign)

        assertEquals(450.0, UnitNormalizer.toDischargeMilliamps(-450_000L, profile)!!, 0.01)
        // Wrong sign during discharge (noise) -> rejected
        assertNull(UnitNormalizer.toDischargeMilliamps(300_000L, profile))
        // Physically impossible spike (25A) -> rejected
        assertNull(UnitNormalizer.toDischargeMilliamps(-25_000_000L, profile))
    }

    @Test
    fun unitNormalizer_detectsMilliAmpsAndPositiveDischargeSign() {
        val samples = listOf(
            sample(ts = 1000L, currentNow = 380L, plugged = false),
            sample(ts = 2000L, currentNow = 410L, plugged = false)
        )

        val profile = UnitNormalizer.inferProfile(samples)
        assertEquals(UnitNormalizer.CurrentUnit.MILLI_AMPS, profile.unit)
        assertEquals(UnitNormalizer.DischargeSign.POSITIVE_WHEN_DISCHARGING, profile.dischargeSign)
        assertEquals(380.0, UnitNormalizer.toDischargeMilliamps(380L, profile)!!, 0.01)
    }

    @Test
    fun capacityEstimator_usesMedianAndRespectsManualOverride() {
        val samples = listOf(
            sample(ts = 1000L, level = 10, chargeCounterMah = 500.0), // below 15% -> ignored
            sample(ts = 2000L, level = 50, chargeCounterMah = 2450.0), // 4900
            sample(ts = 3000L, level = 80, chargeCounterMah = 4000.0), // 5000
            sample(ts = 4000L, level = 40, chargeCounterMah = 2040.0)  // 5100
        )

        val (autoCap, isManualAuto) = CapacityEstimator.resolveFullCapacityMah(null, samples)
        assertFalse(isManualAuto)
        assertEquals(5000.0, autoCap!!, 0.1)

        val (manualCap, isManualTrue) = CapacityEstimator.resolveFullCapacityMah(4500.0, samples)
        assertTrue(isManualTrue)
        assertEquals(4500.0, manualCap!!, 0.1)
    }

    @Test
    fun chargeCounter_handlesBothMicroAhAndOemDirectMah() {
        // Standard Android µAh (3,538,000 µAh = 3,538 mAh at 97%)
        assertEquals(3538.0, UnitNormalizer.toChargeCounterMah(3_538_000L, 97)!!, 0.01)
        // Xiaomi/OEM direct mAh (3538 at 97% -> 3538 mAh, full ~3647 mAh)
        assertEquals(3538.0, UnitNormalizer.toChargeCounterMah(3538L, 97)!!, 0.01)
        // Invalid values
        assertNull(UnitNormalizer.toChargeCounterMah(0L, 97))
        assertNull(UnitNormalizer.toChargeCounterMah(-100L, 97))
    }

    @Test
    fun batteryHealth_calculatesWearPercentAndHandlesMissingOrNewBattery() {
        val worn = CapacityEstimator.calculateBatteryHealth(
            currentFullMah = 3650.0,
            isCurrentFullManual = false,
            designCapacityMah = 5000.0
        )!!
        assertEquals(27.0, worn.wearPercent, 0.01)
        assertEquals(73.0, worn.healthPercent, 0.01)

        // New battery measuring slightly above design spec clamps wear cleanly to 0%
        val fresh = CapacityEstimator.calculateBatteryHealth(
            currentFullMah = 5100.0,
            isCurrentFullManual = false,
            designCapacityMah = 5000.0
        )!!
        assertEquals(0.0, fresh.wearPercent, 0.01)
        assertEquals(100.0, fresh.healthPercent, 0.01)

        // Missing design or current capacity returns null (never 0% fake wear)
        assertNull(CapacityEstimator.calculateBatteryHealth(3650.0, false, null))
        assertNull(CapacityEstimator.calculateBatteryHealth(null, false, 5000.0))
    }

    private fun sample(
        ts: Long,
        level: Int = 50,
        chargeCounterMah: Double? = null,
        currentNow: Long? = null,
        plugged: Boolean = false
    ): BatteryReading {
        return BatteryReading(
            timestampMs = ts,
            elapsedRealtimeMs = ts,
            level = level,
            scale = 100,
            levelPercent = level,
            chargeCounterUah = chargeCounterMah?.let { (it * 1000.0).toLong() },
            currentNowUa = currentNow,
            voltageMv = 4000,
            temperatureTenthsC = 340,
            status = if (plugged) 2 else 3,
            plugged = if (plugged) 1 else 0,
            isPlugged = plugged,
            isCharging = plugged,
            chargeSource = if (plugged) ChargeSource.AC else ChargeSource.UNKNOWN,
            isScreenOn = true,
            cycleCount = null
        )
    }
}
