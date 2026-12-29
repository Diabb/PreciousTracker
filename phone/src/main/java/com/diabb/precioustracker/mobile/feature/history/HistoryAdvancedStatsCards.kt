package com.diabb.precioustracker.mobile.feature.history

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.MonthlyStatsPoint
import com.diabb.precioustracker.shared.domain.WearProfileStats
import com.diabb.precioustracker.shared.domain.WeekdayStatsPoint
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.DayOfWeek
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private const val DEFAULT_VISIBLE_MONTHS = 6
private const val SUCCESS_HIGHLIGHT_PERCENT = 80
private const val PERCENT_SCALE = 100f
private const val MINI_BAR_MAX_HEIGHT_DP = 40f
private const val MINI_BAR_MIN_HEIGHT_DP = 4f

@Composable
internal fun MonthlyComparisonCard(months: ImmutableList<MonthlyStatsPoint>, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val monthFormatter = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val visibleMonths = if (showAll || months.size <= DEFAULT_VISIBLE_MONTHS) months else months.take(DEFAULT_VISIBLE_MONTHS)

    PreciousCard(modifier = modifier) {
        Text(
            text = stringResource(R.string.history_monthly_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = LocalPreciousMobilePalette.current.onSurface,
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            visibleMonths.forEachIndexed { index, point ->
                val rawTitle = monthFormatter.format(point.yearMonth.atDay(1))
                val monthTitle = rawTitle.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
                MonthlyComparisonRow(monthTitle = monthTitle, point = point)
                if (index < visibleMonths.lastIndex) {
                    HorizontalDivider(color = LocalPreciousMobilePalette.current.hairline.copy(alpha = 0.25f))
                }
            }
        }
        if (months.size > DEFAULT_VISIBLE_MONTHS) {
            TextButton(
                onClick = { showAll = !showAll },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(
                    text = if (showAll) {
                        stringResource(R.string.history_monthly_show_less)
                    } else {
                        stringResource(R.string.history_monthly_show_more, months.size)
                    },
                    color = LocalPreciousMobilePalette.current.primary,
                )
            }
        }
    }
}

@Composable
private fun MonthlyComparisonRow(monthTitle: String, point: MonthlyStatsPoint) {
    val avgCompact = DurationFormat.formatCompact(point.averageActiveDayMillis)
    val avgText = stringResource(R.string.history_monthly_avg_suffix, avgCompact)
    val rateColor = when {
        point.evaluatedDays == 0 -> LocalPreciousMobilePalette.current.onSurfaceMuted
        point.successRatePercent >= SUCCESS_HIGHLIGHT_PERCENT -> LocalPreciousMobilePalette.current.success
        else -> LocalPreciousMobilePalette.current.primary
    }
    val rowA11y = stringResource(
        R.string.history_monthly_row_a11y,
        monthTitle,
        point.successRatePercent,
        point.goalMetDays,
        point.evaluatedDays,
        avgCompact,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = rowA11y },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = monthTitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = LocalPreciousMobilePalette.current.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val delta = point.deltaSuccessRateVsPrevious
                if (delta != null && delta != 0) {
                    val deltaColor = if (delta > 0) LocalPreciousMobilePalette.current.success else LocalPreciousMobilePalette.current.error
                    val prefix = if (delta > 0) "+" else ""
                    Text(
                        text = "$prefix$delta%",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = deltaColor,
                    )
                }
                Text(
                    text = "${point.successRatePercent}%",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = rateColor,
                )
            }
        }
        val fraction = (point.successRatePercent / PERCENT_SCALE).coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(LocalPreciousMobilePalette.current.track.copy(alpha = 0.35f)),
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(rateColor),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${point.goalMetDays}/${point.evaluatedDays}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
            )
            Text(
                text = avgText,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
            )
        }
    }
}

