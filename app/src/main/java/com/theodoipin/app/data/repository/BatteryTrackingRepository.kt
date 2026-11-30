package com.theodoipin.app.data.repository

import androidx.room.withTransaction
import com.theodoipin.app.data.local.db.BatterySampleEntity
import com.theodoipin.app.data.local.db.ChargingSessionEntity
import com.theodoipin.app.data.local.db.DailySummaryEntity
import com.theodoipin.app.data.local.db.PinDatabase
import com.theodoipin.app.data.local.db.TrackingGapEntity
import com.theodoipin.app.domain.model.AlertHistoryItem
import com.theodoipin.app.domain.model.Battery24hChartData
import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.ChargingPeriodStats
import com.theodoipin.app.domain.model.ChargingSession
import com.theodoipin.app.domain.model.DailyChartStat
import com.theodoipin.app.domain.model.ScreenSession
import com.theodoipin.app.domain.model.StatsPeriod
import com.theodoipin.app.domain.model.TrackingGap
import com.theodoipin.app.domain.session.ChargingSessionMerger
import com.theodoipin.app.domain.session.ChartDataAggregator
import com.theodoipin.app.domain.session.TrackingGapDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Coordinates persistence of battery samples, charging sessions, tracking gaps,
 * daily summaries, and 7-day / 12-month retention rules.
 */
