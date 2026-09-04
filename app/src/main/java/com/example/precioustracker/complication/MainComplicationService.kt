package com.example.precioustracker.complication

import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.*
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.example.precioustracker.R
import com.example.precioustracker.data.SessionStatus
import com.example.precioustracker.domain.GetTodayProgressUseCase
import com.example.precioustracker.domain.time.TimeProvider
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale
import javax.inject.Inject

/**
 * Service gérant la complication sur le cadran de la montre.
 * Affiche le temps de port cumulé du jour et la progression vers l'objectif.
 * Utilise des textes dynamiques pour s'actualiser sans réveiller l'application.
 */
@AndroidEntryPoint
class MainComplicationService : SuspendingComplicationDataSourceService() {

    @Inject
    lateinit var getTodayProgressUseCase: GetTodayProgressUseCase

    @Inject
    lateinit var timeProvider: TimeProvider

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val text = PlainComplicationText.Builder("12h").build()
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(text, text).build()
            ComplicationType.RANGED_VALUE -> createRangedValueData(0.8f, text, "80% reach")
            else -> null
        }
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val now = timeProvider.now()
        val todayProgress = getTodayProgressUseCase.invokeOnce(now)
        
        val activeSession = todayProgress.activeSession
        val isTracking = activeSession?.status == SessionStatus.TRACKING

        val effectiveMillis = if (activeSession != null) {
            todayProgress.activeSessionTotalDurationMillis
        } else {
            todayProgress.totalMillis
        }
        
        val complicationText = if (isTracking) {
            // Création d'un texte dynamique qui tique automatiquement (Audit)
            val referenceInstant = now.minusMillis(todayProgress.activeSessionTotalDurationMillis)
            TimeDifferenceComplicationText.Builder(
                TimeDifferenceStyle.STOPWATCH,
                CountUpTimeReference(referenceInstant)
            ).build()
        } else {
            val hours = effectiveMillis / (1000 * 60 * 60)
            val minutes = (effectiveMillis / (1000 * 60)) % 60
            val text = if (hours > 0) {
                String.format(Locale.getDefault(), "%dh", hours)
            } else {
                String.format(Locale.getDefault(), "%dm", minutes)
            }
            PlainComplicationText.Builder(text).build()
        }

        val contentDescription = PlainComplicationText.Builder(
            "${effectiveMillis / 60000} minutes tracked"
        ).build()

        return when (request.complicationType) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = complicationText,
                contentDescription = contentDescription
            ).build()
            
            ComplicationType.RANGED_VALUE -> createRangedValueData(
                value = todayProgress.progress,
                text = complicationText,
                contentDescription = contentDescription.getTextAt(resources, now).toString()
            )
            else -> null
        }
    }

    private fun createRangedValueData(value: Float, text: ComplicationText, contentDescription: String) =
        RangedValueComplicationData.Builder(
            value = value,
            min = 0f,
            max = 1f,
            contentDescription = PlainComplicationText.Builder(contentDescription).build()
        )
        .setText(text)
        .setMonochromaticImage(
            MonochromaticImage.Builder(
                Icon.createWithResource(this, R.drawable.ic_ano_rose)
            ).build()
        )
        .build()
}
