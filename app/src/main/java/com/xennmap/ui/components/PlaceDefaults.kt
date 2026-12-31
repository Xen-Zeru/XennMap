package com.xennmap.ui.components

import com.xennmap.domain.model.PlaceCategory
import com.xennmap.utils.FormatUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Automatic date/time naming and labels for saved places. */
object PlaceDefaults {
    /** "Fishing Spot · Dec 31, 1:15 PM": editable default name stamped with the save time. */
    fun defaultName(category: PlaceCategory, savedAt: Long): String =
        "${category.label} · " + SimpleDateFormat("MMM d, h:mm a", Locale.US).format(Date(savedAt))

    /** "Saved Dec 31, 2026 · 11:40 AM", plus the edit time when it was changed later. */
    fun savedLine(createdAt: Long, updatedAt: Long): String =
        "Saved ${FormatUtils.dateTime(createdAt)}" +
            if (updatedAt - createdAt > 60_000) " · Edited ${FormatUtils.dateTime(updatedAt)}" else ""
}
