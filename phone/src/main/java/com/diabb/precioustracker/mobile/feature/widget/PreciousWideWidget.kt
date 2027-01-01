package com.diabb.precioustracker.mobile.feature.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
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
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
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

private const val WIDE_RING_SIZE_PX = 280

class PreciousWideWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadWidgetUiState(context)
        val ringBitmap = renderMobileOneRingBitmap(
            context = context,
            sizePx = WIDE_RING_SIZE_PX,
            progress = state.progress,
            status = state.status,
            isGoalReached = state.isGoalReached,
            isOvertime24h = state.isOvertime24h,
        )
        provideContent {
            WideWidgetContent(context = context, state = state, ringBitmap = ringBitmap)
        }
    }
}

class PreciousWideWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PreciousWideWidget()
}

@Composable
private fun WideWidgetContent(context: Context, state: WidgetUiState, ringBitmap: Bitmap) {
    val (statusLabel, accent, pillBg) = resolveWidgetStatusColors(context, state)
    val primaryActionLabel = when (state.status) {
        SnapshotWearStatus.IDLE -> context.getString(R.string.action_start)
        SnapshotWearStatus.WEARING -> context.getString(R.string.action_pause)
        SnapshotWearStatus.PAUSED -> context.getString(R.string.action_resume)
    }
    val subLine = if (state.isGoalReached) {
        context.getString(R.string.tracker_goal_reached)
    } else {
        context.getString(
            R.string.widget_wide_subtitle,
            state.goalHours,
            DurationFormat.formatCompact(state.remainingMillis),
        )
    }
    val metaText = buildString {
        if (state.streakDays > 0) {
            append(context.resources.getQuantityString(R.plurals.days_count, state.streakDays, state.streakDays))
        }
        val end = state.estimatedEndTime
        if (end != null && !state.isGoalReached) {
            if (isNotEmpty()) append(" · ")
            append(end)
        }
    }

    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(ColorProvider(PreciousMobileColors.Surface))
            .clickable(actionStartActivity<MainActivity>())
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = GlanceModifier.size(88.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(ringBitmap),
                contentDescription = context.getString(R.string.widget_ring_cd, state.percent),
                modifier = GlanceModifier.fillMaxSize(),
            )
            Text(
                text = "${state.percent}%",
                style = TextStyle(
                    color = ColorProvider(PreciousMobileColors.OnSurface),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
        Spacer(modifier = GlanceModifier.width(12.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = DurationFormat.formatClock(state.wornMillis),
                style = TextStyle(
                    color = ColorProvider(PreciousMobileColors.OnSurface),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            Text(
                text = subLine,
                style = TextStyle(
                    color = ColorProvider(PreciousMobileColors.OnSurfaceMuted),
                    fontSize = 11.sp,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(999.dp)
                        .background(ColorProvider(pillBg))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = statusLabel,
                        style = TextStyle(
                            color = ColorProvider(accent),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
                if (metaText.isNotEmpty()) {
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(999.dp)
                            .background(ColorProvider(PreciousMobileColors.SurfaceHigh))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = metaText,
                            style = TextStyle(
                                color = ColorProvider(PreciousMobileColors.OnSurfaceMuted),
                                fontSize = 10.sp,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(modifier = GlanceModifier.width(10.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = GlanceModifier
                    .height(48.dp)
                    .clickable(actionRunCallback<WidgetToggleAction>()),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(999.dp)
                        .background(ColorProvider(PreciousMobileColors.Primary))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = primaryActionLabel,
                        style = TextStyle(
                            color = ColorProvider(PreciousMobileColors.OnPrimary),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                }
            }
            if (state.status != SnapshotWearStatus.IDLE) {
                Box(
                    modifier = GlanceModifier
                        .height(48.dp)
                        .clickable(actionStartActivity<MainActivity>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(999.dp)
                            .background(ColorProvider(PreciousMobileColors.SurfaceHigh))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = context.getString(R.string.action_finish),
                            style = TextStyle(
                                color = ColorProvider(PreciousMobileColors.OnSurface),
                                fontSize = 11.sp,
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
