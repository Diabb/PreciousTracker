package com.diabb.precioustracker.mobile.feature.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.shared.domain.BucketLevel
import com.diabb.precioustracker.shared.domain.DurationBucket
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.HistoryTelemetryAnalytics
import com.diabb.precioustracker.shared.domain.HistoryTelemetryStats
import com.diabb.precioustracker.shared.domain.SessionLogEntry
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val HEATMAP_COLS = 18
private const val HEATMAP_MISS = 1
private const val HEATMAP_NEAR = 2
private const val HEATMAP_GOAL = 3
private const val HEATMAP_TODAY = 4
private const val PROB_HIGH = 85
private const val PROB_MID = 50
private const val MIN_SIGNIFICANT_R_SQUARED = 0.25
private const val MIN_BAR_FRACTION = 0.06f

private val MonoHeaderStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 10.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.8.sp,
    fontFeatureSettings = "tnum",
)

private val MonoLabelStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 10.sp,
    fontWeight = FontWeight.Normal,
    fontFeatureSettings = "tnum",
)

private val MonoValueStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 12.5.sp,
    fontWeight = FontWeight.SemiBold,
    fontFeatureSettings = "tnum",
)

@Composable
internal fun GeekPanelContainer(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val palette = LocalPreciousMobilePalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = palette.surface,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun GeekHeaderRow(title: String, tag: String) {
    val palette = LocalPreciousMobilePalette.current
    val locale = LocalConfiguration.current.locales[0]
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title.uppercase(locale), style = MonoHeaderStyle, color = palette.onSurfaceMuted)
        Text(text = tag.uppercase(locale), style = MonoHeaderStyle, color = palette.onSurfaceMuted)
    }
}

@Composable
private fun GeekMetricCell(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    val palette = LocalPreciousMobilePalette.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, style = MonoLabelStyle, color = palette.onSurfaceMuted, maxLines = 1)
        Text(text = value, style = MonoValueStyle, color = valueColor, maxLines = 1)
    }
}

