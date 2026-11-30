package com.theodoipin.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.theodoipin.app.R
import com.theodoipin.app.TheoDoiPinApplication
import com.theodoipin.app.alert.AlertCheckCoordinator
import com.theodoipin.app.data.local.prefs.UserPreferencesRepository
import com.theodoipin.app.data.repository.AppUsageDrainRepository
import com.theodoipin.app.data.repository.BatteryTrackingRepository
import com.theodoipin.app.data.system.BatteryReader
import com.theodoipin.app.domain.model.BatteryReading
import com.theodoipin.app.domain.model.ChargeSource
import com.theodoipin.app.domain.model.TrackingMode
import com.theodoipin.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Lightweight specialUse Foreground Service for Accurate Tracking mode.
 *
 * Design guarantees:
 * - No WakeLock and no exact AlarmManager alarms.
 * - Stays registered for dynamic broadcasts (screen on/off, plug/unplug, battery changed).
 * - Periodic sampling coroutine runs ONLY when screen is interactive AND device is not plugged in;
 *   when screen turns off or charger is plugged in, sampling stops immediately.
 * - Buffers periodic samples in memory and writes to Room in batches.
 * - Updates notification only when visible battery level or state changes.
 */
class PinMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bufferMutex = Mutex()
    private val sampleBuffer = mutableListOf<BatteryReading>()

    private lateinit var batteryReader: BatteryReader
    private lateinit var repository: BatteryTrackingRepository
    private lateinit var prefsRepository: UserPreferencesRepository
    private lateinit var alertCheckCoordinator: AlertCheckCoordinator
    private lateinit var appUsageDrainRepository: AppUsageDrainRepository
    private lateinit var notificationManager: NotificationManager

    @Volatile
    private var isScreenOn: Boolean = false

    @Volatile
    private var isPlugged: Boolean = false

    @Volatile
    private var samplingIntervalSeconds: Int = UserPreferencesRepository.DEFAULT_SAMPLING_SECONDS

    private var samplingJob: Job? = null
    private var lastBufferFlushTimeMs: Long = 0L
    private var receiverRegistered: Boolean = false

    private var lastNotifLevel: Int? = null
    private var lastNotifPlugged: Boolean? = null
    private var lastNotifSampling: Boolean? = null
    private var lastNotifSource: ChargeSource? = null

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> handleScreenChanged(screenOn = true)
                Intent.ACTION_SCREEN_OFF -> handleScreenChanged(screenOn = false)
                Intent.ACTION_POWER_CONNECTED -> handleBatteryEvent(batteryChangedIntent = null, isBoundary = true)
                Intent.ACTION_POWER_DISCONNECTED -> handleBatteryEvent(batteryChangedIntent = null, isBoundary = true)
                Intent.ACTION_BATTERY_CHANGED -> handleBatteryEvent(batteryChangedIntent = intent, isBoundary = false)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val container = (application as TheoDoiPinApplication).appContainer
        batteryReader = container.batteryReader
        repository = container.batteryTrackingRepository
        prefsRepository = container.userPreferencesRepository
        alertCheckCoordinator = container.alertCheckCoordinator
        appUsageDrainRepository = container.appUsageDrainRepository
        notificationManager = getSystemService(NotificationManager::class.java)

        ensureNotificationChannel(this, notificationManager)
        isRunning = true

        isScreenOn = batteryReader.isScreenInteractive()
        val initialReading = batteryReader.readCurrent(isScreenOnOverride = isScreenOn)
        isPlugged = initialReading?.isPlugged ?: false

        registerDynamicReceivers()
        observeSettings()

        serviceScope.launch {
            if (initialReading != null) {
                repository.checkAndRecordGap(
                    currentTimestampMs = initialReading.timestampMs,
                    currentElapsedRealtimeMs = initialReading.elapsedRealtimeMs,
                    expectedMaxIntervalMs = (samplingIntervalSeconds * 3_000L).coerceAtLeast(3 * 60_000L),
                    isBootEvent = false
                )
                repository.recordBoundaryReading(initialReading)
                updateNotificationIfNeeded(initialReading)
            }
            reconcileSampler()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_MONITORING -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_FLUSH_NOW -> {
                startForegroundCompat(buildNotification(null))
                serviceScope.launch {
                    flushBuffer()
                }
                return START_STICKY
            }
            else -> {
                val current = batteryReader.readCurrent(isScreenOnOverride = isScreenOn)
                startForegroundCompat(buildNotification(current))
                return START_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isRunning = false
        samplingJob?.cancel()
        samplingJob = null
        unregisterDynamicReceivers()

        serviceScope.launch {
            withContext(NonCancellable) {
                flushBuffer()
                batteryReader.readCurrent(isScreenOnOverride = batteryReader.isScreenInteractive())?.let {
                    repository.recordBoundaryReading(it)
                }
            }
            serviceScope.cancel()
        }
        super.onDestroy()
    }

    private fun observeSettings() {
        serviceScope.launch {
            prefsRepository.samplingIntervalSecondsFlow.collect { interval ->
                if (samplingIntervalSeconds != interval) {
                    samplingIntervalSeconds = interval
                    if (samplingJob?.isActive == true) {
                        restartSampler()
                    }
                }
            }
        }
        serviceScope.launch {
            prefsRepository.trackingModeFlow.collect { mode ->
                if (mode != TrackingMode.ACCURATE) {
                    stopSelf()
                }
            }
        }
    }

    private fun registerDynamicReceivers() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            stateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
    }

    private fun unregisterDynamicReceivers() {
        if (!receiverRegistered) return
        try {
            unregisterReceiver(stateReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver was already unregistered.
        }
        receiverRegistered = false
    }

    private fun handleScreenChanged(screenOn: Boolean) {
        isScreenOn = screenOn
        serviceScope.launch {
            val reading = batteryReader.readCurrent(isScreenOnOverride = screenOn)
            if (reading != null) {
                isPlugged = reading.isPlugged
                flushBuffer()
                repository.recordBoundaryReading(reading)
                updateNotificationIfNeeded(reading)
            }
            reconcileSampler()
        }
    }

    private fun handleBatteryEvent(batteryChangedIntent: Intent?, isBoundary: Boolean) {
        val currentScreen = batteryReader.isScreenInteractive()
        isScreenOn = currentScreen
        val reading = batteryReader.readCurrent(
            batteryChangedIntent = batteryChangedIntent,
            isScreenOnOverride = currentScreen
        ) ?: return

        val plugChanged = isPlugged != reading.isPlugged
        isPlugged = reading.isPlugged

        serviceScope.launch {
            if (isBoundary || plugChanged) {
                flushBuffer()
                repository.recordBoundaryReading(reading)
                reconcileSampler()
            } else {
                appendSampleOrFlush(reading)
            }
            alertCheckCoordinator.evaluate(
                latestReading = reading,
                includeAppUsage = false
            )
            updateNotificationIfNeeded(reading)
        }
    }

    private fun reconcileSampler() {
        val shouldSample = isScreenOn && !isPlugged
        if (shouldSample) {
            if (samplingJob?.isActive != true) {
                startSampler()
            }
        } else {
            samplingJob?.cancel()
            samplingJob = null
        }
    }

    private fun restartSampler() {
        samplingJob?.cancel()
        samplingJob = null
        reconcileSampler()
    }

    private fun startSampler() {
        samplingJob = serviceScope.launch {
            while (isActive && isScreenOn && !isPlugged) {
                delay(samplingIntervalSeconds * 1_000L)
                if (!isActive || !isScreenOn || isPlugged) break
                val reading = batteryReader.readCurrent(isScreenOnOverride = true)
                if (reading != null) {
                    isPlugged = reading.isPlugged
                    if (reading.isPlugged) {
                        flushBuffer()
                        repository.recordBoundaryReading(reading)
                        updateNotificationIfNeeded(reading)
                        break
                    } else {
                        appendSampleOrFlush(reading)
                        updateNotificationIfNeeded(reading)
                    }
                }
            }
        }
    }

    private suspend fun appendSampleOrFlush(reading: BatteryReading) {
        val toFlush: List<BatteryReading>? = bufferMutex.withLock {
            sampleBuffer.add(reading)
            val now = reading.timestampMs
            if (lastBufferFlushTimeMs == 0L) lastBufferFlushTimeMs = now
            val ageExceeded = (now - lastBufferFlushTimeMs) >= MAX_BUFFER_AGE_MS
            if (sampleBuffer.size >= BATCH_SIZE || ageExceeded) {
                val copy = sampleBuffer.toList()
                sampleBuffer.clear()
                lastBufferFlushTimeMs = now
                copy
            } else {
                null
            }
        }
        if (toFlush != null) {
            repository.recordBatchSamples(toFlush)
            appUsageDrainRepository.syncUsageEvents(nowMs = reading.timestampMs)
            alertCheckCoordinator.evaluate(
                latestReading = reading,
                includeAppUsage = true,
                nowMs = reading.timestampMs
            )
        }
    }

    private suspend fun flushBuffer() {
        val toFlush: List<BatteryReading> = bufferMutex.withLock {
            if (sampleBuffer.isEmpty()) return
            val copy = sampleBuffer.toList()
            sampleBuffer.clear()
            lastBufferFlushTimeMs = System.currentTimeMillis()
            copy
        }
        repository.recordBatchSamples(toFlush)
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotificationIfNeeded(reading: BatteryReading) {
        val samplingActive = isScreenOn && !reading.isPlugged
        val level = reading.levelPercent
        val plugged = reading.isPlugged
        val source = reading.chargeSource

        if (level == lastNotifLevel &&
            plugged == lastNotifPlugged &&
            samplingActive == lastNotifSampling &&
            source == lastNotifSource
        ) {
            return
        }

        lastNotifLevel = level
        lastNotifPlugged = plugged
        lastNotifSampling = samplingActive
        lastNotifSource = source

        notificationManager.notify(NOTIFICATION_ID, buildNotification(reading))
    }

    private fun buildNotification(reading: BatteryReading?): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val text = when {
            reading == null || reading.levelPercent == null ->
                getString(R.string.notif_monitor_waiting)
            reading.isPlugged -> {
                val sourceLabel = when (reading.chargeSource) {
                    ChargeSource.AC -> getString(R.string.charge_source_ac)
                    ChargeSource.USB -> getString(R.string.charge_source_usb)
                    ChargeSource.WIRELESS -> getString(R.string.charge_source_wireless)
                    ChargeSource.UNKNOWN -> getString(R.string.charge_source_unknown)
                }
                getString(R.string.notif_monitor_charging, reading.levelPercent, sourceLabel)
            }
            isScreenOn ->
                getString(R.string.notif_monitor_sampling_on, reading.levelPercent)
            else ->
                getString(R.string.notif_monitor_idle, reading.levelPercent)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_overview)
            .setContentTitle(getString(R.string.notif_monitor_title))
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "pin_monitor_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START_MONITORING = "com.theodoipin.app.action.START_MONITORING"
        const val ACTION_STOP_MONITORING = "com.theodoipin.app.action.STOP_MONITORING"
        const val ACTION_FLUSH_NOW = "com.theodoipin.app.action.FLUSH_NOW"

        private const val BATCH_SIZE = 5
        private const val MAX_BUFFER_AGE_MS = 5 * 60_000L

        @Volatile
        var isRunning: Boolean = false
            private set

        fun ensureNotificationChannel(context: Context, manager: NotificationManager) {
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_monitor_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_monitor_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }
    }
}
