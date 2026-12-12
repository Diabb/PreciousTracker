package com.diabb.precioustracker.surfaces.complication

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.protolayout.expression.DynamicBuilders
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
import com.diabb.precioustracker.MainActivity
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.DurationFormat
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearEngine
import com.diabb.precioustracker.core.domain.WearStatus
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@AndroidEntryPoint
class PreciousComplicationService : SuspendingComplicationDataSourceService() {
    @Inject
    lateinit var controller: TrackingController

    @Inject
    lateinit var timeSource: TimeSource

    override fun getPreviewData(type: ComplicationType): ComplicationData? = buildStaticComplication(
        type = type,
        text = "8h42",
        value = 8.7f,
        max = 15f,
        tapAction = null,
    )

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val progress = controller.currentProgressSnapshot()
        val weekProgress = computeWeeklyProgress()
        return buildComplicationForProgress(
            type = request.complicationType,
            progress = if (request.complicationType == ComplicationType.RANGED_VALUE) weekProgress else progress,
            now = timeSource.now(),
            tapAction = launchAppPendingIntent(),
        )
    }

    private suspend fun computeWeeklyProgress(): ActiveWearProgress {
        val now = timeSource.now()
        val zone = timeSource.zoneId()
        val daysInWeek = 7
        val weekAgo = now.atZone(zone).toLocalDate().minusDays((daysInWeek - 1).toLong()).atStartOfDay(zone).toInstant()
        val sessions = controller.sessionsEndingAfterFlow(weekAgo).first()
        val settings = controller.settingsFlow.first()
        val summaries = WearEngine.computeDailySummaries(sessions, settings.goalHours, now, zone)
        val weekGoalMillis = settings.goalHours.toLong() * WearEngine.MILLIS_PER_HOUR * daysInWeek
        val weekWornMillis = summaries.take(daysInWeek).sumOf { it.totalMillis }
        val weekProgress = (weekWornMillis.toFloat() / weekGoalMillis).coerceIn(0f, 1f)
        return ActiveWearProgress(
            status = WearStatus.WEARING,
            wornMillis = weekWornMillis,
            goalHours = settings.goalHours * 7,
            progress = weekProgress,
            isGoalReached = weekProgress >= 1f,
        )
    }

    internal fun buildComplicationForProgress(
        type: ComplicationType,
        progress: ActiveWearProgress,
        now: Instant,
        tapAction: PendingIntent?,
    ): ComplicationData? {
        val safeMax = progress.goalHours.toFloat().coerceAtLeast(1f)
        val staticHours = (progress.wornMillis / MILLIS_PER_HOUR_FLOAT).coerceIn(0f, safeMax)
        if (progress.status != WearStatus.WEARING) {
            return buildStaticComplication(
                type = type,
                text = DurationFormat.formatCompact(progress.wornMillis),
                value = staticHours,
                max = safeMax,
                tapAction = tapAction,
            )
        }

        val effectiveStart = now.minusMillis(progress.wornMillis.coerceAtLeast(0L))
        val liveLabel = TimeDifferenceComplicationText.Builder(
            style = TimeDifferenceStyle.SHORT_DUAL_UNIT,
            countUpTimeReference = CountUpTimeReference(effectiveStart),
        )
            .setDisplayAsNow(false)
            .setMinimumTimeUnit(TimeUnit.MINUTES)
            .build()
        val dynamicHours = buildDynamicHours(effectiveStart = effectiveStart, maxHours = safeMax)

        return buildComplication(
            type = type,
            label = liveLabel,
            description = liveLabel,
            staticValue = staticHours,
            dynamicValue = dynamicHours,
            max = safeMax,
            tapAction = tapAction,
        )
    }

    private fun buildStaticComplication(type: ComplicationType, text: String, value: Float, max: Float, tapAction: PendingIntent?): ComplicationData? {
        val description = PlainComplicationText.Builder(getString(R.string.complication_a11y, text)).build()
        val label = PlainComplicationText.Builder(text).build()
        return buildComplication(
            type = type,
            label = label,
            description = description,
            staticValue = value,
            dynamicValue = null,
            max = max,
            tapAction = tapAction,
        )
    }

    private fun buildComplication(
        type: ComplicationType,
        label: ComplicationText,
        description: ComplicationText,
        staticValue: Float,
        dynamicValue: DynamicBuilders.DynamicFloat?,
        max: Float,
        tapAction: PendingIntent?,
    ): ComplicationData? {
        val icon = MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_precious)).build()
        val safeMax = max.coerceAtLeast(1f)

        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(label, description)
                .setMonochromaticImage(icon)
                .setTapAction(tapAction)
                .build()

            ComplicationType.RANGED_VALUE -> {
                val builder = if (dynamicValue != null) {
                    RangedValueComplicationData.Builder(
                        dynamicValue = dynamicValue,
                        fallbackValue = staticValue,
                        min = 0f,
                        max = safeMax,
                        contentDescription = description,
                    )
                } else {
                    RangedValueComplicationData.Builder(
                        value = staticValue,
                        min = 0f,
                        max = safeMax,
                        contentDescription = description,
                    )
                }
                builder
                    .setText(label)
                    .setMonochromaticImage(icon)
                    .setTapAction(tapAction)
                    .build()
            }

            else -> null
        }
    }

    private fun buildDynamicHours(effectiveStart: Instant, maxHours: Float): DynamicBuilders.DynamicFloat {
        val elapsedHours = DynamicBuilders.DynamicInstant
            .withSecondsPrecision(effectiveStart)
            .durationUntil(DynamicBuilders.DynamicInstant.platformTimeWithSecondsPrecision())
            .toIntSeconds()
            .asFloat()
            .div(SECONDS_PER_HOUR_FLOAT)
        val clampedLow = DynamicBuilders.DynamicFloat
            .onCondition(elapsedHours.lt(0f))
            .use(DynamicBuilders.DynamicFloat.constant(0f))
            .elseUse(elapsedHours)
        return DynamicBuilders.DynamicFloat
            .onCondition(clampedLow.gt(maxHours))
            .use(DynamicBuilders.DynamicFloat.constant(maxHours))
            .elseUse(clampedLow)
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
        private const val SECONDS_PER_HOUR_FLOAT = 3_600f
    }
}
