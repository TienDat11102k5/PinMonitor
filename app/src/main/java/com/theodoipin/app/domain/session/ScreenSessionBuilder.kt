package com.theodoipin.app.domain.session

import com.theodoipin.app.domain.model.AppUsageSession
import com.theodoipin.app.domain.model.RawUsageEvent
import com.theodoipin.app.domain.model.RawUsageEvent.EventKind
import com.theodoipin.app.domain.model.ScreenSession
import java.time.Instant
import java.time.ZoneId

/**
 * Pure Kotlin builders turning UsageEvents streams into clean [ScreenSession] and [AppUsageSession] lists.
 * Handles midnight crossings, device reboots, clock/timezone shifts, and unpaired events.
 */
object ScreenSessionBuilder {

    private const val MAX_SINGLE_SCREEN_SESSION_MS: Long = 16L * 60L * 60L * 1000L

    /**
     * Builds [ScreenSession] slices from [events] within `[windowStartMs, windowEndMs]`.
     * [zoneProvider] allows testing timezone changes across timestamps.
     */
    fun buildScreenSessions(
        events: List<RawUsageEvent>,
        windowStartMs: Long,
        windowEndMs: Long,
        wasScreenOnAtStart: Boolean = false,
        isScreenOnAtEnd: Boolean = false,
        zoneProvider: (Long) -> ZoneId = { ZoneId.systemDefault() }
    ): List<ScreenSession> {
        if (windowEndMs <= windowStartMs) return emptyList()

        val screenRelevant = events
            .filter {
                it.eventType == EventKind.SCREEN_INTERACTIVE ||
                    it.eventType == EventKind.SCREEN_NON_INTERACTIVE ||
                    it.eventType == EventKind.DEVICE_STARTUP ||
                    it.eventType == EventKind.DEVICE_SHUTDOWN
            }
            .sortedBy { it.timestampMs }

        val rawIntervals = mutableListOf<Pair<Long, Long>>()
        var openStartMs: Long? = if (wasScreenOnAtStart) windowStartMs else null
        var lastTimestamp = windowStartMs

        for (event in screenRelevant) {
            val ts = event.timestampMs
            // Protect against clock jumping backward
            if (ts < lastTimestamp) {
                openStartMs = null
                lastTimestamp = ts.coerceAtLeast(windowStartMs)
                continue
            }
            if (ts < windowStartMs || ts > windowEndMs) continue

            when (event.eventType) {
                EventKind.SCREEN_INTERACTIVE -> {
                    if (openStartMs == null) {
                        openStartMs = ts
                    }
                }
                EventKind.SCREEN_NON_INTERACTIVE,
                EventKind.DEVICE_SHUTDOWN -> {
                    val start = openStartMs
                    if (start != null && ts > start) {
                        appendBoundedInterval(rawIntervals, start, ts)
                    }
                    openStartMs = null
                }
                EventKind.DEVICE_STARTUP -> {
                    // Close any stale unpaired session prior to reboot; do not span across reboot.
                    openStartMs = null
                }
                else -> Unit
            }
            lastTimestamp = ts
        }

        val trailingStart = openStartMs
        if (trailingStart != null && isScreenOnAtEnd && windowEndMs > trailingStart) {
            appendBoundedInterval(rawIntervals, trailingStart, windowEndMs)
        }

        return rawIntervals.flatMap { (start, end) ->
            splitByMidnight(start, end, zoneProvider)
        }
    }

    /**
     * Splits an interval `[startMs, endMs]` across local midnight boundaries using [zoneProvider].
     */
    fun splitByMidnight(
        startMs: Long,
        endMs: Long,
        zoneProvider: (Long) -> ZoneId = { ZoneId.systemDefault() }
    ): List<ScreenSession> {
        if (endMs <= startMs) return emptyList()
        val result = mutableListOf<ScreenSession>()
        var cursor = startMs

        while (cursor < endMs) {
            val zone = zoneProvider(cursor)
            val currentDate = Instant.ofEpochMilli(cursor).atZone(zone).toLocalDate()
            val nextMidnightMs = currentDate.plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()
            // Guard against non-advancing midnight during DST / timezone shifts
            val sliceEnd = if (nextMidnightMs > cursor) minOf(endMs, nextMidnightMs) else endMs
            if (sliceEnd > cursor) {
                result.add(
                    ScreenSession(
                        dateKey = currentDate.toString(),
                        startTimeMs = cursor,
                        endTimeMs = sliceEnd
                    )
                )
            }
            cursor = sliceEnd
        }

        return result
    }

    /**
     * Builds foreground [AppUsageSession] entries from UsageEvents.
     */
    fun buildAppUsageSessions(
        events: List<RawUsageEvent>,
        windowStartMs: Long,
        windowEndMs: Long
    ): List<AppUsageSession> {
        if (windowEndMs <= windowStartMs) return emptyList()

        val sorted = events
            .filter {
                it.eventType == EventKind.ACTIVITY_RESUMED ||
                    it.eventType == EventKind.ACTIVITY_PAUSED ||
                    it.eventType == EventKind.ACTIVITY_STOPPED ||
                    it.eventType == EventKind.SCREEN_NON_INTERACTIVE ||
                    it.eventType == EventKind.DEVICE_SHUTDOWN ||
                    it.eventType == EventKind.DEVICE_STARTUP
            }
            .sortedBy { it.timestampMs }

        val sessions = mutableListOf<AppUsageSession>()
        val activeStarts = linkedMapOf<String, Long>()
        var lastTs = windowStartMs

        for (event in sorted) {
            val ts = event.timestampMs
            if (ts < lastTs) {
                activeStarts.clear()
                lastTs = ts.coerceAtLeast(windowStartMs)
                continue
            }
            if (ts < windowStartMs || ts > windowEndMs) continue

            when (event.eventType) {
                EventKind.ACTIVITY_RESUMED -> {
                    // Close any other currently resumed package if OEM missed its pause event.
                    val iterator = activeStarts.entries.iterator()
                    while (iterator.hasNext()) {
                        val (otherPkg, otherStart) = iterator.next()
                        if (otherPkg != event.packageName && ts > otherStart) {
                            sessions.add(AppUsageSession(packageName = otherPkg, startTimeMs = otherStart, endTimeMs = ts))
                            iterator.remove()
                        }
                    }
                    activeStarts.putIfAbsent(event.packageName, ts)
                }
                EventKind.ACTIVITY_PAUSED,
                EventKind.ACTIVITY_STOPPED -> {
                    val start = activeStarts.remove(event.packageName)
                    if (start != null && ts > start) {
                        sessions.add(AppUsageSession(packageName = event.packageName, startTimeMs = start, endTimeMs = ts))
                    }
                }
                EventKind.SCREEN_NON_INTERACTIVE,
                EventKind.DEVICE_SHUTDOWN -> {
                    activeStarts.forEach { (pkg, start) ->
                        if (ts > start) {
                            sessions.add(AppUsageSession(packageName = pkg, startTimeMs = start, endTimeMs = ts))
                        }
                    }
                    activeStarts.clear()
                }
                EventKind.DEVICE_STARTUP -> {
                    activeStarts.clear()
                }
                else -> Unit
            }
            lastTs = ts
        }

        return sessions
    }

    private fun appendBoundedInterval(
        target: MutableList<Pair<Long, Long>>,
        startMs: Long,
        endMs: Long
    ) {
        if (endMs <= startMs) return
        val cappedEnd = minOf(endMs, startMs + MAX_SINGLE_SCREEN_SESSION_MS)
        target.add(startMs to cappedEnd)
    }
}
