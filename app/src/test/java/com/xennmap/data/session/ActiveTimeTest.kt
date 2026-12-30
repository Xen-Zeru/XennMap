package com.xennmap.data.session

import com.xennmap.data.local.entity.SessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActiveTimeTest {
    private val active = SessionEntity(trackId = 7, recordingPhase = "ACTIVE", activeSince = 1_000)

    @Test fun `pausing banks the active stretch`() {
        val t = ActiveTime.transition(active, active.copy(recordingPhase = "PAUSED"), 61_000)
        assertEquals(7L, t.bankTrackId)
        assertEquals(60_000L, t.bankMillis)
        assertEquals(0L, t.next.activeSince)
    }

    @Test fun `resuming starts a new stretch without banking`() {
        val paused = active.copy(recordingPhase = "PAUSED", activeSince = 0)
        val t = ActiveTime.transition(paused, paused.copy(recordingPhase = "ACTIVE"), 90_000)
        assertNull(t.bankTrackId)
        assertEquals(90_000L, t.next.activeSince)
    }

    @Test fun `stopping banks the final stretch`() {
        val t = ActiveTime.transition(active, active.copy(trackId = null, recordingPhase = "IDLE"), 11_000)
        assertEquals(7L, t.bankTrackId)
        assertEquals(10_000L, t.bankMillis)
    }

    @Test fun `unrelated updates keep the running stretch`() {
        val t = ActiveTime.transition(active, active.copy(segment = 3), 50_000)
        assertNull(t.bankTrackId)
        assertEquals(1_000L, t.next.activeSince)
    }

    @Test fun `clock going backwards never banks negative time`() {
        val t = ActiveTime.transition(active, active.copy(recordingPhase = "INTERRUPTED"), 500)
        assertEquals(0L, t.bankMillis)
    }

    @Test fun `runtime elapsed excludes pauses`() {
        val running = RuntimeRecording(7, 0, isPaused = false, pointCount = 0, distanceMeters = 0.0, activeMillis = 120_000, activeSince = 1_000)
        assertEquals(180_000L, running.elapsedMillis(61_000))
        assertEquals(120_000L, running.copy(isPaused = true).elapsedMillis(61_000))
    }
}
