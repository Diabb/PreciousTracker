package com.example.precioustracker.complication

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
import com.example.precioustracker.R
import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.data.TrackingRepository
import com.example.precioustracker.domain.DurationFormatter
import com.example.precioustracker.domain.time.TimeProvider
import com.example.precioustracker.domain.usecase.GetActiveWearDayProgressUseCase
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

            when (request.complicationType) {
                ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                    text = complicationText,
                    contentDescription = contentDescription,
                ).build()
                
                ComplicationType.RANGED_VALUE -> createRangedValueData(
                    value = progress,
                    text = complicationText,
                    contentDescription = contentDescription.getTextAt(resources, now).toString(),
                )
                else -> null
            }
        }.getOrElse { exception ->
            Timber.e(exception, "Error handling Complication request")
            getPreviewData(request.complicationType)
        }
    }

    private fun createRangedValueData(value: Float, text: ComplicationText, contentDescription: String) =
        RangedValueComplicationData.Builder(
            value = value,
            min = 0f,
            max = 1f,
            contentDescription = PlainComplicationText.Builder(contentDescription).build(),
        )
        .setText(text)
        .setMonochromaticImage(
            MonochromaticImage.Builder(
                Icon.createWithResource(this, R.drawable.ic_ano_rose),
            ).build(),
        )
        .build()

    companion object {
        private const val PREVIEW_PROGRESS = 0.8f
    }
}
