package com.theodoipin.app.data.system

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.theodoipin.app.domain.model.RawUsageEvent
import com.theodoipin.app.domain.model.RawUsageEvent.EventKind

/**
 * Reads screen-interactive and foreground app usage events via [UsageStatsManager.queryEvents]
 * after confirming [android.Manifest.permission.PACKAGE_USAGE_STATS] access.
 */
class UsageEventsReader(private val context: Context) {

    private val usageStatsManager: UsageStatsManager? =
        context.getSystemService(UsageStatsManager::class.java)

    private val appOpsManager: AppOpsManager? =
        context.getSystemService(AppOpsManager::class.java)

    fun hasUsageAccessPermission(): Boolean {
        val ops = appOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            ops.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun buildUsageAccessSettingsIntent(): Intent {
        return Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildFallbackUsageAccessIntent(): Intent {
        return Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun readEvents(startTimeMs: Long, endTimeMs: Long): List<RawUsageEvent> {
        if (!hasUsageAccessPermission()) return emptyList()
        if (endTimeMs <= startTimeMs) return emptyList()
        val manager = usageStatsManager ?: return emptyList()

        val events = try {
            manager.queryEvents(startTimeMs, endTimeMs)
        } catch (_: SecurityException) {
            return emptyList()
        } ?: return emptyList()

        val result = mutableListOf<RawUsageEvent>()
        val eventOut = UsageEvents.Event()
        while (events.hasNextEvent()) {
            if (!events.getNextEvent(eventOut)) break
            val kind = mapEventType(eventOut.eventType) ?: continue
            val pkg = eventOut.packageName ?: ""
            result.add(
                RawUsageEvent(
                    packageName = pkg,
                    eventType = kind,
                    timestampMs = eventOut.timeStamp
                )
            )
        }
        return result
    }

    private fun mapEventType(eventType: Int): EventKind? {
        return when (eventType) {
            UsageEvents.Event.SCREEN_INTERACTIVE -> EventKind.SCREEN_INTERACTIVE
            UsageEvents.Event.SCREEN_NON_INTERACTIVE -> EventKind.SCREEN_NON_INTERACTIVE
            UsageEvents.Event.DEVICE_STARTUP -> EventKind.DEVICE_STARTUP
            UsageEvents.Event.DEVICE_SHUTDOWN -> EventKind.DEVICE_SHUTDOWN
            else -> mapActivityLifecycleEvent(eventType)
        }
    }

    private fun mapActivityLifecycleEvent(eventType: Int): EventKind? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return when (eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> EventKind.ACTIVITY_RESUMED
                UsageEvents.Event.ACTIVITY_PAUSED -> EventKind.ACTIVITY_PAUSED
                UsageEvents.Event.ACTIVITY_STOPPED -> EventKind.ACTIVITY_STOPPED
                else -> null
            }
        }
        @Suppress("DEPRECATION")
        return when (eventType) {
            UsageEvents.Event.MOVE_TO_FOREGROUND -> EventKind.ACTIVITY_RESUMED
            UsageEvents.Event.MOVE_TO_BACKGROUND -> EventKind.ACTIVITY_PAUSED
            else -> null
        }
    }
}
