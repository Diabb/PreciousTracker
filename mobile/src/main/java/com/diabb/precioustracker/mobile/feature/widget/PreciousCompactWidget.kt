package com.diabb.precioustracker.mobile.feature.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.diabb.precioustracker.mobile.MainActivity
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.mobile.core.designsystem.renderMobileOneRingBitmap
import com.diabb.precioustracker.shared.domain.DurationFormat
import com.diabb.precioustracker.shared.domain.SnapshotWearStatus

private const val COMPACT_RING_SIZE_PX = 360

class PreciousCompactWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadWidgetUiState(context)
        val ringBitmap = renderMobileOneRingBitmap(
            context = context,
            sizePx = COMPACT_RING_SIZE_PX,
            progress = state.progress,
            status = state.status,
            isGoalReached = state.isGoalReached,
            isOvertime24h = state.isOvertime24h,
        )
        provideContent {
            CompactWidgetContent(context = context, state = state, ringBitmap = ringBitmap)
        }
    }
}

class PreciousCompactWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PreciousCompactWidget()
}

@Composable
private fun CompactWidgetContent(context: Context, state: WidgetUiState, ringBitmap: android.graphics.Bitmap) {
    val (statusLabel, accent, pillBg) = resolveWidgetStatusColors(context, state)
    val badgeText = if (state.estimatedEndTime != null && !state.isGoalReached) {
        "$statusLabel · ${state.estimatedEndTime}"
    } else {
        statusLabel
    }
    val actionIcon = if (state.status == SnapshotWearStatus.WEARING) R.drawable.ic_pause else R.drawable.ic_play

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(ColorProvider(PreciousMobileColors.Surface))
            .clickable(actionStartActivity<MainActivity>())
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = GlanceModifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = context.getString(R.string.app_name),
                    style = TextStyle(
                        color = ColorProvider(PreciousMobileColors.OnSurfaceMuted),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
                Box(
                    modifier = GlanceModifier
                        .size(48.dp)
                        .clickable(actionRunCallback<WidgetToggleAction>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = GlanceModifier
                            .size(28.dp)
                            .cornerRadius(14.dp)
                            .background(ColorProvider(PreciousMobileColors.SurfaceHigh)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            provider = ImageProvider(actionIcon),
                            contentDescription = statusLabel,
                            modifier = GlanceModifier.size(14.dp),
                        )
                    }
                }
            }
            Box(
                modifier = GlanceModifier.defaultWeight().fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(ringBitmap),
                    contentDescription = context.getString(R.string.widget_ring_cd, state.percent),
                    modifier = GlanceModifier.fillMaxSize(),
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = DurationFormat.formatClock(state.wornMillis),
                        style = TextStyle(
                            color = ColorProvider(PreciousMobileColors.OnSurface),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                    Text(
                        text = context.getString(R.string.tracker_goal_label, state.goalHours),
                        style = TextStyle(
                            color = ColorProvider(PreciousMobileColors.OnSurfaceMuted),
                            fontSize = 10.sp,
                        ),
                        maxLines = 1,
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(999.dp)
                            .background(ColorProvider(pillBg))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = badgeText,
                            style = TextStyle(
                                color = ColorProvider(accent),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

internal fun resolveWidgetStatusColors(context: Context, state: WidgetUiState): Triple<String, Color, Color> {
    val label = when (state.status) {
        SnapshotWearStatus.IDLE -> context.getString(R.string.tracker_status_idle)
        SnapshotWearStatus.WEARING -> context.getString(R.string.tracker_status_wearing)
        SnapshotWearStatus.PAUSED -> context.getString(R.string.tracker_status_paused)
    }
    return when {
        state.isOvertime24h -> Triple(label, PreciousMobileColors.Error, PreciousMobileColors.CrimsonContainer)
        state.isGoalReached -> Triple(label, PreciousMobileColors.Success, PreciousMobileColors.SageContainer)
        state.status == SnapshotWearStatus.WEARING -> Triple(label, PreciousMobileColors.Primary, PreciousMobileColors.AmberContainer)
        else -> Triple(label, PreciousMobileColors.OnSurfaceMuted, PreciousMobileColors.SurfaceHigh)
    }
}
