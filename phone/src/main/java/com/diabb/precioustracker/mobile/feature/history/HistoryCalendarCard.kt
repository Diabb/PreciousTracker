package com.diabb.precioustracker.mobile.feature.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotDaySummary
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields

private const val DAYS_PER_WEEK = 7
private const val CALENDAR_EMPTY_CELL_ALPHA = 0.45f

@Composable
internal fun HistoryCalendarCard(
    displayedMonth: YearMonth,
    today: LocalDate,
    selectedDate: LocalDate,
    dateFormatter: DateTimeFormatter,
    summaryByDate: Map<LocalDate, SnapshotDaySummary>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val monthTitle = remember(displayedMonth, locale) {
        val raw = DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(displayedMonth.atDay(1))
        raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }
    val canGoNext = displayedMonth.isBefore(YearMonth.from(today))
    val firstDay = displayedMonth.atDay(1)
    val firstDayOfWeek = remember(locale) { WeekFields.of(locale).firstDayOfWeek }
    val orderedDays = remember(firstDayOfWeek) { List(DAYS_PER_WEEK) { idx -> firstDayOfWeek.plus(idx.toLong()) } }
    val leadingEmpty = (firstDay.dayOfWeek.value - firstDayOfWeek.value + DAYS_PER_WEEK) % DAYS_PER_WEEK
    val daysInMonth = displayedMonth.lengthOfMonth()
    val totalSlots = leadingEmpty + daysInMonth
    val weeks = (totalSlots + DAYS_PER_WEEK - 1) / DAYS_PER_WEEK

    PreciousCard {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = onPrevMonth, modifier = Modifier.size(48.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = stringResource(R.string.history_calendar_prev),
                    tint = LocalPreciousMobilePalette.current.primary,
                    modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = 180f },
                )
            }
            Text(text = monthTitle, style = MaterialTheme.typography.titleMedium, color = LocalPreciousMobilePalette.current.onSurface)
            IconButton(onClick = onNextMonth, enabled = canGoNext, modifier = Modifier.size(48.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = stringResource(R.string.history_calendar_next),
                    tint = if (canGoNext) LocalPreciousMobilePalette.current.primary else LocalPreciousMobilePalette.current.onSurfaceMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            orderedDays.forEach { dayOfWeek ->
                Text(
                    text = dayOfWeek.getDisplayName(TextStyle.NARROW, locale).uppercase(locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (week in 0 until weeks) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (col in 0 until DAYS_PER_WEEK) {
                        val dayIndex = week * DAYS_PER_WEEK + col - leadingEmpty + 1
                        if (dayIndex in 1..daysInMonth) {
                            val date = displayedMonth.atDay(dayIndex)
                            CalendarDayCell(
                                date = date,
                                summary = summaryByDate[date],
                                dateFormatter = dateFormatter,
                                isToday = date == today,
                                isSelected = date == selectedDate,
                                isFuture = date.isAfter(today),
                                onClick = { onSelectDate(date) },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Box(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = LocalPreciousMobilePalette.current.hairline.copy(alpha = 0.35f))
        CalendarSelectedFooter(
            date = selectedDate,
            summary = summaryByDate[selectedDate],
            dateFormatter = dateFormatter,
            onOpen = { onOpenDay(selectedDate) },
        )
    }
}

@Composable
private fun CalendarSelectedFooter(date: LocalDate, summary: SnapshotDaySummary?, dateFormatter: DateTimeFormatter, onOpen: () -> Unit) {
    val label = if (summary != null) {
        val count = summary.sessions.size
        val sessionsLabel = pluralStringResource(R.plurals.sessions_count, count, count)
        "${dateFormatter.format(date)} · ${DurationFormat.formatCompact(summary.totalMillis)} · $sessionsLabel"
    } else {
        "${dateFormatter.format(date)} · ${DurationFormat.formatCompact(0L)}"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = LocalPreciousMobilePalette.current.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = stringResource(R.string.history_day_detail_title),
            tint = LocalPreciousMobilePalette.current.primary,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    summary: SnapshotDaySummary?,
    dateFormatter: DateTimeFormatter,
    isToday: Boolean,
    isSelected: Boolean,
    isFuture: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasWear = summary != null && summary.totalMillis > 0L
    val formattedDate = remember(date, dateFormatter) { dateFormatter.format(date) }
    val dayDescription = when {
        summary?.goalReached == true -> stringResource(
            R.string.history_calendar_day_goal_reached,
            formattedDate,
            DurationFormat.formatCompact(summary.totalMillis),
        )
        hasWear -> stringResource(
            R.string.history_calendar_day_worn,
            formattedDate,
            DurationFormat.formatCompact(summary.totalMillis),
        )
        else -> stringResource(R.string.history_calendar_day_empty, formattedDate)
    }
    val (bgColor, textColor) = when {
        summary?.goalReached == true -> LocalPreciousMobilePalette.current.successContainer to LocalPreciousMobilePalette.current.success
        isToday -> LocalPreciousMobilePalette.current.primaryContainer to LocalPreciousMobilePalette.current.primary
        hasWear -> LocalPreciousMobilePalette.current.errorContainer to LocalPreciousMobilePalette.current.error
        else -> LocalPreciousMobilePalette.current.surfaceHighest.copy(alpha = CALENDAR_EMPTY_CELL_ALPHA) to LocalPreciousMobilePalette.current.onSurfaceMuted
    }
    val borderStroke = when {
        isSelected -> BorderStroke(1.5.dp, LocalPreciousMobilePalette.current.onSurface)
        isToday -> BorderStroke(1.dp, LocalPreciousMobilePalette.current.primary)
        else -> null
    }
    Surface(
        onClick = onClick,
        enabled = !isFuture,
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = borderStroke,
        modifier = modifier
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = dayDescription
                selected = isSelected
            },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                color = if (isFuture) LocalPreciousMobilePalette.current.onSurfaceMuted.copy(alpha = 0.35f) else textColor,
                modifier = Modifier.clearAndSetSemantics {},
            )
            if (hasWear) {
                Text(
                    text = DurationFormat.formatCompact(summary.totalMillis),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp, fontFeatureSettings = "tnum"),
                    color = textColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}
