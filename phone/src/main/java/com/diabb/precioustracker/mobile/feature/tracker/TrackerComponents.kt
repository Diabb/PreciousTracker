package com.diabb.precioustracker.mobile.feature.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.MobileGoalForgedEffectOverlay
import com.diabb.precioustracker.mobile.core.designsystem.MobileOneRingIndicator
import com.diabb.precioustracker.mobile.core.designsystem.PreciousCard
import com.diabb.precioustracker.mobile.core.designsystem.PreciousTonalTile
import com.diabb.precioustracker.mobile.core.designsystem.defaultCardBorder
import com.diabb.precioustracker.mobile.core.designsystem.mobilePauseBreathing
import com.diabb.precioustracker.mobile.core.designsystem.rememberMobilePauseBreathingPhase
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

@Composable
internal fun OfflinePhoneFallbackCard(onContinueClick: () -> Unit) {
    val palette = LocalPreciousMobilePalette.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.surfaceHigh,
        border = defaultCardBorder(palette),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.tracker_offline_fallback_hint),
                style = MaterialTheme.typography.bodySmall,
                color = palette.onSurfaceMuted,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onContinueClick) {
                Text(stringResource(R.string.action_continue_on_phone))
            }
        }
    }
}

@Composable
internal fun WatchReturnBannerCard(enabled: Boolean, onTransferClick: () -> Unit) {
    val palette = LocalPreciousMobilePalette.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.primaryContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.tracker_watch_return_hint),
                style = MaterialTheme.typography.bodySmall,
                color = palette.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onTransferClick, enabled = enabled) {
                Text(stringResource(R.string.action_transfer_back))
            }
        }
    }
}

@Composable
internal fun TrackerHeroSection(state: TrackerUiState, is24Hour: Boolean, now: Instant, zone: ZoneId, goalForgedTrigger: Int, reducedMotion: Boolean) {
    val (accent, pillBg) = when {
        state.isOvertime24h -> LocalPreciousMobilePalette.current.error to LocalPreciousMobilePalette.current.errorContainer
        state.isGoalReached -> LocalPreciousMobilePalette.current.success to LocalPreciousMobilePalette.current.successContainer
        state.status == SnapshotWearStatus.WEARING -> LocalPreciousMobilePalette.current.primary to LocalPreciousMobilePalette.current.primaryContainer
        else -> LocalPreciousMobilePalette.current.onSurfaceMuted to LocalPreciousMobilePalette.current.surfaceHigh
    }
    val statusText = when (state.status) {
        SnapshotWearStatus.IDLE -> stringResource(R.string.tracker_status_idle)
        SnapshotWearStatus.WEARING -> stringResource(R.string.tracker_status_wearing)
        SnapshotWearStatus.PAUSED -> stringResource(R.string.tracker_status_paused)
    }

    val goalMillis = state.goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
    val rawPercent = ((state.wornMillis.toFloat() / goalMillis) * 100f).roundToInt()
    val percent = if (!state.isGoalReached) {
        rawPercent.coerceIn(0, MAX_INCOMPLETE_PERCENT)
    } else {
        rawPercent.coerceAtLeast(0)
    }
    val remainingMillis = (goalMillis - state.wornMillis).coerceAtLeast(0L)
    val pausePhase = rememberMobilePauseBreathingPhase(
        isPaused = state.status == SnapshotWearStatus.PAUSED,
        reducedMotion = reducedMotion,
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(modifier = Modifier.size(276.dp), contentAlignment = Alignment.Center) {
            MobileOneRingIndicator(
                progress = state.progress,
                status = state.status,
                isGoalReached = state.isGoalReached,
                isOvertime24h = state.isOvertime24h,
                modifier = Modifier.fillMaxSize(),
                ringModifier = Modifier.mobilePauseBreathing(pausePhase),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        modifier = Modifier
                            .background(pillBg, RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                    Text(
                        text = DurationFormat.formatCompact(state.wornMillis),
                        style = MaterialTheme.typography.displayMedium,
                        color = LocalPreciousMobilePalette.current.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.tracker_goal_label, state.goalHours),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                    )
                    val progressLine = if (state.isGoalReached) {
                        stringResource(R.string.tracker_progress_done, percent)
                    } else {
                        stringResource(R.string.tracker_progress_remaining, percent, DurationFormat.formatCompact(remainingMillis))
                    }
                    Text(
                        text = progressLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.isGoalReached) LocalPreciousMobilePalette.current.success else LocalPreciousMobilePalette.current.primary,
                    )
                }
            }
            MobileGoalForgedEffectOverlay(
                triggerKey = goalForgedTrigger,
                reducedMotion = reducedMotion,
            )
        }
        TrackerStatusFootnote(state = state, is24Hour = is24Hour, now = now, zone = zone)
    }
}