class BatteryTrackingRepository(
    private val db: PinDatabase,
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() }
) {
    private val sampleDao = db.batterySampleDao()
    private val chargingDao = db.chargingSessionDao()
    private val gapDao = db.trackingGapDao()
    private val summaryDao = db.dailySummaryDao()
    private val screenDao = db.screenSessionDao()
    private val appUsageDao = db.appUsageSessionDao()
    private val alertHistoryDao = db.alertHistoryDao()

    fun observeLatestReading(): Flow<BatteryReading?> =
        sampleDao.observeLatestSample().map { it?.toDomain() }

    fun observeSampleCount(): Flow<Int> = sampleDao.observeSampleCount()

    fun observeGapCount(): Flow<Int> = gapDao.observeGapCount()

    fun observeRecentChargingSessions(limit: Int = 50): Flow<List<ChargingSession>> =
        chargingDao.observeRecentSessions(limit).map { list -> list.map { it.toDomain() } }

    fun observeGapsSince(sinceMs: Long): Flow<List<TrackingGap>> =
        gapDao.observeGapsSince(sinceMs).map { list -> list.map { it.toDomain() } }

    fun observeRecentAlerts(limit: Int = 50): Flow<List<AlertHistoryItem>> =
        alertHistoryDao.observeRecent(limit).map { list ->
            list.map {
                AlertHistoryItem(
                    id = it.id,
                    type = it.type,
                    timestampMs = it.timestampMs,
                    measuredValue = it.measuredValue,
                    packageName = it.packageName
                )
            }
        }

    fun observeBattery24hChartData(): Flow<Battery24hChartData> {
        val nowAtSubscribe = System.currentTimeMillis()
        val sinceMs = nowAtSubscribe - 24L * 60L * 60L * 1000L
        return combine(
            sampleDao.observeSamplesSince(sinceMs),
            gapDao.observeGapsSince(sinceMs)
        ) { samples, gaps ->
            val now = maxOf(
                System.currentTimeMillis(),
                samples.lastOrNull()?.timestampMs ?: 0L
            )
            ChartDataAggregator.build24hChartData(
                samples = samples.map { it.toDomain() },
                gaps = gaps.map { it.toDomain() },
                nowMs = now
            )
        }.flowOn(Dispatchers.Default)
    }

    fun observeDailyChartStats(daysCount: Int): Flow<List<DailyChartStat>> {
        val zone = zoneIdProvider()
        val today = LocalDate.now(zone)
        val sinceDate = today.minusDays((daysCount - 1).coerceAtLeast(0).toLong())
        val sinceMs = sinceDate.atStartOfDay(zone).toInstant().toEpochMilli()

        return combine(
            chargingDao.observeSessionsSince(sinceMs),
            screenDao.observeSince(sinceMs),
            summaryDao.observeSinceEpochDay(sinceDate.toEpochDay())
        ) { charges, screens, summaries ->
            ChartDataAggregator.buildDailyChartStats(
                daysCount = daysCount,
                today = today,
                chargingSessions = charges.map { it.toDomain() },
                screenSessions = screens.map {
                    ScreenSession(
                        id = it.id,
                        dateKey = it.dateKey,
                        startTimeMs = it.startTimeMs,
                        endTimeMs = it.endTimeMs
                    )
                },
                archivedSummaries = summaries.map {
                    ChartDataAggregator.ArchivedDaySummary(
                        dateKey = it.dateKey,
                        epochDay = it.dateEpochDay,
                        plugInCount = it.plugInCount,
                        totalChargedPercent = it.totalChargedPercent,
                        screenOnMs = it.screenOnMs
                    )
                },
                zoneId = zone
            )
        }.flowOn(Dispatchers.Default)
    }

    fun observePeriodChargingStats(period: StatsPeriod): Flow<ChargingPeriodStats> {
        val zone = zoneIdProvider()
        val today = LocalDate.now(zone)
        val days = period.days
        val sinceDate = if (days != null) today.minusDays((days - 1L).coerceAtLeast(0L)) else null
        val sinceMs = sinceDate?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: 0L
        val sinceEpochDay = sinceDate?.toEpochDay() ?: Long.MIN_VALUE

        return combine(
            chargingDao.observeSessionsSince(sinceMs),
            summaryDao.observeSinceEpochDay(sinceEpochDay),
            sampleDao.observeLatestSample()
        ) { recentSessions, summaries, latestSample ->
            val domainSessions = recentSessions.map { it.toDomain() }
            if (days != null && days <= 7L) {
                ChargingSessionMerger.computePeriodStats(
                    sessions = domainSessions,
                    latestReportedCycleCount = latestSample?.cycleCount
                )
            } else {
                // Beyond 7 days, detailed sessions may have been pruned; combine archived daily summaries
                // with active sessions from days not yet pruned.
                val sessionDates = domainSessions
                    .map { Instant.ofEpochMilli(it.startTimeMs).atZone(zone).toLocalDate().toEpochDay() }
                    .toSet()
                val archivedPlugCount = summaries
                    .filter { it.dateEpochDay !in sessionDates }
                    .sumOf { it.plugInCount }
                val archivedChargedPct = summaries
                    .filter { it.dateEpochDay !in sessionDates }
                    .sumOf { it.totalChargedPercent.toDouble() }
                    .toFloat()

                val recentStats = ChargingSessionMerger.computePeriodStats(
                    sessions = domainSessions,
                    latestReportedCycleCount = latestSample?.cycleCount
                )
                val totalPct = recentStats.totalChargedPercent + archivedChargedPct
                ChargingPeriodStats(
                    plugInCount = recentStats.plugInCount + archivedPlugCount,
                    totalChargedPercent = totalPct,
                    equivalentCycles = totalPct / 100f,
                    latestReportedCycleCount = recentStats.latestReportedCycleCount
                )
            }
        }
    }

    suspend fun recordBatchSamples(samples: List<BatteryReading>) {
        if (samples.isEmpty()) return
        db.withTransaction {
            sampleDao.insertSamples(samples.map { it.toEntity(isBoundary = false) })
            samples.forEach { reading ->
                processChargingUpdateLocked(reading)
            }
        }
    }

    suspend fun recordBoundaryReading(reading: BatteryReading) {
        db.withTransaction {
            sampleDao.insertSamples(listOf(reading.toEntity(isBoundary = true)))
            processChargingUpdateLocked(reading)
        }
    }

    suspend fun checkAndRecordGap(
        currentTimestampMs: Long,
        currentElapsedRealtimeMs: Long,
        expectedMaxIntervalMs: Long,
        isBootEvent: Boolean
    ): TrackingGap? {
        val latest = sampleDao.getLatestSample() ?: return null
        val gap = TrackingGapDetector.detectGap(
            lastSampleTimestampMs = latest.timestampMs,
            lastSampleElapsedRealtimeMs = latest.elapsedRealtimeMs,
            currentTimestampMs = currentTimestampMs,
            currentElapsedRealtimeMs = currentElapsedRealtimeMs,
            expectedMaxIntervalMs = expectedMaxIntervalMs,
            isBootEvent = isBootEvent
        ) ?: return null

        val insertedId = gapDao.insert(
            TrackingGapEntity(
                startTimeMs = gap.startTimeMs,
                endTimeMs = gap.endTimeMs,
                reason = gap.reason
            )
        )
        return gap.copy(id = insertedId)
    }

    suspend fun pruneExpiredData(nowMs: Long = System.currentTimeMillis()) {
        val zone = zoneIdProvider()
        val detailCutoffMs = nowMs - DETAIL_RETENTION_MS
        val summaryCutoffEpochDay = Instant.ofEpochMilli(nowMs)
            .atZone(zone)
            .toLocalDate()
            .minusMonths(SUMMARY_RETENTION_MONTHS)
            .toEpochDay()

        db.withTransaction {
            val expiredSessions = chargingDao.getClosedSessionsBefore(detailCutoffMs)
            if (expiredSessions.isNotEmpty()) {
                val groupedByDate = expiredSessions.groupBy { entity ->
                    Instant.ofEpochMilli(entity.startTimeMs).atZone(zone).toLocalDate()
                }
                groupedByDate.forEach { (date, sessionsOnDay) ->
                    val key = date.toString()
                    val existing = summaryDao.getByDateKey(key)
                    val addPlugCount = sessionsOnDay.size
                    val addChargedPct = sessionsOnDay.sumOf {
                        (it.endLevel - it.startLevel).coerceAtLeast(0)
                    }.toFloat()
                    summaryDao.upsert(
                        DailySummaryEntity(
                            dateKey = key,
                            dateEpochDay = date.toEpochDay(),
                            plugInCount = (existing?.plugInCount ?: 0) + addPlugCount,
                            totalChargedPercent = (existing?.totalChargedPercent ?: 0f) + addChargedPct,
                            screenOnMs = existing?.screenOnMs ?: 0L,
                            totalDrainMah = existing?.totalDrainMah,
                            offScreenDrainMah = existing?.offScreenDrainMah
                        )
                    )
                }
            }

            chargingDao.deleteClosedOlderThan(detailCutoffMs)
            sampleDao.deleteOlderThan(detailCutoffMs)
            gapDao.deleteOlderThan(detailCutoffMs)
            screenDao.deleteOlderThan(detailCutoffMs)
            appUsageDao.deleteOlderThan(detailCutoffMs)
            alertHistoryDao.deleteOlderThan(detailCutoffMs)
            summaryDao.deleteOlderThanEpochDay(summaryCutoffEpochDay)
        }
    }

    suspend fun clearAllData() {
        db.withTransaction {
            sampleDao.deleteAll()
            chargingDao.deleteAll()
            gapDao.deleteAll()
            screenDao.deleteAll()
            appUsageDao.deleteAll()
            alertHistoryDao.deleteAll()
            summaryDao.deleteAll()
        }
    }

    private suspend fun processChargingUpdateLocked(reading: BatteryReading) {
        val latestEntity = chargingDao.getLatestSession()
        when (val outcome = ChargingSessionMerger.processReading(reading, latestEntity?.toDomain())) {
            ChargingSessionMerger.MergeOutcome.NoChange -> Unit
            is ChargingSessionMerger.MergeOutcome.Insert -> {
                chargingDao.insert(outcome.session.toEntity())
            }
            is ChargingSessionMerger.MergeOutcome.Update -> {
                chargingDao.update(outcome.session.toEntity())
            }
        }
    }

    companion object {
        const val DETAIL_RETENTION_MS: Long = 7L * 24L * 60L * 60L * 1000L
        const val SUMMARY_RETENTION_MONTHS: Long = 12L
    }
}

