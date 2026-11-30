package com.theodoipin.app.domain.alert

import com.theodoipin.app.domain.model.AlertConfig
import com.theodoipin.app.domain.model.AlertCooldownState
import com.theodoipin.app.domain.model.AlertType
import com.theodoipin.app.domain.model.AppDrainEstimate
import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.TriggeredAlert
import java.time.Instant
import java.time.ZoneId

/**
 * Pure Kotlin alert evaluation engine enforcing thresholds, quiet hours,
 * charge-target hysteresis, and anti-repeat cooldown windows.
 */
object BatteryAlertEvaluator {

    const val DEFAULT_COOLDOWN_MS: Long = 60L * 60L * 1000L
    private const val MIN_FAST_DRAIN_OBSERVATION_MS: Long = 15L * 60L * 1000L
    private const val MAX_FAST_DRAIN_LOOKBACK_MS: Long = 90L * 60L * 1000L
    private const val CHARGE_TARGET_REARM_HYSTERESIS_PCT = 5

    data class EvaluationResult(
        val triggered: List<TriggeredAlert>,
        val updatedCooldown: AlertCooldownState
    )

    fun isInQuietHours(
        nowMs: Long,
        config: AlertConfig,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        if (!config.quietHoursEnabled) return false
        val start = config.quietStartHour.coerceIn(0, 23)
        val end = config.quietEndHour.coerceIn(0, 23)
        if (start == end) return false

        val hour = Instant.ofEpochMilli(nowMs).atZone(zoneId).hour
        return if (start > end) {
            // Spans midnight (e.g. 22:00 -> 07:00)
            hour >= start || hour < end
        } else {
            // Same-day window (e.g. 13:00 -> 15:00)
            hour in start until end
        }
    }

