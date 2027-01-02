package com.diabb.precioustracker.mobile.feature.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.HistoryWindowStats
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private const val SUCCESS_HIGHLIGHT_PERCENT = 80

@Composable
internal fun HistoryStatsGrid(stats: HistoryWindowStats, goalHours: Int, dateFormatter: DateTimeFormatter) {
    val rateColor = if (stats.successRatePercent >= SUCCESS_HIGHLIGHT_PERCENT) {
        LocalPreciousMobilePalette.current.success
    } else {
        LocalPreciousMobilePalette.current.primary
    }
    val deltaColor = when {
        stats.evaluatedDays == 0 -> LocalPreciousMobilePalette.current.onSurfaceMuted
        stats.averageDeltaMillis >= 0L -> LocalPreciousMobilePalette.current.success
        else -> LocalPreciousMobilePalette.current.error
    }
    val deltaValue = if (stats.evaluatedDays == 0) {
        "-"
    } else {
        val prefix = if (stats.averageDeltaMillis >= 0L) "+" else "-"
        "$prefix${DurationFormat.formatCompact(abs(stats.averageDeltaMillis))}"
    }
    val bestDaySub = stats.bestDayEpochDay?.let { dateFormatter.format(LocalDate.ofEpochDay(it)) } ?: "-"

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(
                label = stringResource(R.string.tracker_streak_label),
                value = pluralStringResource(R.plurals.days_count, stats.streakDays, stats.streakDays),
                valueColor = LocalPreciousMobilePalette.current.onSurface,
                subtitle = stringResource(R.string.history_best_streak, stats.bestStreakDays),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            StatCard(
                label = stringResource(R.string.history_success_rate_label),
                value = "${stats.successRatePercent}%",
                valueColor = rateColor,
                subtitle = "${stats.goalMetDays}/${stats.evaluatedDays}",
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(
                label = stringResource(R.string.history_avg_active_label),
                value = DurationFormat.formatCompact(stats.averageActiveDayMillis),
                valueColor = LocalPreciousMobilePalette.current.onSurface,
                subtitle = stringResource(R.string.history_avg_active_sub, stats.evaluatedDays, stats.totalDays),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            StatCard(
                label = stringResource(R.string.history_avg_delta_label),
                value = deltaValue,
                valueColor = deltaColor,
                subtitle = stringResource(R.string.history_avg_delta_sub, goalHours),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCard(
                label = stringResource(R.string.history_best_day_label),
                value = if (stats.bestDayMillis > 0L) DurationFormat.formatCompact(stats.bestDayMillis) else "-",
                valueColor = LocalPreciousMobilePalette.current.primary,
                subtitle = bestDaySub,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            StatCard(
                label = stringResource(R.string.history_all_time_label),
                value = DurationFormat.formatCompact(stats.allTimeTotalMillis),
                valueColor = LocalPreciousMobilePalette.current.onSurface,
                subtitle = pluralStringResource(R.plurals.history_tracked_days, stats.allTimeDaysCount, stats.allTimeDaysCount),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
internal fun StatCard(label: String, value: String, valueColor: Color, subtitle: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = LocalPreciousMobilePalette.current.surface,
        border = BorderStroke(1.dp, LocalPreciousMobilePalette.current.hairline),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = valueColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
