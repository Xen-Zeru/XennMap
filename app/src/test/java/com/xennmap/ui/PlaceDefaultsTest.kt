package com.xennmap.ui

import com.xennmap.domain.model.PlaceCategory
import com.xennmap.domain.model.SavedPlace
import com.xennmap.domain.model.TrackDestination
import com.xennmap.ui.components.PlaceDefaults
import com.xennmap.utils.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaceDefaultsTest {
    private val at = java.util.Calendar.getInstance().apply { set(2026, 11, 31, 11, 40, 0) }.timeInMillis

    @Test fun `default name is category plus save time`() {
        assertEquals("${PlaceCategory.DOCK.label} · Dec 31, 11:40 AM", PlaceDefaults.defaultName(PlaceCategory.DOCK, at))
    }

    @Test fun `date time format`() {
        assertEquals("Dec 31, 2026 · 11:40 AM", FormatUtils.dateTime(at))
        assertEquals("—", FormatUtils.dateTime(0))
    }

    @Test fun `saved line adds edit time only when edited later`() {
        assertEquals("Saved Dec 31, 2026 · 11:40 AM", PlaceDefaults.savedLine(at, at + 5_000))
        assertEquals("Saved Dec 31, 2026 · 11:40 AM · Edited Dec 31, 2026 · 1:40 PM", PlaceDefaults.savedLine(at, at + 2 * 3_600_000))
    }

    @Test fun `destination snapshot drops unsaved map point ids`() {
        val saved = SavedPlace(id = 7, name = "Reef", latitude = 11.2, longitude = 123.9, createdAt = 1, updatedAt = 1)
        assertEquals(TrackDestination(7, "Reef", 11.2, 123.9), TrackDestination.of(saved))
        assertNull(TrackDestination.of(saved.copy(id = -1)).placeId)
    }
}
