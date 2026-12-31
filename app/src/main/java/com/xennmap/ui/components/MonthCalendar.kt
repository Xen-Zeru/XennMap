package com.xennmap.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xennmap.ui.theme.XennThemeExtended
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Pure month-grid math, kept separate so it can be unit-tested. */
object CalendarGrid {
    /** Weeks start on Sunday. */
    val weekdayLabels = listOf("S", "M", "T", "W", "T", "F", "S")

    /**
     * The cells of [month] as full weeks: leading/trailing nulls pad the first and last week,
     * so the size is always a multiple of 7.
     */
    fun cells(month: YearMonth): List<LocalDate?> {
        val first = month.atDay(1)
        val lead = first.dayOfWeek.value % 7 // Sunday = 0 … Saturday = 6
        val days = (1..month.lengthOfMonth()).map { month.atDay(it) }
        val padded = List<LocalDate?>(lead) { null } + days
        val trail = (7 - padded.size % 7) % 7
        return padded + List(trail) { null }
    }

    fun title(month: YearMonth): String =
        month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US))
}

/** A plain month calendar: today highlighted, arrows to change month, "Today" to jump back. */
@Composable
fun MonthCalendar(
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(),
) {
    var shownMonth by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val month = YearMonth.parse(shownMonth)
    val onCurrentMonth = month == YearMonth.from(today)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { shownMonth = month.minusMonths(1).toString() }) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month")
                }
                Text(
                    CalendarGrid.title(month),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconButton(onClick = { shownMonth = month.plusMonths(1).toString() }) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month")
                }
            }
            Row(Modifier.fillMaxWidth()) {
                CalendarGrid.weekdayLabels.forEach { label ->
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = XennThemeExtended.colors.textSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            CalendarGrid.cells(month).chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    week.forEach { date -> DayCell(date, isToday = date == today, modifier = Modifier.weight(1f)) }
                }
            }
            if (!onCurrentMonth) {
                TextButton(
                    onClick = { shownMonth = YearMonth.from(today).toString() },
                    modifier = Modifier.align(Alignment.End),
                ) { Text("Today") }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate?, isToday: Boolean, modifier: Modifier) {
    Box(modifier.aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
        if (date == null) return@Box
        val label = date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US))
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .then(if (isToday) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                .semantics { contentDescription = if (isToday) "Today, $label" else label },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${date.dayOfMonth}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