@Composable
private fun TrackerStatusFootnote(state: TrackerUiState, is24Hour: Boolean, now: Instant, zone: ZoneId) {
    when {
        state.isOvertime24h -> Surface(shape = RoundedCornerShape(999.dp), color = LocalPreciousMobilePalette.current.errorContainer) {
            Text(
                text = stringResource(R.string.tracker_overtime_warning),
                style = MaterialTheme.typography.labelMedium,
                color = LocalPreciousMobilePalette.current.error,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
        state.isGoalReached -> Surface(shape = RoundedCornerShape(999.dp), color = LocalPreciousMobilePalette.current.successContainer) {
            Text(
                text = stringResource(R.string.tracker_goal_reached),
                style = MaterialTheme.typography.labelMedium,
                color = LocalPreciousMobilePalette.current.success,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
        state.estimatedGoalEndEpochMs != null && state.status == SnapshotWearStatus.WEARING -> {
            val estimate = DurationFormat.formatEstimatedEnd(
                estimatedGoalEnd = Instant.ofEpochMilli(state.estimatedGoalEndEpochMs),
                now = now,
                zoneId = zone,
                is24Hour = is24Hour,
            )
            val label = if (estimate.isNextDay) {
                stringResource(R.string.tracker_estimated_end_tomorrow, estimate.formattedTime)
            } else {
                stringResource(R.string.tracker_estimated_end, estimate.formattedTime)
            }
            Surface(shape = RoundedCornerShape(999.dp), color = LocalPreciousMobilePalette.current.surfaceHigh) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalPreciousMobilePalette.current.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
        state.hasSnapshot && !state.isGoalReached && state.status != SnapshotWearStatus.WEARING -> {
            val goalMillis = state.goalHours.coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
            val remainingMillis = (goalMillis - state.wornMillis).coerceAtLeast(0L)
            if (remainingMillis > 0L) {
                val estimate = DurationFormat.formatEstimatedEnd(
                    estimatedGoalEnd = now.plusMillis(remainingMillis),
                    now = now,
                    zoneId = zone,
                    is24Hour = is24Hour,
                )
                val label = if (estimate.isNextDay) {
                    stringResource(R.string.tracker_theoretical_end_tomorrow, estimate.formattedTime)
                } else {
                    stringResource(R.string.tracker_theoretical_end, estimate.formattedTime)
                }
                Surface(shape = RoundedCornerShape(999.dp), color = LocalPreciousMobilePalette.current.surfaceHigh) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalPreciousMobilePalette.current.primary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun TrackerControlsRow(
    state: TrackerUiState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = state.isConnected && !state.isCommandInFlight
    val shape = RoundedCornerShape(999.dp)
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        when (state.status) {
            SnapshotWearStatus.IDLE -> {
                Button(onClick = onStart, enabled = enabled, shape = shape, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_start), style = MaterialTheme.typography.titleSmall)
                }
            }
            SnapshotWearStatus.WEARING -> {
                Button(onClick = onPause, enabled = enabled, shape = shape, modifier = Modifier.weight(1f).heightIn(min = 54.dp)) {
                    Icon(painterResource(R.drawable.ic_pause), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_pause), style = MaterialTheme.typography.titleSmall)
                }
                FinishButton(enabled = enabled, shape = shape, onClick = onFinish, modifier = Modifier.weight(1f).heightIn(min = 54.dp))
            }
            SnapshotWearStatus.PAUSED -> {
                Button(onClick = onResume, enabled = enabled, shape = shape, modifier = Modifier.weight(1f).heightIn(min = 54.dp)) {
                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_resume), style = MaterialTheme.typography.titleSmall)
                }
                FinishButton(enabled = enabled, shape = shape, onClick = onFinish, modifier = Modifier.weight(1f).heightIn(min = 54.dp))
            }
        }
    }
}

@Composable
private fun FinishButton(enabled: Boolean, shape: RoundedCornerShape, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = LocalPreciousMobilePalette.current.surfaceHighest,
            contentColor = LocalPreciousMobilePalette.current.onSurface,
            disabledContainerColor = LocalPreciousMobilePalette.current.surfaceHigh.copy(alpha = 0.45f),
            disabledContentColor = LocalPreciousMobilePalette.current.onSurfaceMuted.copy(alpha = 0.45f),
        ),
    ) {
        Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.action_finish), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
internal fun RetroactiveResumeBar(enabled: Boolean, onSelectMinutes: (Int) -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalPreciousMobilePalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.surface,
        border = defaultCardBorder(palette),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.tracker_retro_resume_label),
                style = MaterialTheme.typography.labelMedium,
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15 to "-15m", 30 to "-30m", 60 to "-1h").forEach { (minutes, chipLabel) ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = LocalPreciousMobilePalette.current.primaryContainer,
                        onClick = { onSelectMinutes(minutes) },
                        enabled = enabled,
                        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = chipLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = LocalPreciousMobilePalette.current.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TrackerKpiGrid(state: TrackerUiState, is24Hour: Boolean, now: Instant, zone: ZoneId, onOpenMedical: () -> Unit) {
    val maxPauseMillis = (FULL_DAY_HOURS - state.goalHours).coerceAtLeast(1) * DomainConstants.MILLIS_PER_HOUR
    val pauseRatio = if (state.hasSnapshot) (state.remainingPauseMillis.toFloat() / maxPauseMillis).coerceIn(0f, 1f) else 0f
    val pauseCriticalMs = 45L * 60_000L
    val pauseWarnMs = 120L * 60_000L
    val pauseColor = when {
        !state.hasSnapshot -> LocalPreciousMobilePalette.current.onSurfaceMuted
        state.remainingPauseMillis < pauseCriticalMs -> LocalPreciousMobilePalette.current.error
        state.remainingPauseMillis < pauseWarnMs -> LocalPreciousMobilePalette.current.primary
        else -> LocalPreciousMobilePalette.current.success
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PreciousTonalTile(modifier = Modifier.weight(1f).fillMaxHeight()) {
                val nowZoned = java.time.Instant.ofEpochMilli(state.nowEpochMs).atZone(state.zoneId)
                val nextMidnightMs = nowZoned.toLocalDate().plusDays(1).atStartOfDay(nowZoned.zone).toInstant().toEpochMilli()
                val untilMidnightMs = (nextMidnightMs - state.nowEpochMs).coerceAtLeast(0L)
                KpiTileHeader(
                    iconRes = R.drawable.ic_clock,
                    tint = LocalPreciousMobilePalette.current.onSurfaceMuted,
                    label = stringResource(R.string.tracker_until_midnight_label),
                )
                Text(
                    text = if (state.hasSnapshot) DurationFormat.formatCompact(untilMidnightMs) else "-",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (state.hasSnapshot) LocalPreciousMobilePalette.current.onSurface else LocalPreciousMobilePalette.current.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PreciousTonalTile(modifier = Modifier.weight(1f).fillMaxHeight()) {
                KpiTileHeader(iconRes = R.drawable.ic_pause, tint = pauseColor, label = stringResource(R.string.tracker_pause_budget_label))
                Text(
                    text = if (state.hasSnapshot) DurationFormat.formatCompact(state.remainingPauseMillis) else "-",
                    style = MaterialTheme.typography.titleLarge,
                    color = when {
                        !state.hasSnapshot -> LocalPreciousMobilePalette.current.onSurfaceMuted
                        state.remainingPauseMillis == 0L -> LocalPreciousMobilePalette.current.error
                        else -> LocalPreciousMobilePalette.current.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(modifier = Modifier.fillMaxWidth().height(4.dp).background(LocalPreciousMobilePalette.current.track, RoundedCornerShape(2.dp))) {
                    if (state.hasSnapshot && pauseRatio > 0f) {
                        Box(modifier = Modifier.fillMaxWidth(pauseRatio).height(4.dp).background(pauseColor, RoundedCornerShape(2.dp)))
                    }
                }
                val showPauseDeadline = state.hasSnapshot && !state.isGoalReached && state.remainingPauseMillis > 0L
                if (showPauseDeadline && state.status != SnapshotWearStatus.WEARING) {
                    val deadline = now.plusMillis(state.remainingPauseMillis)
                    Text(
                        text = DurationFormat.formatTimeOfDay(deadline, zone, is24Hour),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalPreciousMobilePalette.current.primary,
                        maxLines = 1,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PreciousTonalTile(modifier = Modifier.weight(1f).fillMaxHeight()) {
                KpiTileHeader(
                    iconRes = R.drawable.ic_flame,
                    tint = LocalPreciousMobilePalette.current.primary,
                    label = stringResource(R.string.tracker_streak_label),
                )
                Text(
                    text = pluralStringResource(R.plurals.days_count, state.streakDays, state.streakDays),
                    style = MaterialTheme.typography.titleLarge,
                    color = LocalPreciousMobilePalette.current.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PreciousTonalTile(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button, onClick = onOpenMedical),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_science),
                        contentDescription = null,
                        tint = LocalPreciousMobilePalette.current.success,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(R.string.tracker_next_test_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalPreciousMobilePalette.current.onSurfaceMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = LocalPreciousMobilePalette.current.onSurfaceMuted,
                        modifier = Modifier.size(15.dp),
                    )
                }
                val nextLabel = when (val days = state.daysUntilNextTest) {
                    null -> stringResource(R.string.tracker_next_test_none)
                    0L -> stringResource(R.string.medical_countdown_due)
                    else -> if (days < 0L) {
                        stringResource(R.string.medical_countdown_overdue, -days)
                    } else {
                        stringResource(R.string.medical_countdown_remaining, days)
                    }
                }
                Text(
                    text = nextLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (state.daysUntilNextTest == null) {
                        LocalPreciousMobilePalette.current.onSurfaceMuted
                    } else {
                        LocalPreciousMobilePalette.current.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun KpiTileHeader(iconRes: Int, tint: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(painterResource(iconRes), contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = LocalPreciousMobilePalette.current.onSurfaceMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun TrackerCatchUpCard(combinedMillis: Long, targetMillis: Long, remainingMillis: Long) {
    PreciousCard(containerColor = LocalPreciousMobilePalette.current.surfaceHigh) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                painterResource(R.drawable.ic_clock),
                contentDescription = null,
                tint = LocalPreciousMobilePalette.current.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                stringResource(R.string.tracker_catchup_title),
                style = MaterialTheme.typography.labelLarge,
                color = LocalPreciousMobilePalette.current.primary,
            )
        }
        Text(
            text = stringResource(
                R.string.tracker_catchup_body,
                DurationFormat.formatClock(combinedMillis),
                DurationFormat.formatClock(targetMillis),
                DurationFormat.formatClock(remainingMillis),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalPreciousMobilePalette.current.onSurface,
        )
    }
}
