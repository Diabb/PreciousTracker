package com.diabb.precioustracker.surfaces.complication

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.diabb.precioustracker.MainActivity
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.domain.DurationFormat
import com.diabb.precioustracker.core.domain.TrackingController
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class PreciousComplicationService : SuspendingComplicationDataSourceService() {
    @Inject
    lateinit var controller: TrackingController

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        buildComplication(
            type = type,
            text = "8h42",
            value = 8.7f,
            max = 15f,
            tapAction = null,
        )

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val progress = controller.currentProgressSnapshot()
        val formatted = DurationFormat.formatCompact(progress.wornMillis)
        val hours = (progress.wornMillis / MILLIS_PER_HOUR_FLOAT).coerceIn(0f, progress.goalHours.toFloat())
        return buildComplication(
            type = request.complicationType,
            text = formatted,
            value = hours,
            max = progress.goalHours.toFloat(),
            tapAction = launchAppPendingIntent(),
        )
    }

    private fun buildComplication(
        type: ComplicationType,
        text: String,
        value: Float,
        max: Float,
        tapAction: PendingIntent?,
    ): ComplicationData? {
        val description = PlainComplicationText.Builder(getString(R.string.complication_a11y, text)).build()
        val label = PlainComplicationText.Builder(text).build()
        val icon = MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_precious)).build()

        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(label, description)
                .setMonochromaticImage(icon)
                .setTapAction(tapAction)
                .build()

            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                value = value,
                min = 0f,
                max = max.coerceAtLeast(1f),
                contentDescription = description,
            )
                .setText(label)
                .setMonochromaticImage(icon)
                .setTapAction(tapAction)
                .build()

            else -> null
        }
    }

    private fun launchAppPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private const val MILLIS_PER_HOUR_FLOAT = 3_600_000f
    }
}
