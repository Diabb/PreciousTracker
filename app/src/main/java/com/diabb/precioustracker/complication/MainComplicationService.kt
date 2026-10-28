package com.diabb.precioustracker.complication

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationText
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.CountUpTimeReference
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.data.TimeDifferenceComplicationText
import androidx.wear.watchface.complications.data.TimeDifferenceStyle
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.diabb.precioustracker.R
import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.presentation.MainActivity
import com.diabb.precioustracker.domain.DurationFormatter
import com.diabb.precioustracker.domain.time.TimeProvider
import com.diabb.precioustracker.domain.usecase.GetActiveWearDayProgressUseCase
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import javax.inject.Inject

/**
 * Service gérant la complication sur le cadran de la montre.
 * Affiche le temps de port de la journée de port (WearDay) et la progression vers l'objectif.
 */
@AndroidEntryPoint
class MainComplicationService : SuspendingComplicationDataSourceService() {

    @Inject
    lateinit var getActiveWearDayProgressUseCase: GetActiveWearDayProgressUseCase

    @Inject
    lateinit var repository: TrackingRepository

    @Inject
    lateinit var timeProvider: TimeProvider

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val text = PlainComplicationText.Builder("12h").build()
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text, text).build()
            ComplicationType.RANGED_VALUE -> createRangedValueData(PREVIEW_PROGRESS, text, "${(PREVIEW_PROGRESS * 100).toInt()}% reach")
            else -> null
        }
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        return runCatching {
            val now = timeProvider.now()
            val wearDay = getActiveWearDayProgressUseCase.invokeOnce()
            val activeSession = repository.getActiveSession()
            
            val isTracking = activeSession?.status == SessionStatus.TRACKING
            val effectiveWear = wearDay?.effectiveWearMillis ?: 0L
            val progress = wearDay?.progress ?: 0f
            
            val complicationText = if (isTracking) {
                val referenceInstant = now.minusMillis(effectiveWear)
                TimeDifferenceComplicationText.Builder(
                    TimeDifferenceStyle.STOPWATCH,
                    CountUpTimeReference(referenceInstant),
                ).build()
            } else {
                val text = DurationFormatter.formatHoursMinutes(effectiveWear)
                PlainComplicationText.Builder(text).build()
            }

            val contentDescription = PlainComplicationText.Builder(
                "${DurationFormatter.formatMinutesOnly(effectiveWear)} tracked",
            ).build()

            val tapAction = PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

            when (request.complicationType) {
                ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                    text = complicationText,
                    contentDescription = contentDescription,
                )
                    .setTapAction(tapAction)
                    .build()
                
                ComplicationType.RANGED_VALUE -> createRangedValueData(
                    value = progress,
                    text = complicationText,
                    contentDescription = contentDescription.getTextAt(resources, now).toString(),
                    tapAction = tapAction,
                )
                else -> null
            }
        }.getOrElse { exception ->
            Timber.e(exception, "Error handling Complication request")
            getPreviewData(request.complicationType)
        }
    }

    private fun createRangedValueData(
        value: Float,
        text: ComplicationText,
        contentDescription: String,
        tapAction: PendingIntent? = null,
    ) =
        RangedValueComplicationData.Builder(
            value = value,
            min = 0f,
            max = 1f,
            contentDescription = PlainComplicationText.Builder(contentDescription).build(),
        )
        .setText(text)
        .apply { tapAction?.let { setTapAction(it) } }
        .setMonochromaticImage(
            MonochromaticImage.Builder(
                Icon.createWithResource(this, R.drawable.ic_precious),
            ).build(),
        )
        .build()

    companion object {
        private const val PREVIEW_PROGRESS = 0.8f
    }
}