    /**
     * Evaluates instantaneous hardware reading + recent samples (for fast drain) + today's app estimates.
     */
    fun evaluate(
        latestReading: BatteryReading?,
        recentUnpluggedSamples: List<BatteryReading>,
        todayAppEstimates: List<AppDrainEstimate>,
        config: AlertConfig,
        cooldownState: AlertCooldownState,
        nowMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        cooldownMs: Long = DEFAULT_COOLDOWN_MS
    ): EvaluationResult {
        var state = cooldownState
        val todayKey = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate().toString()
        if (state.lastHighAppAlertDateKey != todayKey) {
            state = state.copy(
                lastHighAppAlertDateKey = todayKey,
                alertedAppPackagesToday = emptySet()
            )
        }

        // Re-arm charge target hysteresis whenever battery drops below (target - 5%) or is unplugged below target.
        val level = latestReading?.levelPercent
        if (level != null && (!latestReading.isPlugged || level <= (config.chargeTargetThresholdPct - CHARGE_TARGET_REARM_HYSTERESIS_PCT))) {
            if (!state.chargeTargetArmed) {
                state = state.copy(chargeTargetArmed = true)
            }
        }

        if (isInQuietHours(nowMs, config, zoneId)) {
            return EvaluationResult(triggered = emptyList(), updatedCooldown = state)
        }

        val triggered = mutableListOf<TriggeredAlert>()
        val updatedTimes = state.lastTriggeredByTypeMs.toMutableMap()

        if (latestReading != null && level != null) {
            // 1. Low battery (unplugged)
            if (config.lowBatteryEnabled &&
                !latestReading.isPlugged &&
                level <= config.lowBatteryThresholdPct &&
                isCooldownElapsed(updatedTimes[AlertType.LOW_BATTERY], nowMs, cooldownMs)
            ) {
                triggered.add(
                    TriggeredAlert(
                        type = AlertType.LOW_BATTERY,
                        timestampMs = nowMs,
                        measuredValueTextArg = level.toDouble()
                    )
                )
                updatedTimes[AlertType.LOW_BATTERY] = nowMs
            }

            // 2. Charge target reached (plugged)
            if (config.chargeTargetEnabled &&
                latestReading.isPlugged &&
                level >= config.chargeTargetThresholdPct &&
                state.chargeTargetArmed &&
                isCooldownElapsed(updatedTimes[AlertType.CHARGE_TARGET], nowMs, cooldownMs)
            ) {
                triggered.add(
                    TriggeredAlert(
                        type = AlertType.CHARGE_TARGET,
                        timestampMs = nowMs,
                        measuredValueTextArg = level.toDouble()
                    )
                )
                updatedTimes[AlertType.CHARGE_TARGET] = nowMs
                state = state.copy(chargeTargetArmed = false)
            }

            // 3. High temperature
            val tempC = latestReading.temperatureCelsius
            if (config.highTempEnabled &&
                tempC != null &&
                tempC >= config.highTempThresholdC &&
                isCooldownElapsed(updatedTimes[AlertType.HIGH_TEMPERATURE], nowMs, cooldownMs)
            ) {
                triggered.add(
                    TriggeredAlert(
                        type = AlertType.HIGH_TEMPERATURE,
                        timestampMs = nowMs,
                        measuredValueTextArg = tempC.toDouble()
                    )
                )
                updatedTimes[AlertType.HIGH_TEMPERATURE] = nowMs
            }
        }

        // 4. Fast drain (%/hr) over continuous recent unplugged samples
        if (config.fastDrainEnabled &&
            latestReading?.isPlugged != true &&
            isCooldownElapsed(updatedTimes[AlertType.FAST_DRAIN], nowMs, cooldownMs)
        ) {
            val drainRatePctPerHour = computeRecentDrainRatePctPerHour(recentUnpluggedSamples, nowMs)
            if (drainRatePctPerHour != null && drainRatePctPerHour > config.fastDrainThresholdPctPerHour) {
                triggered.add(
                    TriggeredAlert(
                        type = AlertType.FAST_DRAIN,
                        timestampMs = nowMs,
                        measuredValueTextArg = drainRatePctPerHour
                    )
                )
                updatedTimes[AlertType.FAST_DRAIN] = nowMs
            }
        }

        // 5. High single-app battery usage today (> threshold % of capacity)
        if (config.highAppUsageEnabled) {
            val alertedToday = state.alertedAppPackagesToday.toMutableSet()
            todayAppEstimates
                .filter { est ->
                    val pct = est.estimatedCapacityPercent
                    pct != null &&
                        pct > config.highAppUsageThresholdPct &&
                        est.packageName !in alertedToday
                }
                .forEach { est ->
                    triggered.add(
                        TriggeredAlert(
                            type = AlertType.HIGH_APP_USAGE,
                            timestampMs = nowMs,
                            measuredValueTextArg = est.estimatedCapacityPercent!!,
                            packageName = est.packageName
                        )
                    )
                    alertedToday.add(est.packageName)
                    updatedTimes[AlertType.HIGH_APP_USAGE] = nowMs
                }
            state = state.copy(alertedAppPackagesToday = alertedToday)
        }

        state = state.copy(lastTriggeredByTypeMs = updatedTimes)
        return EvaluationResult(triggered = triggered, updatedCooldown = state)
    }

    /**
     * Calculates discharge speed in %/hour using continuous unplugged samples within the last 90 minutes.
     */
    fun computeRecentDrainRatePctPerHour(
        samples: List<BatteryReading>,
        nowMs: Long
    ): Double? {
        val windowStart = nowMs - MAX_FAST_DRAIN_LOOKBACK_MS
        val recent = samples
            .filter { it.timestampMs in windowStart..nowMs && it.levelPercent != null }
            .sortedBy { it.timestampMs }
        if (recent.size < 2) return null

        // Walk backward from the latest sample while device remains unplugged.
        val tailUnplugged = mutableListOf<BatteryReading>()
        for (i in recent.lastIndex downTo 0) {
            val s = recent[i]
            if (s.isPlugged) break
            tailUnplugged.add(s)
        }
        if (tailUnplugged.size < 2) return null

        val oldest = tailUnplugged.last()
        val newest = tailUnplugged.first()
        val dtMs = newest.timestampMs - oldest.timestampMs
        if (dtMs < MIN_FAST_DRAIN_OBSERVATION_MS) return null

        val dropPct = (oldest.levelPercent!! - newest.levelPercent!!).toDouble()
        if (dropPct <= 0.0) return 0.0
        val hours = dtMs / 3_600_000.0
        return dropPct / hours
    }

    private fun isCooldownElapsed(lastMs: Long?, nowMs: Long, cooldownMs: Long): Boolean {
        if (lastMs == null || lastMs <= 0L) return true
        return (nowMs - lastMs) >= cooldownMs
    }
}
