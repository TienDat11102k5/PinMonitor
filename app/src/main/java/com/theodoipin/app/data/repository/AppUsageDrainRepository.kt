package com.theodoipin.app.data.repository

import androidx.room.withTransaction
import com.theodoipin.app.data.local.db.AppUsageSessionEntity
import com.theodoipin.app.data.local.db.BatterySampleEntity
import com.theodoipin.app.data.local.db.DailySummaryEntity
import com.theodoipin.app.data.local.db.PinDatabase
import com.theodoipin.app.data.local.db.ScreenSessionEntity
import com.theodoipin.app.data.local.prefs.UserPreferencesRepository
import com.theodoipin.app.data.system.BatteryReader
import com.theodoipin.app.data.system.UsageEventsReader
import com.theodoipin.app.domain.estimator.AppDrainAllocator
import com.theodoipin.app.domain.model.AppUsageSession
import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.PeriodDrainSummary
import com.theodoipin.app.domain.model.StatsPeriod
import com.theodoipin.app.domain.session.ScreenSessionBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Syncs system UsageEvents into Room without duplicates and calculates honest
 * per-app battery drain estimates alongside off-screen drain.
 */
class AppUsageDrainRepository(
    private val db: PinDatabase,
    private val prefsRepository: UserPreferencesRepository,
    private val usageEventsReader: UsageEventsReader,
    private val batteryReader: BatteryReader,
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() }
) {
    private val sampleDao = db.batterySampleDao()
    private val screenDao = db.screenSessionDao()
    private val appUsageDao = db.appUsageSessionDao()
    private val summaryDao = db.dailySummaryDao()

    fun hasUsageAccessPermission(): Boolean = usageEventsReader.hasUsageAccessPermission()

    suspend fun syncUsageEvents(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!usageEventsReader.hasUsageAccessPermission()) return false

        val lastSyncMs = prefsRepository.getLastUsageSyncMs()
        val lookbackLimitMs = nowMs - INITIAL_LOOKBACK_MS
        val windowStartMs = if (lastSyncMs > 0L) {
            (lastSyncMs - OVERLAP_LOOKBACK_MS).coerceAtLeast(lookbackLimitMs)
        } else {
            lookbackLimitMs
        }
        if (nowMs <= windowStartMs) return true

        val events = usageEventsReader.readEvents(windowStartMs, nowMs)
        val zone = zoneIdProvider()
        val isScreenOnNow = batteryReader.isScreenInteractive()

        val screenSessions = ScreenSessionBuilder.buildScreenSessions(
            events = events,
            windowStartMs = windowStartMs,
            windowEndMs = nowMs,
            wasScreenOnAtStart = false,
            isScreenOnAtEnd = isScreenOnNow,
            zoneProvider = { zone }
        )

        val appSessions = ScreenSessionBuilder.buildAppUsageSessions(
            events = events,
            windowStartMs = windowStartMs,
            windowEndMs = nowMs
        )

        db.withTransaction {
            if (screenSessions.isNotEmpty()) {
                screenDao.upsertAll(
                    screenSessions.map {
                        ScreenSessionEntity(
                            dateKey = it.dateKey,
                            startTimeMs = it.startTimeMs,
                            endTimeMs = it.endTimeMs
                        )
                    }
                )
            }
            if (appSessions.isNotEmpty()) {
                appUsageDao.upsertAll(
                    appSessions.map {
                        AppUsageSessionEntity(
                            packageName = it.packageName,
                            startTimeMs = it.startTimeMs,
                            endTimeMs = it.endTimeMs
                        )
                    }
                )
            }

            // Refresh daily screen-on totals for days represented in Room.
            val affectedDates = screenSessions.map { it.dateKey }.toSet()
            affectedDates.forEach { dateKey ->
                val date = LocalDate.parse(dateKey)
                val daySessions = screenDao.getByDateKey(dateKey)
                val totalScreenMs = daySessions.sumOf { (it.endTimeMs - it.startTimeMs).coerceAtLeast(0L) }
                val existing = summaryDao.getByDateKey(dateKey)
                summaryDao.upsert(
                    DailySummaryEntity(
                        dateKey = dateKey,
                        dateEpochDay = date.toEpochDay(),
                        plugInCount = existing?.plugInCount ?: 0,
                        totalChargedPercent = existing?.totalChargedPercent ?: 0f,
                        screenOnMs = totalScreenMs,
                        totalDrainMah = existing?.totalDrainMah,
                        offScreenDrainMah = existing?.offScreenDrainMah
                    )
                )
            }
        }

        prefsRepository.setLastUsageSyncMs(nowMs)
        return true
    }

    fun observePeriodDrainSummary(period: StatsPeriod): Flow<PeriodDrainSummary> {
        val zone = zoneIdProvider()
        val today = LocalDate.now(zone)
        val days = period.days
        val sinceDate = if (days != null) today.minusDays((days - 1L).coerceAtLeast(0L)) else null
        val sinceMs = sinceDate?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: 0L
        val sinceEpochDay = sinceDate?.toEpochDay() ?: Long.MIN_VALUE

        return combine(
            sampleDao.observeSamplesSince(sinceMs),
            screenDao.observeSince(sinceMs),
            appUsageDao.observeSince(sinceMs),
            summaryDao.observeSinceEpochDay(sinceEpochDay),
            prefsRepository.manualCapacityMahFlow
        ) { samples, screenSessions, appSessions, archivedSummaries, manualCapacity ->
            val domainSamples = samples.map { it.toDomainReading() }
            val domainApps = appSessions.mapNotNull { session ->
                val clippedStart = maxOf(session.startTimeMs, sinceMs)
                if (session.endTimeMs <= clippedStart) {
                    null
                } else {
                    AppUsageSession(
                        id = session.id,
                        packageName = session.packageName,
                        startTimeMs = clippedStart,
                        endTimeMs = session.endTimeMs
                    )
                }
            }
            val detailedScreenDates = screenSessions.map { it.dateKey }.toSet()
            val detailedScreenMs = screenSessions.sumOf { session ->
                val clippedStart = maxOf(session.startTimeMs, sinceMs)
                (session.endTimeMs - clippedStart).coerceAtLeast(0L)
            }
            val archivedScreenMs = if (days == null || days > 7L) {
                archivedSummaries
                    .filter { it.dateKey !in detailedScreenDates }
                    .sumOf { it.screenOnMs }
            } else {
                0L
            }

            AppDrainAllocator.calculatePeriodDrain(
                samples = domainSamples,
                appSessions = domainApps,
                totalScreenOnMs = detailedScreenMs + archivedScreenMs,
                manualCapacityMah = manualCapacity
            )
        }.flowOn(Dispatchers.Default)
    }

    companion object {
        private const val INITIAL_LOOKBACK_MS: Long = 5L * 24L * 60L * 60L * 1000L
        private const val OVERLAP_LOOKBACK_MS: Long = 10L * 60L * 1000L
    }
}

private fun BatterySampleEntity.toDomainReading(): BatteryReading =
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
