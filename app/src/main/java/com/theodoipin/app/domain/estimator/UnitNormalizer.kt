package com.theodoipin.app.domain.estimator

import com.theodoipin.app.domain.model.BatteryHealthEstimate
import com.theodoipin.app.domain.model.BatteryReading
import kotlin.math.abs

/**
 * Normalizes OEM-dependent current_now units (µA vs mA) and sign conventions,
 * and filters physically invalid sensor spikes.
 */
object UnitNormalizer {

    enum class CurrentUnit {
        MICRO_AMPS,
        MILLI_AMPS
    }

    enum class DischargeSign {
        POSITIVE_WHEN_DISCHARGING,
        NEGATIVE_WHEN_DISCHARGING
    }

    data class CurrentProfile(
        val unit: CurrentUnit,
        val dischargeSign: DischargeSign
    )

    private const val UNIT_THRESHOLD_UA = 15_000L
    private const val MAX_VALID_MA = 15_000.0
    private const val MIN_VALID_ABS_RAW = 1L

    /**
     * Infers unit (µA vs mA) and discharge sign from observed [samples].
     */
    fun inferProfile(samples: List<BatteryReading>): CurrentProfile {
        val nonZeroRaw = samples.mapNotNull { it.currentNowUa }.filter { abs(it) >= MIN_VALID_ABS_RAW }
        val unit = if (nonZeroRaw.any { abs(it) >= UNIT_THRESHOLD_UA }) {
            CurrentUnit.MICRO_AMPS
        } else if (nonZeroRaw.isNotEmpty()) {
            CurrentUnit.MILLI_AMPS
        } else {
            CurrentUnit.MICRO_AMPS
        }

        val dischargingValues = samples
            .filter { !it.isPlugged }
            .mapNotNull { it.currentNowUa }
            .filter { abs(it) >= MIN_VALID_ABS_RAW }

        val negCount = dischargingValues.count { it < 0L }
        val posCount = dischargingValues.count { it > 0L }

        val sign = when {
            negCount > posCount -> DischargeSign.NEGATIVE_WHEN_DISCHARGING
            posCount > negCount -> DischargeSign.POSITIVE_WHEN_DISCHARGING
            else -> {
                // Tie-breaker: inspect charging samples (opposite sign of discharge).
                val chargingValues = samples
                    .filter { it.isCharging }
                    .mapNotNull { it.currentNowUa }
                    .filter { abs(it) >= MIN_VALID_ABS_RAW }
                val chargePos = chargingValues.count { it > 0L }
                val chargeNeg = chargingValues.count { it < 0L }
                if (chargePos > chargeNeg) {
                    DischargeSign.NEGATIVE_WHEN_DISCHARGING
                } else {
                    DischargeSign.POSITIVE_WHEN_DISCHARGING
                }
            }
        }

        return CurrentProfile(unit = unit, dischargeSign = sign)
    }

    /**
     * Converts a raw `CURRENT_NOW` value during a non-charging interval into positive discharge mA.
     * Returns null when the value is missing, physically impossible, or has the wrong sign (noise).
     */
    fun toDischargeMilliamps(rawCurrent: Long?, profile: CurrentProfile): Double? {
        if (rawCurrent == null || rawCurrent == Long.MIN_VALUE || rawCurrent == Int.MIN_VALUE.toLong()) {
            return null
        }

        val magnitudeMa = when (profile.unit) {
            CurrentUnit.MICRO_AMPS -> abs(rawCurrent) / 1000.0
            CurrentUnit.MILLI_AMPS -> abs(rawCurrent).toDouble()
        }

        if (magnitudeMa > MAX_VALID_MA) return null
        if (rawCurrent == 0L) return 0.0

        val isDischargingSign = when (profile.dischargeSign) {
            DischargeSign.POSITIVE_WHEN_DISCHARGING -> rawCurrent > 0L
            DischargeSign.NEGATIVE_WHEN_DISCHARGING -> rawCurrent < 0L
        }

        return if (isDischargingSign) magnitudeMa else null
    }