@Composable
internal fun StatisticalTelemetryCard(telemetry: HistoryTelemetryStats, locale: Locale, modifier: Modifier = Modifier) {
    val palette = LocalPreciousMobilePalette.current
    val stdStr = "±${DurationFormat.formatCompact(telemetry.stdDevMillis)}"
    val medianStr = DurationFormat.formatCompact(telemetry.medianMillis)
    val p90Str = DurationFormat.formatCompact(telemetry.p90Millis)
    val iqrStr = "${DurationFormat.formatCompact(telemetry.iqrLowMillis)}–${DurationFormat.formatCompact(telemetry.iqrHighMillis)}"
    val slopePrefix = if (telemetry.linearSlopeMinutesPerWeek >= 0.0) "+" else ""
    val slopeValue = String.format(locale, "%.1f", telemetry.linearSlopeMinutesPerWeek)
    val slopeStr = stringResource(R.string.history_geek_slope_value, slopePrefix, slopeValue)
    val r2Str = String.format(locale, "%.2f", telemetry.rSquared)
    val adh14Str = "${String.format(locale, "%.1f", telemetry.adherence14hPercent)}%"
    val ewmaStr = DurationFormat.formatCompact(telemetry.ewma7Millis)
    val ma14Str = DurationFormat.formatCompact(telemetry.ma14Millis)
    val ma30Str = DurationFormat.formatCompact(telemetry.ma30Millis)
    val maxPauseStr = DurationFormat.formatCompact(telemetry.maxPauseMillis)
    val overtimeStr = stringResource(R.string.history_geek_days_compact, telemetry.overtime16hDays)
    val slopeSignificant = telemetry.rSquared >= MIN_SIGNIFICANT_R_SQUARED
    val slopeColor = when {
        !slopeSignificant -> palette.onSurfaceMuted
        telemetry.linearSlopeMinutesPerWeek >= 0.0 -> palette.success
        else -> palette.error
    }
    val fitColor = if (slopeSignificant) palette.success else palette.onSurfaceMuted

    GeekPanelContainer(modifier = modifier) {
        GeekHeaderRow(
            title = stringResource(R.string.history_geek_telemetry_title),
            tag = stringResource(R.string.history_geek_dist_tag, telemetry.analyzedDays),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GeekMetricCell(stringResource(R.string.history_geek_std_dev), stdStr, palette.onSurface, Modifier.weight(1f))
            GeekMetricCell(stringResource(R.string.history_geek_median), medianStr, palette.onSurface, Modifier.weight(1f))
            GeekMetricCell(stringResource(R.string.history_geek_p90), p90Str, palette.onSurface, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GeekMetricCell(stringResource(R.string.history_geek_iqr), iqrStr, palette.onSurface, Modifier.weight(1f))
            GeekMetricCell(stringResource(R.string.history_geek_slope), slopeStr, slopeColor, Modifier.weight(1f))
            GeekMetricCell(stringResource(R.string.history_geek_adh14), adh14Str, palette.success, Modifier.weight(1f))
        }
        var showRolling by rememberSaveable { mutableStateOf(false) }
        TextButton(
            onClick = { showRolling = !showRolling },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(
                    if (showRolling) R.string.history_geek_show_less else R.string.history_geek_show_more,
                ),
                style = MaterialTheme.typography.labelMedium,
            )
        }
        AnimatedVisibility(visible = showRolling) {
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                HorizontalDivider(color = palette.hairline.copy(alpha = 0.5f))
                GeekHeaderRow(
                    title = stringResource(R.string.history_geek_rolling_title),
                    tag = stringResource(R.string.history_geek_90d_tag),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GeekMetricCell(stringResource(R.string.history_geek_ewma), ewmaStr, palette.onSurface, Modifier.weight(1f))
                    GeekMetricCell(stringResource(R.string.history_geek_ma14), ma14Str, palette.onSurface, Modifier.weight(1f))
                    GeekMetricCell(stringResource(R.string.history_geek_ma30), ma30Str, palette.onSurface, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GeekMetricCell(stringResource(R.string.history_geek_over16), overtimeStr, palette.onSurface, Modifier.weight(1f))
                    GeekMetricCell(stringResource(R.string.history_geek_max_pause), maxPauseStr, palette.onSurface, Modifier.weight(1f))
                    GeekMetricCell(stringResource(R.string.history_geek_fit), r2Str, fitColor, Modifier.weight(1f))
                }
            }
        }
        HorizontalDivider(color = palette.hairline.copy(alpha = 0.5f))
        GeekHeaderRow(title = stringResource(R.string.history_geek_heatmap_title), tag = "18x5")
        AdherenceHeatmapGrid(levels = telemetry.heatmap90d)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LegendDot(palette.track, stringResource(R.string.history_geek_legend_empty))
            LegendDot(palette.error.copy(alpha = 0.72f), stringResource(R.string.history_geek_legend_miss))
            LegendDot(palette.success.copy(alpha = 0.42f), stringResource(R.string.history_geek_legend_near))
            LegendDot(palette.success.copy(alpha = 0.90f), stringResource(R.string.history_geek_legend_goal))
            LegendDot(palette.primary, stringResource(R.string.history_geek_legend_today))
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    val palette = LocalPreciousMobilePalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(7.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(text = label, style = MonoLabelStyle.copy(fontSize = 10.sp), color = palette.onSurfaceMuted, maxLines = 1)
    }
}

@Composable
private fun AdherenceHeatmapGrid(levels: List<Int>) {
    val palette = LocalPreciousMobilePalette.current
    val goalCount = levels.count { it == HEATMAP_GOAL }
    val nearCount = levels.count { it == HEATMAP_NEAR }
    val missCount = levels.count { it == HEATMAP_MISS }
    val emptyCount = levels.count { it != HEATMAP_GOAL && it != HEATMAP_NEAR && it != HEATMAP_MISS && it != HEATMAP_TODAY }
    val heatmapA11y = stringResource(R.string.history_geek_heatmap_a11y, goalCount, nearCount, missCount, emptyCount)
    val rows = levels.chunked(HEATMAP_COLS)
    Column(
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = heatmapA11y },
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { level ->
                    val cellColor = when (level) {
                        HEATMAP_MISS -> palette.error.copy(alpha = 0.72f)
                        HEATMAP_NEAR -> palette.success.copy(alpha = 0.42f)
                        HEATMAP_GOAL -> palette.success.copy(alpha = 0.90f)
                        HEATMAP_TODAY -> palette.primary
                        else -> palette.track
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(3.dp))
                            .background(cellColor),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SessionLogCard(entries: List<SessionLogEntry>, dateFormatter: DateTimeFormatter, modifier: Modifier = Modifier) {
    val palette = LocalPreciousMobilePalette.current
    if (entries.isEmpty()) return
    GeekPanelContainer(modifier = modifier) {
        GeekHeaderRow(title = stringResource(R.string.history_geek_log_title), tag = "DELTA")
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            entries.forEach { entry ->
                val badgeText = when {
                    entry.isToday -> stringResource(R.string.history_geek_active_tag)
                    else -> HistoryTelemetryAnalytics.formatSignedMinutes(entry.deltaMillis)
                }
                val badgeColor = when {
                    entry.isToday -> palette.primary
                    entry.goalReached -> palette.success
                    else -> palette.error
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = dateFormatter.format(entry.date),
                        style = MonoLabelStyle.copy(fontSize = 11.sp),
                        color = palette.onSurfaceMuted,
                        modifier = Modifier.width(86.dp),
                        maxLines = 1,
                    )
                    Text(
                        text = DurationFormat.formatCompact(entry.totalMillis),
                        style = MonoValueStyle.copy(fontSize = 11.5.sp),
                        color = palette.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = badgeText,
                        style = MonoValueStyle.copy(fontSize = 11.sp),
                        color = badgeColor,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}

@Composable
internal fun WearProbability24hStrip(hourlyProbs: List<Int>, modifier: Modifier = Modifier) {
    val palette = LocalPreciousMobilePalette.current
    val highCount = hourlyProbs.count { it >= PROB_HIGH }
    val midCount = hourlyProbs.count { it in PROB_MID until PROB_HIGH }
    val probA11y = stringResource(R.string.history_geek_prob_a11y, highCount, midCount)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = probA11y },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            hourlyProbs.forEach { prob ->
                val barColor = when {
                    prob >= PROB_HIGH -> palette.success.copy(alpha = 0.90f)
                    prob >= PROB_MID -> palette.primary.copy(alpha = 0.85f)
                    else -> palette.track
                }
                val fraction = (prob / 100f).coerceIn(MIN_BAR_FRACTION, 1f)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(fraction)
                        .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                        .background(barColor),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("00h", "06h", "12h", "18h", "23h").forEach { tick ->
                Text(text = tick, style = MonoLabelStyle, color = palette.onSurfaceMuted)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendDot(palette.track, stringResource(R.string.history_geek_prob_low))
            LegendDot(palette.primary.copy(alpha = 0.85f), stringResource(R.string.history_geek_prob_mid))
            LegendDot(palette.success.copy(alpha = 0.90f), stringResource(R.string.history_geek_prob_high))
        }
    }
}

@Composable
internal fun ProfileTimingDispersionCard(telemetry: HistoryTelemetryStats, locale: Locale, modifier: Modifier = Modifier) {
    val palette = LocalPreciousMobilePalette.current
    val startStd = telemetry.startStdDevMinutes?.let { "±${it}m" } ?: "-"
    val endStd = telemetry.endStdDevMinutes?.let { "±${it}m" } ?: "-"
    val medianPause = DurationFormat.formatCompact(telemetry.medianPauseMillis)
    val entropyStr = String.format(locale, "%.2f", telemetry.scheduleEntropy)
    val nightStr = "${String.format(locale, "%.1f", telemetry.nocturnalSharePercent)}%"

    GeekPanelContainer(modifier = modifier) {
        GeekHeaderRow(
            title = stringResource(R.string.history_geek_profile_title),
            tag = stringResource(R.string.history_geek_days_compact, telemetry.analyzedDays),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GeekMetricCell(stringResource(R.string.history_geek_start_std), startStd, palette.onSurface, Modifier.weight(1f))
            GeekMetricCell(stringResource(R.string.history_geek_end_std), endStd, palette.onSurface, Modifier.weight(1f))
            GeekMetricCell(stringResource(R.string.history_geek_med_pause), medianPause, palette.onSurface, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GeekMetricCell(stringResource(R.string.history_geek_entropy), entropyStr, palette.onSurface, Modifier.weight(1f))
            GeekMetricCell(stringResource(R.string.history_geek_nocturnal), nightStr, palette.onSurface, Modifier.weight(1f))
            GeekMetricCell(
                stringResource(R.string.history_geek_over16),
                stringResource(R.string.history_geek_days_compact, telemetry.overtime16hDays),
                palette.onSurface,
                Modifier.weight(1f),
            )
        }
        HorizontalDivider(color = palette.hairline.copy(alpha = 0.5f))
        GeekHeaderRow(
            title = stringResource(R.string.history_geek_dist_title),
            tag = stringResource(R.string.history_geek_90d_tag),
        )
        DurationHistogramList(buckets = telemetry.durationBuckets)
    }
}

@Composable
private fun DurationHistogramList(buckets: List<DurationBucket>) {
    val palette = LocalPreciousMobilePalette.current
    val maxCount = buckets.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        buckets.forEach { bucket ->
            val fillColor = when (bucket.level) {
                BucketLevel.LOW -> palette.error
                BucketLevel.MID -> palette.primary
                BucketLevel.HIGH -> palette.success
            }
            val fraction = (bucket.count.toFloat() / maxCount).coerceIn(0f, 1f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = bucket.label,
                    style = MonoLabelStyle.copy(fontSize = 10.sp),
                    color = palette.onSurfaceMuted,
                    modifier = Modifier.width(42.dp),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(palette.surfaceHigh),
                ) {
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(fillColor),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.history_geek_days_compact, bucket.count),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum",
                        fontSize = 10.sp,
                    ),
                    color = palette.onSurface,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(28.dp),
                )
            }
        }
    }
}
