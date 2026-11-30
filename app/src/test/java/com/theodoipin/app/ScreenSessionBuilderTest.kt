package com.theodoipin.app

import com.theodoipin.app.domain.model.RawUsageEvent
import com.theodoipin.app.domain.model.RawUsageEvent.EventKind
import com.theodoipin.app.domain.session.ScreenSessionBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ScreenSessionBuilderTest {

    @Test
    fun sessionCrossingMidnight_splitsAcrossTwoDates() {
        val zone = ZoneId.of("Asia/Ho_Chi_Minh")
        val start = ZonedDateTime.of(2026, 11, 30, 23, 50, 0, 0, zone).toInstant().toEpochMilli()
        val end = ZonedDateTime.of(2026, 12, 1, 0, 20, 0, 0, zone).toInstant().toEpochMilli()

        val events = listOf(
            RawUsageEvent("", EventKind.SCREEN_INTERACTIVE, start),
            RawUsageEvent("", EventKind.SCREEN_NON_INTERACTIVE, end)
        )

        val sessions = ScreenSessionBuilder.buildScreenSessions(
            events = events,
            windowStartMs = start - 60_000L,
            windowEndMs = end + 60_000L,
            zoneProvider = { zone }
        )

        assertEquals(2, sessions.size)
        assertEquals("2026-11-30", sessions[0].dateKey)
        assertEquals(10 * 60_000L, sessions[0].durationMs)
        assertEquals("2026-12-01", sessions[1].dateKey)
        assertEquals(20 * 60_000L, sessions[1].durationMs)
    }

    @Test
    fun rebootEvent_closesStaleOpenSessionWithoutSpanningShutdown() {
        val zone = ZoneId.of("UTC")
        val t0 = 1_700_000_000_000L
        val events = listOf(
            RawUsageEvent("", EventKind.SCREEN_INTERACTIVE, t0),
            RawUsageEvent("", EventKind.DEVICE_STARTUP, t0 + 300_000L),
            RawUsageEvent("", EventKind.SCREEN_INTERACTIVE, t0 + 360_000L),
            RawUsageEvent("", EventKind.SCREEN_NON_INTERACTIVE, t0 + 420_000L)
        )

        val sessions = ScreenSessionBuilder.buildScreenSessions(
            events = events,
            windowStartMs = t0 - 10_000L,
            windowEndMs = t0 + 500_000L,
            zoneProvider = { zone }
        )

        assertEquals(1, sessions.size)
        assertEquals(60_000L, sessions[0].durationMs)
    }

    @Test
    fun timezoneChange_and_unpairedAndBackwardClock_handledSafely() {
        val zoneBefore = ZoneId.of("Asia/Ho_Chi_Minh") // UTC+7
        val zoneAfter = ZoneId.of("Asia/Tokyo") // UTC+9
        val switchAt = ZonedDateTime.of(2026, 11, 30, 22, 30, 0, 0, zoneBefore).toInstant().toEpochMilli()
        val end = switchAt + 60 * 60_000L // 23:30 UTC+7 = 01:30 UTC+9 next day!

        val events = listOf(
            // Unpaired NON_INTERACTIVE before any INTERACTIVE -> ignored
            RawUsageEvent("", EventKind.SCREEN_NON_INTERACTIVE, switchAt - 120_000L),
            RawUsageEvent("", EventKind.SCREEN_INTERACTIVE, switchAt),
            // Clock jump backward -> safely ignored without negative interval
            RawUsageEvent("", EventKind.SCREEN_NON_INTERACTIVE, switchAt - 5_000L),
            RawUsageEvent("", EventKind.SCREEN_NON_INTERACTIVE, end)
        )

        val sessions = ScreenSessionBuilder.buildScreenSessions(
            events = events,
            windowStartMs = switchAt - 300_000L,
            windowEndMs = end + 60_000L,
            zoneProvider = { ts -> if (ts < switchAt + 10_000L) zoneBefore else zoneAfter }
        )

        assertTrue(sessions.all { it.durationMs > 0L })
        assertEquals(60 * 60_000L, sessions.sumOf { it.durationMs })
    }

    @Test
    fun unpairedTrailingInteractive_closesAtWindowEndOnlyWhenScreenIsOn() {
        val zone = ZoneId.of("UTC")
        val t0 = 1_700_000_000_000L
        val events = listOf(
            RawUsageEvent("", EventKind.SCREEN_INTERACTIVE, t0 + 60_000L)
        )

        val whenOn = ScreenSessionBuilder.buildScreenSessions(
            events = events,
            windowStartMs = t0,
            windowEndMs = t0 + 180_000L,
            isScreenOnAtEnd = true,
            zoneProvider = { zone }
        )
        assertEquals(1, whenOn.size)
        assertEquals(120_000L, whenOn[0].durationMs)

        val whenOff = ScreenSessionBuilder.buildScreenSessions(
            events = events,
            windowStartMs = t0,
            windowEndMs = t0 + 180_000L,
            isScreenOnAtEnd = false,
            zoneProvider = { zone }
        )
        assertTrue(whenOff.isEmpty())
    }
}
