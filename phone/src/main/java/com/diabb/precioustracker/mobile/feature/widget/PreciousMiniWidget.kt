package com.diabb.precioustracker.mobile.feature.widget

import android.content.Context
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
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.diabb.precioustracker.mobile.MainActivity
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileColors
import com.diabb.precioustracker.mobile.core.designsystem.renderMobileOneRingBitmap
import com.diabb.precioustracker.shared.domain.DurationFormat

private const val MINI_RING_SIZE_PX = 240

class PreciousMiniWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadWidgetUiState(context)
        val ringBitmap = renderMobileOneRingBitmap(
            context = context,
            sizePx = MINI_RING_SIZE_PX,
            progress = state.progress,
            status = state.status,
            isGoalReached = state.isGoalReached,
            isOvertime24h = state.isOvertime24h,
        )
        provideContent {
            MiniWidgetContent(context = context, state = state, ringBitmap = ringBitmap)
        }
    }
}

class PreciousMiniWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PreciousMiniWidget()
}

@Composable
private fun MiniWidgetContent(context: Context, state: WidgetUiState, ringBitmap: android.graphics.Bitmap) {
    val (_, accent, _) = resolveWidgetStatusColors(context, state)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(ColorProvider(PreciousMobileColors.Surface))
            .clickable(actionStartActivity<MainActivity>())
            .padding(6.dp),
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
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            Text(
                text = "${state.percent}%",
                style = TextStyle(
                    color = ColorProvider(accent),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
        }
    }
}
