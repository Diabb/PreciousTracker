package com.example.precioustracker.complication

import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.example.precioustracker.R
import com.example.precioustracker.domain.GetTodayProgressUseCase
import com.example.precioustracker.domain.time.TimeProvider
import dagger.hilt.android.AndroidEntryPoint
import java.time.Instant
import java.util.Locale
import javax.inject.Inject

/**
 * Service gérant la complication sur le cadran de la montre.
 * Affiche le temps de port cumulé du jour et la progression vers l'objectif.
 * Supporte les types SHORT_TEXT et RANGED_VALUE.
 */
@AndroidEntryPoint
class MainComplicationService : SuspendingComplicationDataSourceService() {

    @Inject
    lateinit var getTodayProgressUseCase: GetTodayProgressUseCase

    @Inject
    lateinit var timeProvider: TimeProvider

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        return when (type) {
            ComplicationType.SHORT_TEXT -> createShortTextData("12h", "12 hours tracked")
            ComplicationType.RANGED_VALUE -> createRangedValueData(0.8f, "12h", "80% of goal reached")
            else -> null
        }
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val now = timeProvider.now()
        val todayProgress = getTodayProgressUseCase.invokeOnce(now)
        
        val totalMillis = todayProgress.totalMillis
        val hours = totalMillis / (1000 * 60 * 60)
        val minutes = (totalMillis / (1000 * 60)) % 60
        
        val text = if (hours > 0) {
            String.format(Locale.getDefault(), "%dh", hours)
        } else {
            String.format(Locale.getDefault(), "%dm", minutes)
        }

        val contentDescription = "$hours hours $minutes minutes tracked today"

        return when (request.complicationType) {
            ComplicationType.SHORT_TEXT -> createShortTextData(text, contentDescription)
            ComplicationType.RANGED_VALUE -> createRangedValueData(todayProgress.progress, text, contentDescription)
            else -> null
        }
    }

    private fun createShortTextData(text: String, contentDescription: String) =
        ShortTextComplicationData.Builder(
            text = PlainComplicationText.Builder(text).build(),
            contentDescription = PlainComplicationText.Builder(contentDescription).build()
        ).build()

    private fun createRangedValueData(value: Float, text: String, contentDescription: String) =
        RangedValueComplicationData.Builder(
            value = value,
            min = 0f,
            max = 1f,
            contentDescription = PlainComplicationText.Builder(contentDescription).build()
        )
        .setText(PlainComplicationText.Builder(text).build())
        .setMonochromaticImage(
            MonochromaticImage.Builder(
                Icon.createWithResource(this, R.drawable.ic_ano_rose)
            ).build()
        )
        .build()
}
