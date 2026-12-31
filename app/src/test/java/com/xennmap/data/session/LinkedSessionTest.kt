package com.xennmap.data.session

import com.xennmap.data.session.SessionCommand.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkedSessionTest {
    @Test fun `unlinked commands stay independent`() {
        for (command in SessionCommand.entries) assertEquals(listOf(command), LinkedSession.targets(command, linked = false))
    }

    @Test fun `linked pause and resume act on both features`() {
        assertEquals(listOf(PAUSE_GUIDANCE, PAUSE_RECORDING), LinkedSession.targets(PAUSE_GUIDANCE, true))
        assertEquals(listOf(PAUSE_GUIDANCE, PAUSE_RECORDING), LinkedSession.targets(PAUSE_RECORDING, true))
        assertEquals(listOf(RESUME_GUIDANCE, RESUME_RECORDING), LinkedSession.targets(RESUME_GUIDANCE, true))
        assertEquals(listOf(RESUME_GUIDANCE, RESUME_RECORDING), LinkedSession.targets(RESUME_RECORDING, true))
    }

    @Test fun `linked stop saves the record before clearing guidance`() {
        assertEquals(listOf(STOP_RECORDING, STOP_GUIDANCE), LinkedSession.targets(STOP_GUIDANCE, true))
        assertEquals(listOf(STOP_RECORDING, STOP_GUIDANCE), LinkedSession.targets(STOP_RECORDING, true))
    }

    @Test fun `record names carry the destination and time`() {
        val at = java.util.Calendar.getInstance().apply { set(2026, 11, 31, 11, 40) }.timeInMillis
        assertEquals("To Home Dock · Dec 31, 11:40 AM", LinkedSession.recordName("Home Dock", at))
        assertTrue(LinkedSession.freeTripName(at).startsWith("Trip Dec 31"))
    }
}
