package com.theodoipin.app.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.theodoipin.app.domain.model.AlertConfig
import com.theodoipin.app.domain.model.AlertCooldownState
import com.theodoipin.app.domain.model.AlertType
import com.theodoipin.app.domain.model.AppLanguage
import com.theodoipin.app.domain.model.AppThemeMode
import com.theodoipin.app.domain.model.TrackingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pin_user_prefs"
)

/**
 * Persists user settings and alert configurations offline via Jetpack DataStore Preferences.
 */
class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val TRACKING_MODE = stringPreferencesKey("tracking_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SAMPLING_INTERVAL_SECONDS = intPreferencesKey("sampling_interval_seconds")
        val ACCURATE_EXPLANATION_SEEN = booleanPreferencesKey("accurate_explanation_seen")
        val MANUAL_CAPACITY_MAH = doublePreferencesKey("manual_capacity_mah")
        val DESIGN_CAPACITY_MAH = doublePreferencesKey("design_capacity_mah")
        val LAST_USAGE_SYNC_MS = longPreferencesKey("last_usage_sync_ms")

        // Alert toggles & thresholds
        val ALERT_LOW_ENABLED = booleanPreferencesKey("alert_low_enabled")
        val ALERT_LOW_PCT = intPreferencesKey("alert_low_pct")
        val ALERT_CHARGE_ENABLED = booleanPreferencesKey("alert_charge_enabled")
        val ALERT_CHARGE_PCT = intPreferencesKey("alert_charge_pct")
        val ALERT_TEMP_ENABLED = booleanPreferencesKey("alert_temp_enabled")
        val ALERT_TEMP_C = floatPreferencesKey("alert_temp_c")
        val ALERT_FAST_DRAIN_ENABLED = booleanPreferencesKey("alert_fast_drain_enabled")
        val ALERT_FAST_DRAIN_PCT_HR = intPreferencesKey("alert_fast_drain_pct_hr")
        val ALERT_HIGH_APP_ENABLED = booleanPreferencesKey("alert_high_app_enabled")
        val ALERT_HIGH_APP_PCT = intPreferencesKey("alert_high_app_pct")
        val ALERT_QUIET_ENABLED = booleanPreferencesKey("alert_quiet_enabled")
        val ALERT_QUIET_START_HR = intPreferencesKey("alert_quiet_start_hr")
        val ALERT_QUIET_END_HR = intPreferencesKey("alert_quiet_end_hr")

        // Cooldown / deduplication state
        val COOLDOWN_LOW_MS = longPreferencesKey("cooldown_low_ms")
        val COOLDOWN_CHARGE_MS = longPreferencesKey("cooldown_charge_ms")
        val COOLDOWN_TEMP_MS = longPreferencesKey("cooldown_temp_ms")
        val COOLDOWN_FAST_DRAIN_MS = longPreferencesKey("cooldown_fast_drain_ms")
        val COOLDOWN_HIGH_APP_MS = longPreferencesKey("cooldown_high_app_ms")
        val COOLDOWN_CHARGE_ARMED = booleanPreferencesKey("cooldown_charge_armed")
        val COOLDOWN_APP_DATE = stringPreferencesKey("cooldown_app_date")
        val COOLDOWN_APP_PACKAGES = stringSetPreferencesKey("cooldown_app_packages")
    }

    private val safeData: Flow<Preferences> = context.userPrefsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }

    val languageFlow: Flow<AppLanguage> = safeData.map { prefs ->
        AppLanguage.fromTag(prefs[Keys.LANGUAGE])
    }

    val trackingModeFlow: Flow<TrackingMode> = safeData.map { prefs ->
        val raw = prefs[Keys.TRACKING_MODE]
        TrackingMode.entries.firstOrNull { it.name == raw } ?: TrackingMode.ACCURATE
    }

    val themeModeFlow: Flow<AppThemeMode> = safeData.map { prefs ->
        val raw = prefs[Keys.THEME_MODE]
        AppThemeMode.entries.firstOrNull { it.name == raw } ?: AppThemeMode.SYSTEM
    }

    val samplingIntervalSecondsFlow: Flow<Int> = safeData.map { prefs ->
        (prefs[Keys.SAMPLING_INTERVAL_SECONDS] ?: DEFAULT_SAMPLING_SECONDS).coerceIn(15, 600)
    }

    val hasSeenAccurateExplanationFlow: Flow<Boolean> = safeData.map { prefs ->
        prefs[Keys.ACCURATE_EXPLANATION_SEEN] ?: false
    }

    val manualCapacityMahFlow: Flow<Double?> = safeData.map { prefs ->
        prefs[Keys.MANUAL_CAPACITY_MAH]?.takeIf { it in 800.0..20_000.0 }
    }

    val designCapacityMahFlow: Flow<Double?> = safeData.map { prefs ->
        prefs[Keys.DESIGN_CAPACITY_MAH]?.takeIf { it in 800.0..20_000.0 }
    }

    val lastUsageSyncMsFlow: Flow<Long> = safeData.map { prefs ->
        prefs[Keys.LAST_USAGE_SYNC_MS] ?: 0L
    }

    val alertConfigFlow: Flow<AlertConfig> = safeData.map { prefs ->
        AlertConfig(
            lowBatteryEnabled = prefs[Keys.ALERT_LOW_ENABLED] ?: true,
            lowBatteryThresholdPct = (prefs[Keys.ALERT_LOW_PCT] ?: 20).coerceIn(5, 50),
            chargeTargetEnabled = prefs[Keys.ALERT_CHARGE_ENABLED] ?: true,
            chargeTargetThresholdPct = (prefs[Keys.ALERT_CHARGE_PCT] ?: 80).coerceIn(50, 100),
            highTempEnabled = prefs[Keys.ALERT_TEMP_ENABLED] ?: true,
            highTempThresholdC = (prefs[Keys.ALERT_TEMP_C] ?: 42.0f).coerceIn(35.0f, 55.0f),
            fastDrainEnabled = prefs[Keys.ALERT_FAST_DRAIN_ENABLED] ?: true,
            fastDrainThresholdPctPerHour = (prefs[Keys.ALERT_FAST_DRAIN_PCT_HR] ?: 15).coerceIn(5, 50),
            highAppUsageEnabled = prefs[Keys.ALERT_HIGH_APP_ENABLED] ?: true,
            highAppUsageThresholdPct = (prefs[Keys.ALERT_HIGH_APP_PCT] ?: 20).coerceIn(5, 60),
            quietHoursEnabled = prefs[Keys.ALERT_QUIET_ENABLED] ?: false,
            quietStartHour = (prefs[Keys.ALERT_QUIET_START_HR] ?: 22).coerceIn(0, 23),
            quietEndHour = (prefs[Keys.ALERT_QUIET_END_HR] ?: 7).coerceIn(0, 23)
        )
    }

    val alertCooldownFlow: Flow<AlertCooldownState> = safeData.map { prefs ->
        val map = buildMap<AlertType, Long> {
            prefs[Keys.COOLDOWN_LOW_MS]?.let { put(AlertType.LOW_BATTERY, it) }
            prefs[Keys.COOLDOWN_CHARGE_MS]?.let { put(AlertType.CHARGE_TARGET, it) }
            prefs[Keys.COOLDOWN_TEMP_MS]?.let { put(AlertType.HIGH_TEMPERATURE, it) }
            prefs[Keys.COOLDOWN_FAST_DRAIN_MS]?.let { put(AlertType.FAST_DRAIN, it) }
            prefs[Keys.COOLDOWN_HIGH_APP_MS]?.let { put(AlertType.HIGH_APP_USAGE, it) }
        }
        AlertCooldownState(
            lastTriggeredByTypeMs = map,
            chargeTargetArmed = prefs[Keys.COOLDOWN_CHARGE_ARMED] ?: true,
            lastHighAppAlertDateKey = prefs[Keys.COOLDOWN_APP_DATE],
            alertedAppPackagesToday = prefs[Keys.COOLDOWN_APP_PACKAGES] ?: emptySet()
        )
    }

    suspend fun getSavedLanguage(): AppLanguage = languageFlow.first()

    suspend fun getTrackingMode(): TrackingMode = trackingModeFlow.first()

    suspend fun getSamplingIntervalSeconds(): Int = samplingIntervalSecondsFlow.first()

    suspend fun getManualCapacityMah(): Double? = manualCapacityMahFlow.first()

    suspend fun getLastUsageSyncMs(): Long = lastUsageSyncMsFlow.first()

    suspend fun getAlertConfig(): AlertConfig = alertConfigFlow.first()

    suspend fun getAlertCooldownState(): AlertCooldownState = alertCooldownFlow.first()

    suspend fun setLanguage(language: AppLanguage) {
        context.userPrefsDataStore.edit { it[Keys.LANGUAGE] = language.tag }
    }

    suspend fun setTrackingMode(mode: TrackingMode) {
        context.userPrefsDataStore.edit { it[Keys.TRACKING_MODE] = mode.name }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.userPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setSamplingIntervalSeconds(seconds: Int) {
        context.userPrefsDataStore.edit {
            it[Keys.SAMPLING_INTERVAL_SECONDS] = seconds.coerceIn(15, 600)
        }
    }

    suspend fun setAccurateExplanationSeen() {
        context.userPrefsDataStore.edit { it[Keys.ACCURATE_EXPLANATION_SEEN] = true }
    }

    suspend fun setManualCapacityMah(capacityMah: Double?) {
        context.userPrefsDataStore.edit { prefs ->
            if (capacityMah == null) {
                prefs.remove(Keys.MANUAL_CAPACITY_MAH)
            } else {
                prefs[Keys.MANUAL_CAPACITY_MAH] = capacityMah.coerceIn(800.0, 20_000.0)
            }
        }
    }

    suspend fun setDesignCapacityMah(capacityMah: Double?) {
        context.userPrefsDataStore.edit { prefs ->
            if (capacityMah == null) {
                prefs.remove(Keys.DESIGN_CAPACITY_MAH)
            } else {
                prefs[Keys.DESIGN_CAPACITY_MAH] = capacityMah.coerceIn(800.0, 20_000.0)
            }
        }
    }

    suspend fun setLastUsageSyncMs(timestampMs: Long) {
        context.userPrefsDataStore.edit { it[Keys.LAST_USAGE_SYNC_MS] = timestampMs }
    }

    suspend fun updateAlertConfig(transform: (AlertConfig) -> AlertConfig) {
        context.userPrefsDataStore.edit { prefs ->
            val current = AlertConfig(
                lowBatteryEnabled = prefs[Keys.ALERT_LOW_ENABLED] ?: true,
                lowBatteryThresholdPct = (prefs[Keys.ALERT_LOW_PCT] ?: 20).coerceIn(5, 50),
                chargeTargetEnabled = prefs[Keys.ALERT_CHARGE_ENABLED] ?: true,
                chargeTargetThresholdPct = (prefs[Keys.ALERT_CHARGE_PCT] ?: 80).coerceIn(50, 100),
                highTempEnabled = prefs[Keys.ALERT_TEMP_ENABLED] ?: true,
                highTempThresholdC = (prefs[Keys.ALERT_TEMP_C] ?: 42.0f).coerceIn(35.0f, 55.0f),
                fastDrainEnabled = prefs[Keys.ALERT_FAST_DRAIN_ENABLED] ?: true,
                fastDrainThresholdPctPerHour = (prefs[Keys.ALERT_FAST_DRAIN_PCT_HR] ?: 15).coerceIn(5, 50),
                highAppUsageEnabled = prefs[Keys.ALERT_HIGH_APP_ENABLED] ?: true,
                highAppUsageThresholdPct = (prefs[Keys.ALERT_HIGH_APP_PCT] ?: 20).coerceIn(5, 60),
                quietHoursEnabled = prefs[Keys.ALERT_QUIET_ENABLED] ?: false,
                quietStartHour = (prefs[Keys.ALERT_QUIET_START_HR] ?: 22).coerceIn(0, 23),
                quietEndHour = (prefs[Keys.ALERT_QUIET_END_HR] ?: 7).coerceIn(0, 23)
            )
            val next = transform(current)
            prefs[Keys.ALERT_LOW_ENABLED] = next.lowBatteryEnabled
            prefs[Keys.ALERT_LOW_PCT] = next.lowBatteryThresholdPct.coerceIn(5, 50)
            prefs[Keys.ALERT_CHARGE_ENABLED] = next.chargeTargetEnabled
            prefs[Keys.ALERT_CHARGE_PCT] = next.chargeTargetThresholdPct.coerceIn(50, 100)
            prefs[Keys.ALERT_TEMP_ENABLED] = next.highTempEnabled
            prefs[Keys.ALERT_TEMP_C] = next.highTempThresholdC.coerceIn(35.0f, 55.0f)
            prefs[Keys.ALERT_FAST_DRAIN_ENABLED] = next.fastDrainEnabled
            prefs[Keys.ALERT_FAST_DRAIN_PCT_HR] = next.fastDrainThresholdPctPerHour.coerceIn(5, 50)
            prefs[Keys.ALERT_HIGH_APP_ENABLED] = next.highAppUsageEnabled
            prefs[Keys.ALERT_HIGH_APP_PCT] = next.highAppUsageThresholdPct.coerceIn(5, 60)
            prefs[Keys.ALERT_QUIET_ENABLED] = next.quietHoursEnabled
            prefs[Keys.ALERT_QUIET_START_HR] = next.quietStartHour.coerceIn(0, 23)
            prefs[Keys.ALERT_QUIET_END_HR] = next.quietEndHour.coerceIn(0, 23)
        }
    }

    suspend fun saveAlertCooldownState(state: AlertCooldownState) {
        context.userPrefsDataStore.edit { prefs ->
            state.lastTriggeredByTypeMs[AlertType.LOW_BATTERY]?.let { prefs[Keys.COOLDOWN_LOW_MS] = it }
            state.lastTriggeredByTypeMs[AlertType.CHARGE_TARGET]?.let { prefs[Keys.COOLDOWN_CHARGE_MS] = it }
            state.lastTriggeredByTypeMs[AlertType.HIGH_TEMPERATURE]?.let { prefs[Keys.COOLDOWN_TEMP_MS] = it }
            state.lastTriggeredByTypeMs[AlertType.FAST_DRAIN]?.let { prefs[Keys.COOLDOWN_FAST_DRAIN_MS] = it }
            state.lastTriggeredByTypeMs[AlertType.HIGH_APP_USAGE]?.let { prefs[Keys.COOLDOWN_HIGH_APP_MS] = it }
            prefs[Keys.COOLDOWN_CHARGE_ARMED] = state.chargeTargetArmed
            if (state.lastHighAppAlertDateKey != null) {
                prefs[Keys.COOLDOWN_APP_DATE] = state.lastHighAppAlertDateKey
            } else {
                prefs.remove(Keys.COOLDOWN_APP_DATE)
            }
            prefs[Keys.COOLDOWN_APP_PACKAGES] = state.alertedAppPackagesToday
        }
    }

    suspend fun resetTrackingMetadataOnClearData() {
        context.userPrefsDataStore.edit { prefs ->
            prefs.remove(Keys.LAST_USAGE_SYNC_MS)
            prefs.remove(Keys.COOLDOWN_LOW_MS)
            prefs.remove(Keys.COOLDOWN_CHARGE_MS)
            prefs.remove(Keys.COOLDOWN_TEMP_MS)
            prefs.remove(Keys.COOLDOWN_FAST_DRAIN_MS)
            prefs.remove(Keys.COOLDOWN_HIGH_APP_MS)
            prefs.remove(Keys.COOLDOWN_CHARGE_ARMED)
            prefs.remove(Keys.COOLDOWN_APP_DATE)
            prefs.remove(Keys.COOLDOWN_APP_PACKAGES)
        }
    }

    companion object {
        const val DEFAULT_SAMPLING_SECONDS = 60
    }
}
