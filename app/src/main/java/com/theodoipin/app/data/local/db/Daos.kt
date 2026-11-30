package com.theodoipin.app.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BatterySampleDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSamples(samples: List<BatterySampleEntity>)

    @Query("SELECT * FROM battery_samples ORDER BY timestampMs DESC LIMIT 1")
    suspend fun getLatestSample(): BatterySampleEntity?

    @Query("SELECT * FROM battery_samples ORDER BY timestampMs DESC LIMIT 1")
    fun observeLatestSample(): Flow<BatterySampleEntity?>

    @Query("SELECT * FROM battery_samples WHERE timestampMs >= :sinceMs ORDER BY timestampMs ASC")
    fun observeSamplesSince(sinceMs: Long): Flow<List<BatterySampleEntity>>

    @Query("SELECT * FROM battery_samples WHERE timestampMs >= :sinceMs ORDER BY timestampMs ASC")
    suspend fun getSamplesSince(sinceMs: Long): List<BatterySampleEntity>

    @Query("SELECT COUNT(*) FROM battery_samples")
    fun observeSampleCount(): Flow<Int>

    @Query("DELETE FROM battery_samples WHERE timestampMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int

    @Query("DELETE FROM battery_samples")
    suspend fun deleteAll()
}

@Dao
interface ChargingSessionDao {
    @Insert
    suspend fun insert(session: ChargingSessionEntity): Long

    @Update
    suspend fun update(session: ChargingSessionEntity)

    @Query("SELECT * FROM charging_sessions ORDER BY endTimeMs DESC LIMIT 1")
    suspend fun getLatestSession(): ChargingSessionEntity?

    @Query("SELECT * FROM charging_sessions WHERE isOngoing = 1 ORDER BY startTimeMs DESC LIMIT 1")
    fun observeOngoingSession(): Flow<ChargingSessionEntity?>

    @Query("SELECT * FROM charging_sessions WHERE startTimeMs >= :sinceMs ORDER BY startTimeMs DESC")
    fun observeSessionsSince(sinceMs: Long): Flow<List<ChargingSessionEntity>>

    @Query("SELECT * FROM charging_sessions ORDER BY startTimeMs DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int): Flow<List<ChargingSessionEntity>>

    @Query("SELECT * FROM charging_sessions WHERE endTimeMs < :cutoffMs AND isOngoing = 0")
    suspend fun getClosedSessionsBefore(cutoffMs: Long): List<ChargingSessionEntity>

    @Query("DELETE FROM charging_sessions WHERE endTimeMs < :cutoffMs AND isOngoing = 0")
    suspend fun deleteClosedOlderThan(cutoffMs: Long): Int

    @Query("DELETE FROM charging_sessions")
    suspend fun deleteAll()
}

@Dao
interface TrackingGapDao {
    @Insert
    suspend fun insert(gap: TrackingGapEntity): Long

    @Query("SELECT * FROM tracking_gaps WHERE endTimeMs >= :sinceMs ORDER BY startTimeMs DESC")
    fun observeGapsSince(sinceMs: Long): Flow<List<TrackingGapEntity>>

    @Query("SELECT COUNT(*) FROM tracking_gaps")
    fun observeGapCount(): Flow<Int>

    @Query("DELETE FROM tracking_gaps WHERE endTimeMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int

    @Query("DELETE FROM tracking_gaps")
    suspend fun deleteAll()
}

@Dao
interface DailySummaryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(summary: DailySummaryEntity)

    @Query("SELECT * FROM daily_summaries WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getByDateKey(dateKey: String): DailySummaryEntity?

    @Query("SELECT * FROM daily_summaries WHERE dateEpochDay >= :sinceEpochDay ORDER BY dateEpochDay DESC")
    fun observeSinceEpochDay(sinceEpochDay: Long): Flow<List<DailySummaryEntity>>

    @Query("DELETE FROM daily_summaries WHERE dateEpochDay < :cutoffEpochDay")
    suspend fun deleteOlderThanEpochDay(cutoffEpochDay: Long): Int

    @Query("DELETE FROM daily_summaries")
    suspend fun deleteAll()
}

@Dao
interface ScreenSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sessions: List<ScreenSessionEntity>)

    @Query("SELECT * FROM screen_sessions WHERE endTimeMs >= :sinceMs ORDER BY startTimeMs ASC")
    fun observeSince(sinceMs: Long): Flow<List<ScreenSessionEntity>>

    @Query("SELECT * FROM screen_sessions WHERE dateKey = :dateKey ORDER BY startTimeMs ASC")
    fun observeByDateKey(dateKey: String): Flow<List<ScreenSessionEntity>>

    @Query("SELECT * FROM screen_sessions WHERE dateKey = :dateKey ORDER BY startTimeMs ASC")
    suspend fun getByDateKey(dateKey: String): List<ScreenSessionEntity>

    @Query("DELETE FROM screen_sessions WHERE endTimeMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int

    @Query("DELETE FROM screen_sessions")
    suspend fun deleteAll()
}

@Dao
interface AppUsageSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sessions: List<AppUsageSessionEntity>)

    @Query("SELECT * FROM app_usage_sessions WHERE endTimeMs >= :sinceMs ORDER BY startTimeMs ASC")
    fun observeSince(sinceMs: Long): Flow<List<AppUsageSessionEntity>>

    @Query("SELECT * FROM app_usage_sessions WHERE endTimeMs >= :sinceMs ORDER BY startTimeMs ASC")
    suspend fun getSince(sinceMs: Long): List<AppUsageSessionEntity>

    @Query("DELETE FROM app_usage_sessions WHERE endTimeMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int

    @Query("DELETE FROM app_usage_sessions")
    suspend fun deleteAll()
}

@Dao
interface AlertHistoryDao {
    @Insert
    suspend fun insertAll(items: List<AlertHistoryEntity>)

    @Query("SELECT * FROM alert_history ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<AlertHistoryEntity>>

    @Query("DELETE FROM alert_history WHERE timestampMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int

    @Query("DELETE FROM alert_history")
    suspend fun deleteAll()
}
