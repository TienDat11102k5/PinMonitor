package com.theodoipin.app

import com.theodoipin.app.domain.model.GapReason
import com.theodoipin.app.domain.session.TrackingGapDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TrackingGapDetectorTest {

    @Test
    fun normalInterval_returnsNoGap() {
        val gap = TrackingGapDetector.detectGap(
            lastSampleTimestampMs = 1_000_000L,
            lastSampleElapsedRealtimeMs = 50_000L,
            currentTimestampMs = 1_060_000L,
            currentElapsedRealtimeMs = 110_000L,
            expectedMaxIntervalMs = 180_000L,
            isBootEvent = false
        )
        assertNull(gap)
    }

    @Test
    fun bootEventOrElapsedReset_marksRebootGap() {
        val gap = TrackingGapDetector.detectGap(
            lastSampleTimestampMs = 1_000_000L,
            lastSampleElapsedRealtimeMs = 500_000L,
            currentTimestampMs = 1_030_000L,
            currentElapsedRealtimeMs = 12_000L,
            expectedMaxIntervalMs = 180_000L,
            isBootEvent = false
        )
        assertNotNull(gap)
        assertEquals(GapReason.REBOOT, gap!!.reason)
    }

    @Test
    fun largeWallDeltaWithoutReboot_marksKilledOrStoppedGap() {
        val gap = TrackingGapDetector.detectGap(
            lastSampleTimestampMs = 1_000_000L,
            lastSampleElapsedRealtimeMs = 100_000L,
            currentTimestampMs = 1_500_000L,
            currentElapsedRealtimeMs = 600_000L,
            expectedMaxIntervalMs = 180_000L,
            isBootEvent = false
        )
        assertNotNull(gap)
        assertEquals(GapReason.KILLED_OR_STOPPED, gap!!.reason)
    }
}
