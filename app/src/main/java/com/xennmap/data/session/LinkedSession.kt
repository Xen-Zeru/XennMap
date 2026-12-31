package com.xennmap.data.session

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Navigate Records: while a recording is linked to guidance, every pause/resume/stop on
 * either feature acts on both, so the record always covers exactly the navigation.
 * Unlinked (guidance-only or free-trip) sessions keep fully independent commands.
 */
internal object LinkedSession {
    fun targets(command: SessionCommand, linked: Boolean): List<SessionCommand> {
        if (!linked) return listOf(command)
        return when (command) {
            SessionCommand.PAUSE_GUIDANCE, SessionCommand.PAUSE_RECORDING ->
                listOf(SessionCommand.PAUSE_GUIDANCE, SessionCommand.PAUSE_RECORDING)
            SessionCommand.RESUME_GUIDANCE, SessionCommand.RESUME_RECORDING ->
                listOf(SessionCommand.RESUME_GUIDANCE, SessionCommand.RESUME_RECORDING)
            // Finalize the record first, then clear guidance.
            SessionCommand.STOP_GUIDANCE, SessionCommand.STOP_RECORDING ->
                listOf(SessionCommand.STOP_RECORDING, SessionCommand.STOP_GUIDANCE)
        }
    }

    fun recordName(destination: String, at: Long): String = "To $destination · " + stamp(at)
    fun freeTripName(at: Long): String = "Trip " + stamp(at)
    private fun stamp(at: Long) = SimpleDateFormat("MMM d, h:mm a", Locale.US).format(Date(at))
}
