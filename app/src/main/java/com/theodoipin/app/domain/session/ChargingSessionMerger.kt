package com.theodoipin.app.domain.session

import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.ChargeSource
import com.theodoipin.app.domain.model.ChargingPeriodStats
import com.theodoipin.app.domain.model.ChargingSession

/**
 * Pure Kotlin state machine for charging session creation, 60-second replug merging,
 * ongoing updates, and equivalent-cycle calculation.
 */
object ChargingSessionMerger {

    const val REPLUG_MERGE_WINDOW_MS: Long = 60_000L

    /**
     * Handles a new [reading] given the latest stored session [latestSession] (either ongoing or recently ended).
     * Returns a [MergeOutcome] describing whether to insert a new session, update an existing one, or do nothing.
     */
    fun processReading(
        reading: BatteryReading,
        latestSession: ChargingSession?
    ): MergeOutcome {
        val level = reading.levelPercent ?: return MergeOutcome.NoChange
        val now = reading.timestampMs

        if (reading.isPlugged) {
            if (latestSession != null && latestSession.isOngoing) {
                return MergeOutcome.Update(
                    updateOngoingSession(latestSession, reading, level, now)
                )
            }

            if (latestSession != null &&
                !latestSession.isOngoing &&
                now >= latestSession.endTimeMs &&
                (now - latestSession.endTimeMs) <= REPLUG_MERGE_WINDOW_MS
            ) {
                return MergeOutcome.Update(
                    reopenMergedSession(latestSession, reading, level, now)
                )
            }

            return MergeOutcome.Insert(
                ChargingSession(
                    startTimeMs = now,
                    endTimeMs = now,
                    startLevel = level,
                    endLevel = level,
                    startMah = reading.chargeCounterMah,
                    endMah = reading.chargeCounterMah,
                    maxTempTenthsC = reading.temperatureTenthsC,
                    chargeSource = reading.chargeSource,
                    isOngoing = true,
                    reportedCycleCount = reading.cycleCount
                )
            )
        } else {
            if (latestSession != null && latestSession.isOngoing) {
                return MergeOutcome.Update(
                    closeSession(latestSession, reading, level, now)
                )
            }
            return MergeOutcome.NoChange
        }
    }

    /**
     * Computes plug-in count separately from equivalent cycles (sum of charged % / 100f).
     */
    fun computePeriodStats(
        sessions: List<ChargingSession>,
        latestReportedCycleCount: Int?
    ): ChargingPeriodStats {
        val plugCount = sessions.size
        val totalChargedPct = sessions.sumOf { it.chargedPercent }.toFloat()
        val equivalentCycles = totalChargedPct / 100f
        return ChargingPeriodStats(
            plugInCount = plugCount,
            totalChargedPercent = totalChargedPct,
            equivalentCycles = equivalentCycles,
            latestReportedCycleCount = latestReportedCycleCount
                ?: sessions.mapNotNull { it.reportedCycleCount }.maxOrNull()
        )
    }

    private fun updateOngoingSession(
        session: ChargingSession,
        reading: BatteryReading,
        level: Int,
        now: Long
    ): ChargingSession {
        return session.copy(
            endTimeMs = maxOf(session.endTimeMs, now),
            endLevel = level,
            endMah = reading.chargeCounterMah ?: session.endMah,
            maxTempTenthsC = maxNullable(session.maxTempTenthsC, reading.temperatureTenthsC),
            chargeSource = resolveChargeSource(session.chargeSource, reading.chargeSource),
            reportedCycleCount = reading.cycleCount ?: session.reportedCycleCount
        )
    }

    private fun reopenMergedSession(
        previous: ChargingSession,
        reading: BatteryReading,
        level: Int,
        now: Long
    ): ChargingSession {
        return previous.copy(
            endTimeMs = maxOf(previous.endTimeMs, now),
            endLevel = level,
            endMah = reading.chargeCounterMah ?: previous.endMah,
            maxTempTenthsC = maxNullable(previous.maxTempTenthsC, reading.temperatureTenthsC),
            chargeSource = resolveChargeSource(previous.chargeSource, reading.chargeSource),
            isOngoing = true,
            reportedCycleCount = reading.cycleCount ?: previous.reportedCycleCount
        )
    }

    private fun closeSession(
        session: ChargingSession,
        reading: BatteryReading,
        level: Int,
        now: Long
    ): ChargingSession {
        return session.copy(
            endTimeMs = maxOf(session.endTimeMs, now),
            endLevel = level,
            endMah = reading.chargeCounterMah ?: session.endMah,
            maxTempTenthsC = maxNullable(session.maxTempTenthsC, reading.temperatureTenthsC),
            isOngoing = false,
            reportedCycleCount = reading.cycleCount ?: session.reportedCycleCount
        )
    }

    private fun resolveChargeSource(existing: ChargeSource, incoming: ChargeSource): ChargeSource {
        return if (incoming != ChargeSource.UNKNOWN) incoming else existing
    }

    private fun maxNullable(a: Int?, b: Int?): Int? {
        return when {
            a == null -> b
            b == null -> a
            else -> maxOf(a, b)
        }
    }

    sealed interface MergeOutcome {
        data object NoChange : MergeOutcome
        data class Insert(val session: ChargingSession) : MergeOutcome
        data class Update(val session: ChargingSession) : MergeOutcome
    }
}