@Composable
internal fun WearProfileCard(profile: WearProfileStats, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val startText = profile.averageStartMinuteOfDay?.let {
        DurationFormat.formatLocalTime(it / MINUTES_PER_HOUR, it % MINUTES_PER_HOUR, is24Hour, locale)
    } ?: "-"
    val endText = profile.averageEndMinuteOfDay?.let {
        DurationFormat.formatLocalTime(it / MINUTES_PER_HOUR, it % MINUTES_PER_HOUR, is24Hour, locale)
    } ?: "-"
    val pausesPerDay = String.format(locale, "%.1f", profile.averagePausesPerDay)
    val avgPauseDuration = DurationFormat.formatCompact(profile.averageDailyPauseMillis)
    val pausesValue = stringResource(R.string.history_profile_pauses_value, pausesPerDay, avgPauseDuration)

    PreciousCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.history_profile_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = LocalPreciousMobilePalette.current.onSurface,
            )
            Text(
                text = stringResource(R.string.history_profile_analyzed_days, profile.analyzedDays),
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            profile.weekdayStats.forEach { dayPoint ->
                WeekdayProfileColumn(point = dayPoint, locale = locale, modifier = Modifier.weight(1f))
            }
        }
        HorizontalDivider(color = LocalPreciousMobilePalette.current.hairline.copy(alpha = 0.3f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ProfileMetric(stringResource(R.string.history_profile_avg_start), startText, Modifier.weight(1f))
            ProfileMetric(stringResource(R.string.history_profile_avg_end), endText, Modifier.weight(1f))
            ProfileMetric(stringResource(R.string.history_profile_avg_pauses), pausesValue, Modifier.weight(1.2f))
        }
    }
}

@Composable
private fun WeekdayProfileColumn(point: WeekdayStatsPoint, locale: Locale, modifier: Modifier = Modifier) {
    val shortDay = point.dayOfWeek.getDisplayName(TextStyle.NARROW, locale).uppercase(locale)
    val fullDay = point.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
    val barColor = when {
        point.evaluatedDays == 0 -> LocalPreciousMobilePalette.current.track.copy(alpha = 0.35f)
        point.successRatePercent >= SUCCESS_HIGHLIGHT_PERCENT -> LocalPreciousMobilePalette.current.success
        point.successRatePercent > 0 -> LocalPreciousMobilePalette.current.primary
        else -> LocalPreciousMobilePalette.current.error.copy(alpha = 0.72f)
    }
    val barHeightDp = if (point.evaluatedDays > 0) {
        ((point.successRatePercent / PERCENT_SCALE) * MINI_BAR_MAX_HEIGHT_DP).coerceIn(MINI_BAR_MIN_HEIGHT_DP, MINI_BAR_MAX_HEIGHT_DP)
    } else {
        MINI_BAR_MIN_HEIGHT_DP
    }
    val dayA11y = stringResource(R.string.history_profile_day_a11y, fullDay, point.successRatePercent)
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = dayA11y },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = if (point.evaluatedDays > 0) "${point.successRatePercent}%" else "-",
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = if (point.evaluatedDays > 0) {
                LocalPreciousMobilePalette.current.onSurfaceMuted
            } else {
                LocalPreciousMobilePalette.current.onSurfaceMuted.copy(alpha = 0.5f)
            },
            maxLines = 1,
        )
        Box(
            modifier = Modifier.height(MINI_BAR_MAX_HEIGHT_DP.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .height(barHeightDp.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor),
            )
        }
        Text(
            text = shortDay,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = LocalPreciousMobilePalette.current.onSurface,
        )
    }
}

@Composable
private fun ProfileMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LocalPreciousMobilePalette.current.onSurfaceMuted,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = LocalPreciousMobilePalette.current.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Preview
@Composable
private fun MonthlyComparisonCardPreview() {
    PreciousMobileTheme {
        MonthlyComparisonCard(
            months = persistentListOf(
                MonthlyStatsPoint(YearMonth.of(2026, 12), 20, 19, 17, 89, 290L * 3_600_000L, 15L * 3_600_000L, 6),
                MonthlyStatsPoint(YearMonth.of(2026, 11), 30, 30, 25, 83, 440L * 3_600_000L, 14L * 3_600_000L + 40 * 60_000L, -2),
            ),
        )
    }
}

@Preview
@Composable
private fun WearProfileCardPreview() {
    PreciousMobileTheme {
        WearProfileCard(
            profile = WearProfileStats(
                weekdayStats = DayOfWeek.entries.mapIndexed { idx, day ->
                    val rate = if (idx < 5) 88 else 70
                    WeekdayStatsPoint(day, 10, rate / 10, rate, 15L * 3_600_000L)
                },
                averageStartMinuteOfDay = 7 * 60 + 20,
                averageEndMinuteOfDay = 22 * 60 + 35,
                averageDailyPauseMillis = 75 * 60_000L,
                averagePausesPerDay = 1.4,
                analyzedDays = 42,
            ),
        )
    }
}
