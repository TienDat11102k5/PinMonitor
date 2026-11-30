package com.theodoipin.app

import com.theodoipin.app.domain.alert.BatteryAlertEvaluator
import com.theodoipin.app.domain.model.AlertConfig
import com.theodoipin.app.domain.model.AlertCooldownState
import com.theodoipin.app.domain.model.AlertType
import com.theodoipin.app.domain.model.AppDrainEstimate
import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.ChargeSource
import com.theodoipin.app.domain.model.ConfidenceLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class BatteryAlertEvaluatorTest {

    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")

    @Test
    fun quietHoursAcrossMidnight_suppressesAlertsDuringWindow() {
        val config = AlertConfig(
            quietHoursEnabled = true,
            quietStartHour = 22,
            quietEndHour = 7
        )
        val lateNight = ZonedDateTime.of(2026, 11, 30, 23, 30, 0, 0, zone).toInstant().toEpochMilli()
        val earlyMorning = ZonedDateTime.of(2026, 12, 1, 6, 15, 0, 0, zone).toInstant().toEpochMilli()
        val daytime = ZonedDateTime.of(2026, 12, 1, 7, 30, 0, 0, zone).toInstant().toEpochMilli()

        assertTrue(BatteryAlertEvaluator.isInQuietHours(lateNight, config, zone))
        assertTrue(BatteryAlertEvaluator.isInQuietHours(earlyMorning, config, zone))
        assertFalse(BatteryAlertEvaluator.isInQuietHours(daytime, config, zone))

        val result = BatteryAlertEvaluator.evaluate(
            latestReading = reading(lateNight, level = 10, tempTenths = 450, plugged = false),
            recentUnpluggedSamples = emptyList(),
            todayAppEstimates = emptyList(),
            config = config,
            cooldownState = AlertCooldownState(),
            nowMs = lateNight,
            zoneId = zone
        )
        assertTrue(result.triggered.isEmpty())
    }

    @Test
    fun chargeTarget_hysteresisAndCooldown_preventsSpam() {
        val t0 = ZonedDateTime.of(2026, 11, 30, 12, 0, 0, 0, zone).toInstant().toEpochMilli()
        val config = AlertConfig(chargeTargetEnabled = true, chargeTargetThresholdPct = 80)

        val first = BatteryAlertEvaluator.evaluate(
            latestReading = reading(t0, level = 80, tempTenths = 350, plugged = true),
            recentUnpluggedSamples = emptyList(),
            todayAppEstimates = emptyList(),
            config = config,
            cooldownState = AlertCooldownState(),
            nowMs = t0,
            zoneId = zone
        )
        assertEquals(listOf(AlertType.CHARGE_TARGET), first.triggered.map { it.type })
        assertFalse(first.updatedCooldown.chargeTargetArmed)

        // Even after cooldown expires, still plugged at 82% -> must NOT re-trigger
        val second = BatteryAlertEvaluator.evaluate(
            latestReading = reading(t0 + 2 * 3_600_000L, level = 82, tempTenths = 350, plugged = true),
            recentUnpluggedSamples = emptyList(),
            todayAppEstimates = emptyList(),
            config = config,
            cooldownState = first.updatedCooldown,
            nowMs = t0 + 2 * 3_600_000L,
            zoneId = zone
        )
        assertTrue(second.triggered.isEmpty())

        // Drops below 75% (80 - 5) -> rearms
        val drop = BatteryAlertEvaluator.evaluate(
            latestReading = reading(t0 + 3 * 3_600_000L, level = 74, tempTenths = 350, plugged = false),
            recentUnpluggedSamples = emptyList(),
            todayAppEstimates = emptyList(),
            config = config,
            cooldownState = second.updatedCooldown,
            nowMs = t0 + 3 * 3_600_000L,
            zoneId = zone
        )
        assertTrue(drop.updatedCooldown.chargeTargetArmed)
    }

    @Test
    fun fastDrainAndHighAppUsage_triggerAndDeduplicatePerDay() {
        val t0 = ZonedDateTime.of(2026, 11, 30, 14, 0, 0, 0, zone).toInstant().toEpochMilli()
        val config = AlertConfig(
            lowBatteryEnabled = false,
            fastDrainEnabled = true,
            fastDrainThresholdPctPerHour = 15,
            highAppUsageEnabled = true,
            highAppUsageThresholdPct = 20
        )

        // 10% drop in 30 minutes = 20%/hr (> 15%/hr)
        val samples = listOf(
            reading(t0 - 30 * 60_000L, level = 60, tempTenths = 360, plugged = false),
            reading(t0, level = 50, tempTenths = 360, plugged = false)
        )
        val appEstimates = listOf(
            AppDrainEstimate("com.game.heavy", 1_800_000L, 1100.0, 22.0, ConfidenceLevel.HIGH)
        )

        val res1 = BatteryAlertEvaluator.evaluate(
            latestReading = samples.last(),
            recentUnpluggedSamples = samples,
            todayAppEstimates = appEstimates,
            config = config,
            cooldownState = AlertCooldownState(),
            nowMs = t0,
            zoneId = zone
        )
        assertEquals(
            setOf(AlertType.FAST_DRAIN, AlertType.HIGH_APP_USAGE),
            res1.triggered.map { it.type }.toSet()
        )

        // Same day 2 hours later -> same app must NOT fire again
        val res2 = BatteryAlertEvaluator.evaluate(
            latestReading = reading(t0 + 2 * 3_600_000L, level = 45, tempTenths = 360, plugged = false),
            recentUnpluggedSamples = emptyList(),
            todayAppEstimates = appEstimates,
            config = config,
            cooldownState = res1.updatedCooldown,
            nowMs = t0 + 2 * 3_600_000L,
            zoneId = zone
        )
        assertTrue(res2.triggered.none { it.type == AlertType.HIGH_APP_USAGE })
    }

    private fun reading(
        ts: Long,
        level: Int,
        tempTenths: Int,
        plugged: Boolean
    ): BatteryReading {
        return BatteryReading(
            timestampMs = ts,
            elapsedRealtimeMs = ts,
            level = level,
            scale = 100,
            levelPercent = level,
            chargeCounterUah = null,
            currentNowUa = null,
            voltageMv = 4000,
            temperatureTenthsC = tempTenths,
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
