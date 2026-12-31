package com.xennmap.ui

import com.xennmap.ui.components.CalendarGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CalendarGridTest {
    @Test
    fun december2026StartsOnTuesday() {
        val cells = CalendarGrid.cells(YearMonth.of(2026, 12))
        assertNull(cells[0]); assertNull(cells[1])
        assertEquals(LocalDate.of(2026, 12, 1), cells[2])
        assertEquals(0, cells.size % 7)
        assertEquals(31, cells.count { it != null })
    }

    @Test
    fun monthStartingSundayHasNoLeadingPadding() {
        val cells = CalendarGrid.cells(YearMonth.of(2026, 2)) // Feb 1 2026 is a Sunday
        assertEquals(LocalDate.of(2026, 2, 1), cells[0])
        assertEquals(28, cells.size) // exactly four weeks
    }

    @Test
    fun leapFebruaryHas29Days() {
        assertEquals(29, CalendarGrid.cells(YearMonth.of(2028, 2)).count { it != null })
    }

    @Test
    fun titleIsMonthAndYear() {
        assertEquals("December 2026", CalendarGrid.title(YearMonth.of(2026, 12)))
    }
}
