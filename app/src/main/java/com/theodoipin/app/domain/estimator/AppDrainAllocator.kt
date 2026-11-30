package com.theodoipin.app.domain.estimator

import com.theodoipin.app.domain.model.AppDrainEstimate
import com.theodoipin.app.domain.model.AppUsageSession
import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.ConfidenceLevel
import com.theodoipin.app.domain.model.DrainSource
import com.theodoipin.app.domain.model.PeriodDrainSummary

/**
 * Pure Kotlin battery drain calculator and per-app allocator.
 *
 * Rules enforced:
 * - Only unplugged intervals are attributed to drain.
 * - Priority per interval: CHARGE_COUNTER drop -> CURRENT_NOW integration -> % drop.
 * - Off-screen drain is tracked separately under [PeriodDrainSummary.offScreenDrainMah].
 * - Multi-app overlap inside a single sampling interval splits proportionally and lowers confidence.
 */
object AppDrainAllocator {

    private const val MAX_REASONABLE_INTERVAL_MS = 60L * 60L * 1000L
    private const val HIGH_CONFIDENCE_MAX_INTERVAL_MS = 3L * 60L * 1000L
    private const val MEDIUM_CONFIDENCE_MAX_INTERVAL_MS = 10L * 60L * 1000L

    private data class IntervalDrain(
        val startMs: Long,
        val endMs: Long,
        val isScreenOn: Boolean,
        val drainMah: Double,
        val source: DrainSource
    )

    private data class AppAccumulator(
        var totalDurationMs: Long = 0L,
        var totalDrainMah: Double = 0.0,
        var weightedConfidenceSum: Double = 0.0,
        var weightSum: Double = 0.0
    )

    fun calculatePeriodDrain(
        samples: List<BatteryReading>,
        appSessions: List<AppUsageSession>,
        totalScreenOnMs: Long,
        manualCapacityMah: Double?
    ): PeriodDrainSummary {
        val sortedSamples = samples.sortedBy { it.timestampMs }
        val (fullCapacityMah, isManual) = CapacityEstimator.resolveFullCapacityMah(
            manualCapacityMah = manualCapacityMah,
            samples = sortedSamples
        )
        val currentProfile = UnitNormalizer.inferProfile(sortedSamples)

        val intervalDrains = mutableListOf<IntervalDrain>()
        for (i in 0 until sortedSamples.size - 1) {
            val prev = sortedSamples[i]
            val next = sortedSamples[i + 1]
            val dtMs = next.timestampMs - prev.timestampMs
            if (dtMs <= 0L || dtMs > MAX_REASONABLE_INTERVAL_MS) continue
            // Skip any interval where device was plugged in at either boundary.
            if (prev.isPlugged || next.isPlugged) continue

            val drain = computeIntervalDrain(
                prev = prev,
                next = next,
                dtMs = dtMs,
                profile = currentProfile,
                fullCapacityMah = fullCapacityMah
            ) ?: continue

            intervalDrains.add(
                IntervalDrain(
                    startMs = prev.timestampMs,
                    endMs = next.timestampMs,
                    isScreenOn = prev.isScreenOn && next.isScreenOn,
                    drainMah = drain.first,
                    source = drain.second
                )
            )
        }

        // Accumulate total foreground duration per package independently of battery measurement gaps.
        val accumulators = linkedMapOf<String, AppAccumulator>()
        for (session in appSessions) {
            if (session.durationMs <= 0L) continue
            val acc = accumulators.getOrPut(session.packageName) { AppAccumulator() }
            acc.totalDurationMs += session.durationMs
        }

        if (intervalDrains.isEmpty()) {
            val estimates = accumulators.entries
                .sortedByDescending { it.value.totalDurationMs }
                .map { (pkg, acc) ->
                    AppDrainEstimate(
                        packageName = pkg,
                        foregroundDurationMs = acc.totalDurationMs,
                        estimatedMah = null,
                        estimatedCapacityPercent = null,
                        confidence = ConfidenceLevel.LOW
                    )
                }
            return PeriodDrainSummary(
                fullCapacityMah = fullCapacityMah,
                isCapacityManual = isManual,
                totalScreenOnMs = totalScreenOnMs,
                totalDischargeMah = null,
                offScreenDrainMah = null,
                appEstimates = estimates
            )
        }

        var totalDischargeMah = 0.0
        var offScreenDrainMah = 0.0
        var hasOffScreenSamples = false

        for (interval in intervalDrains) {
            totalDischargeMah += interval.drainMah
            if (!interval.isScreenOn) {
                offScreenDrainMah += interval.drainMah
                hasOffScreenSamples = true
                continue
            }

            val overlaps = mutableMapOf<String, Long>()
            for (session in appSessions) {
                val overlapStart = maxOf(interval.startMs, session.startTimeMs)
                val overlapEnd = minOf(interval.endMs, session.endTimeMs)
                if (overlapEnd > overlapStart) {
                    val ms = overlapEnd - overlapStart
                    overlaps[session.packageName] = (overlaps[session.packageName] ?: 0L) + ms
                }
            }

            val totalOverlapMs = overlaps.values.sum()
            if (totalOverlapMs <= 0L) continue

            val intervalDuration = interval.endMs - interval.startMs
            val intervalConfidence = determineIntervalConfidence(
                source = interval.source,
                intervalDurationMs = intervalDuration,
                appCount = overlaps.size,
                dominantShare = overlaps.values.max().toDouble() / totalOverlapMs.toDouble()
            )
            val confScore = when (intervalConfidence) {
                ConfidenceLevel.HIGH -> 3.0
                ConfidenceLevel.MEDIUM -> 2.0
                ConfidenceLevel.LOW -> 1.0
            }

            overlaps.forEach { (pkg, overlapMs) ->
                val share = overlapMs.toDouble() / totalOverlapMs.toDouble()
                val appMah = interval.drainMah * share
                val acc = accumulators.getOrPut(pkg) { AppAccumulator() }
                acc.totalDrainMah += appMah
                val weight = appMah.coerceAtLeast(0.01)
                acc.weightedConfidenceSum += confScore * weight
                acc.weightSum += weight
            }
        }

        val estimates = accumulators.entries.map { (pkg, acc) ->
            val hasDrain = acc.weightSum > 0.0
            val estMah = if (hasDrain) acc.totalDrainMah else null
            val estPct = if (estMah != null && fullCapacityMah != null && fullCapacityMah > 0.0) {
                (estMah / fullCapacityMah) * 100.0
            } else {
                null
            }
            val confidence = if (!hasDrain) {
                ConfidenceLevel.LOW
            } else {
                val avg = acc.weightedConfidenceSum / acc.weightSum
                when {
                    avg >= 2.5 -> ConfidenceLevel.HIGH
                    avg >= 1.6 -> ConfidenceLevel.MEDIUM
                    else -> ConfidenceLevel.LOW
                }
            }
            AppDrainEstimate(
                packageName = pkg,
                foregroundDurationMs = acc.totalDurationMs,
                estimatedMah = estMah,
                estimatedCapacityPercent = estPct,
                confidence = confidence
            )
        }.sortedWith(
            compareByDescending<AppDrainEstimate> { it.estimatedMah ?: -1.0 }
                .thenByDescending { it.foregroundDurationMs }
        )

        return PeriodDrainSummary(
            fullCapacityMah = fullCapacityMah,
            isCapacityManual = isManual,
            totalScreenOnMs = totalScreenOnMs,
            totalDischargeMah = totalDischargeMah,
            offScreenDrainMah = if (hasOffScreenSamples) offScreenDrainMah else 0.0,
            appEstimates = estimates
        )
    }