    /**
     * Converts raw `BATTERY_PROPERTY_CHARGE_COUNTER` to mAh.
     * Standard Android reports µAh (e.g., 3_538_000), while some OEMs (e.g., Xiaomi) report mAh directly (e.g., 3_538).
     */
    fun toChargeCounterMah(rawChargeCounter: Long?, levelPercent: Int?): Double? {
        if (rawChargeCounter == null || rawChargeCounter <= 0L || rawChargeCounter == Long.MIN_VALUE) {
            return null
        }

        val asMicroAhToMah = rawChargeCounter / 1000.0
        val asDirectMah = rawChargeCounter.toDouble()

        if (levelPercent != null && levelPercent in 5..100) {
            val fraction = levelPercent / 100.0
            val capIfMicro = asMicroAhToMah / fraction
            val capIfDirect = asDirectMah / fraction
            val microValid = capIfMicro in 800.0..20_000.0
            val directValid = capIfDirect in 800.0..20_000.0
            if (microValid && !directValid) return asMicroAhToMah
            if (directValid && !microValid) return asDirectMah
        }

        return if (rawChargeCounter >= 50_000L) {
            asMicroAhToMah
        } else if (rawChargeCounter in 50L..25_000L) {
            asDirectMah
        } else {
            null
        }
    }
}

/**
 * Estimates full battery capacity (mAh) either from user input or the median of valid
 * `CHARGE_COUNTER / (level / 100)` observations.
 */
object CapacityEstimator {

    private const val MIN_SAMPLE_LEVEL_PERCENT = 15
    private const val MIN_VALID_CAPACITY_MAH = 800.0
    private const val MAX_VALID_CAPACITY_MAH = 20_000.0

    fun resolveFullCapacityMah(
        manualCapacityMah: Double?,
        samples: List<BatteryReading>
    ): Pair<Double?, Boolean> {
        if (manualCapacityMah != null && manualCapacityMah in MIN_VALID_CAPACITY_MAH..MAX_VALID_CAPACITY_MAH) {
            return manualCapacityMah to true
        }
        return estimateMedianCapacityMah(samples) to false
    }

    fun estimateMedianCapacityMah(samples: List<BatteryReading>): Double? {
        val estimates = samples.mapNotNull { sample ->
            val level = sample.levelPercent ?: return@mapNotNull null
            val counterMah = sample.chargeCounterMah ?: return@mapNotNull null
            if (level < MIN_SAMPLE_LEVEL_PERCENT || counterMah <= 100.0) return@mapNotNull null
            val estimatedFull = counterMah / (level / 100.0)
            estimatedFull.takeIf { it in MIN_VALID_CAPACITY_MAH..MAX_VALID_CAPACITY_MAH }
        }.sorted()

        if (estimates.isEmpty()) return null
        val mid = estimates.size / 2
        return if (estimates.size % 2 == 1) {
            estimates[mid]
        } else {
            (estimates[mid - 1] + estimates[mid]) / 2.0
        }
    }

    /**
     * Computes estimated wear % and remaining health % given [currentFullMah] and [designCapacityMah].
     * Returns null when either capacity is missing or invalid.
     */
    fun calculateBatteryHealth(
        currentFullMah: Double?,
        isCurrentFullManual: Boolean,
        designCapacityMah: Double?
    ): BatteryHealthEstimate? {
        if (currentFullMah == null || designCapacityMah == null) return null
        if (currentFullMah !in MIN_VALID_CAPACITY_MAH..MAX_VALID_CAPACITY_MAH) return null
        if (designCapacityMah !in MIN_VALID_CAPACITY_MAH..MAX_VALID_CAPACITY_MAH) return null

        val rawWear = ((designCapacityMah - currentFullMah) / designCapacityMah) * 100.0
        val wearPercent = rawWear.coerceIn(0.0, 100.0)
        val healthPercent = (100.0 - wearPercent).coerceIn(0.0, 100.0)

        return BatteryHealthEstimate(
            currentFullMah = currentFullMah,
            designCapacityMah = designCapacityMah,
            wearPercent = wearPercent,
            healthPercent = healthPercent,
            isCurrentFullManual = isCurrentFullManual
        )
    }
}