private fun BatteryReading.toEntity(isBoundary: Boolean): BatterySampleEntity =
    BatterySampleEntity(
        timestampMs = timestampMs,
        elapsedRealtimeMs = elapsedRealtimeMs,
        levelPercent = levelPercent,
        chargeCounterUah = chargeCounterUah,
        currentNowUa = currentNowUa,
        voltageMv = voltageMv,
        temperatureTenthsC = temperatureTenthsC,
        status = status,
        plugged = plugged,
        isPlugged = isPlugged,
        isCharging = isCharging,
        chargeSource = chargeSource,
        isScreenOn = isScreenOn,
        cycleCount = cycleCount,
        isBoundary = isBoundary
    )

private fun BatterySampleEntity.toDomain(): BatteryReading =
    BatteryReading(
        timestampMs = timestampMs,
        elapsedRealtimeMs = elapsedRealtimeMs,
        level = levelPercent,
        scale = if (levelPercent != null) 100 else null,
        levelPercent = levelPercent,
        chargeCounterUah = chargeCounterUah,
        currentNowUa = currentNowUa,
        voltageMv = voltageMv,
        temperatureTenthsC = temperatureTenthsC,
        status = status,
        plugged = plugged,
        isPlugged = isPlugged,
        isCharging = isCharging,
        chargeSource = chargeSource,
        isScreenOn = isScreenOn,
        cycleCount = cycleCount
    )

private fun ChargingSessionEntity.toDomain(): ChargingSession =
    ChargingSession(
        id = id,
        startTimeMs = startTimeMs,
        endTimeMs = endTimeMs,
        startLevel = startLevel,
        endLevel = endLevel,
        startMah = startMah,
        endMah = endMah,
        maxTempTenthsC = maxTempTenthsC,
        chargeSource = chargeSource,
        isOngoing = isOngoing,
        reportedCycleCount = reportedCycleCount
    )

private fun ChargingSession.toEntity(): ChargingSessionEntity =
    ChargingSessionEntity(
        id = id,
        startTimeMs = startTimeMs,
        endTimeMs = endTimeMs,
        startLevel = startLevel,
        endLevel = endLevel,
        startMah = startMah,
        endMah = endMah,
        maxTempTenthsC = maxTempTenthsC,
        chargeSource = chargeSource,
        isOngoing = isOngoing,
        reportedCycleCount = reportedCycleCount
    )

private fun TrackingGapEntity.toDomain(): TrackingGap =
    TrackingGap(
        id = id,
        startTimeMs = startTimeMs,
        endTimeMs = endTimeMs,
        reason = reason
    )