    private fun computeIntervalDrain(
        prev: BatteryReading,
        next: BatteryReading,
        dtMs: Long,
        profile: UnitNormalizer.CurrentProfile,
        fullCapacityMah: Double?
    ): Pair<Double, DrainSource>? {
        val prevMah = prev.chargeCounterMah
        val nextMah = next.chargeCounterMah
        if (prevMah != null && nextMah != null && prevMah >= nextMah) {
            val deltaMah = prevMah - nextMah
            if (deltaMah <= 2500.0) {
                return deltaMah to DrainSource.CHARGE_COUNTER
            }
        }

        val ma1 = UnitNormalizer.toDischargeMilliamps(prev.currentNowUa, profile)
        val ma2 = UnitNormalizer.toDischargeMilliamps(next.currentNowUa, profile)
        val avgMa = when {
            ma1 != null && ma2 != null -> (ma1 + ma2) / 2.0
            ma1 != null -> ma1
            ma2 != null -> ma2
            else -> null
        }
        if (avgMa != null) {
            val hours = dtMs / 3_600_000.0
            return (avgMa * hours) to DrainSource.CURRENT_INTEGRATION
        }

        val lvl1 = prev.levelPercent
        val lvl2 = next.levelPercent
        if (fullCapacityMah != null && lvl1 != null && lvl2 != null && lvl1 >= lvl2) {
            val deltaPct = (lvl1 - lvl2).toDouble()
            return (deltaPct * fullCapacityMah / 100.0) to DrainSource.LEVEL_DROP_FALLBACK
        }

        return null
    }

    private fun determineIntervalConfidence(
        source: DrainSource,
        intervalDurationMs: Long,
        appCount: Int,
        dominantShare: Double
    ): ConfidenceLevel {
        if (source == DrainSource.LEVEL_DROP_FALLBACK) return ConfidenceLevel.LOW
        if (appCount > 3 || intervalDurationMs > MEDIUM_CONFIDENCE_MAX_INTERVAL_MS) {
            return ConfidenceLevel.LOW
        }
        if ((appCount == 1 || dominantShare >= 0.85) &&
            intervalDurationMs <= HIGH_CONFIDENCE_MAX_INTERVAL_MS
        ) {
            return ConfidenceLevel.HIGH
        }
        return ConfidenceLevel.MEDIUM
    }
}
