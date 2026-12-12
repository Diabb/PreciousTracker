package com.diabb.precioustracker.surfaces.tile

import android.text.format.DateFormat
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders
import androidx.wear.protolayout.DimensionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material3.ButtonColors
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.compactButton
import androidx.wear.protolayout.material3.icon
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.modifiers.LayoutModifier
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.modifiers.contentDescription
import androidx.wear.protolayout.types.argb
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.diabb.precioustracker.MainActivity
import com.diabb.precioustracker.R
import com.diabb.precioustracker.core.designsystem.OneRingRenderer
import com.diabb.precioustracker.core.di.IoDispatcher
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.DurationFormat
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearEngine
import com.diabb.precioustracker.core.domain.WearStatus
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

internal data class TileTimelineSlice(val startMillis: Long, val endMillis: Long, val progress: ActiveWearProgress, val at: Instant)

internal data class TileRingResourceKey(
    val sizePx: Int,
    val progressPercent: Int,
    val status: WearStatus,
    val isGoalReached: Boolean,
    val isOvertime24h: Boolean,
) {
    fun encode(): String = "$VERSION_PREFIX:$sizePx:$progressPercent:${status.name}:${if (isGoalReached) 1 else 0}:${if (isOvertime24h) 1 else 0}"

    companion object {
        private const val VERSION_PREFIX = "v5"
        private const val EXPECTED_PARTS = 6
        private const val IDX_SIZE = 1
        private const val IDX_PROGRESS = 2
        private const val IDX_STATUS = 3
        private const val IDX_GOAL = 4
        private const val IDX_OVERTIME = 5
        private const val PERCENT_MAX = 100
        internal const val MIN_RING_BITMAP_PX = 360
        internal const val MAX_RING_BITMAP_PX = 454

        fun fromProgress(progress: ActiveWearProgress, sizePx: Int): TileRingResourceKey = TileRingResourceKey(
            sizePx = sizePx.coerceIn(MIN_RING_BITMAP_PX, MAX_RING_BITMAP_PX),
            progressPercent = (progress.progress.coerceIn(0f, 1f) * PERCENT_MAX).roundToInt(),
            status = progress.status,
            isGoalReached = progress.isGoalReached,
            isOvertime24h = progress.isOvertime24h,
        )

        fun decodeOrNull(version: String): TileRingResourceKey? {
            val parts = version.split(':')
            if (parts.size != EXPECTED_PARTS || parts[0] != VERSION_PREFIX) return null
            val sizePx = parts[IDX_SIZE].toIntOrNull()?.coerceIn(MIN_RING_BITMAP_PX, MAX_RING_BITMAP_PX)
            val progressPct = parts[IDX_PROGRESS].toIntOrNull()?.coerceIn(0, PERCENT_MAX)
            val status = WearStatus.entries.firstOrNull { it.name == parts[IDX_STATUS] }
            return if (sizePx != null && progressPct != null && status != null) {
                TileRingResourceKey(
                    sizePx = sizePx,
                    progressPercent = progressPct,
                    status = status,
                    isGoalReached = parts[IDX_GOAL] == "1",
                    isOvertime24h = parts[IDX_OVERTIME] == "1",
                )
            } else {
                null
            }
        }
    }
}

@AndroidEntryPoint
class PreciousTileService : TileService() {
    @Inject
    lateinit var controller: TrackingController

    @Inject
    lateinit var timeSource: TimeSource

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    private val serviceScope by lazy { CoroutineScope(SupervisorJob() + ioDispatcher) }

    @Volatile
    private var lastRenderedRing: Pair<TileRingResourceKey, ByteArray>? = null

    override fun onDestroy() {
        serviceScope.cancel()
        lastRenderedRing = null
        super.onDestroy()
    }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        CallbackToFutureAdapter.getFuture { completer ->
            serviceScope.launch {
                runCatching { buildTile(requestParams) }
                    .onSuccess(completer::set)
                    .onFailure { error ->
                        if (error is CancellationException) {
                            completer.setCancelled()
                        } else {
                            completer.setException(error)
                        }
                    }
            }
            "PreciousTileRequest"
        }

    internal suspend fun buildTile(
        requestParams: RequestBuilders.TileRequest,
        clickedId: String = requestParams.currentState.lastClickableId,
    ): TileBuilders.Tile {
        if (clickedId == CLICK_TOGGLE) {
            controller.togglePrimaryAction()
        }
        val now = timeSource.now()
        val progress = controller.currentProgressSnapshot()
        val weekDots = computeWeekConstellation(now)
        val ringSizePx = computeRingSizePx(
            screenWidthDp = requestParams.deviceConfiguration.screenWidthDp,
            screenDensity = requestParams.deviceConfiguration.screenDensity,
        )
        val resourceKey = TileRingResourceKey.fromProgress(progress, ringSizePx)
        val slices = computeTimelineSlices(progress, now)
        val timelineBuilder = TimelineBuilders.Timeline.Builder()
        slices.forEachIndexed { index, slice ->
            val layout = buildTileLayout(requestParams, slice.progress, slice.at, weekDots)
            val isFinalFallback = index == slices.lastIndex
            val entry = if (isFinalFallback) {
                TimelineBuilders.TimelineEntry.fromLayoutElement(layout)
            } else {
                TimelineBuilders.TimelineEntry.Builder()
                    .setValidity(
                        TimelineBuilders.TimeInterval.Builder()
                            .setStartMillis(slice.startMillis)
                            .setEndMillis(slice.endMillis)
                            .build(),
                    )
                    .setLayout(LayoutElementBuilders.Layout.fromLayoutElement(layout))
                    .build()
            }
            timelineBuilder.addTimelineEntry(entry)
        }
        return TileBuilders.Tile.Builder()
            .setResourcesVersion(resourceKey.encode())
            .setFreshnessIntervalMillis(freshnessIntervalFor(progress.status, slices, now))
            .setTileTimeline(timelineBuilder.build())
            .build()
    }

    private suspend fun computeWeekConstellation(now: Instant): List<Float> {
        val zone = timeSource.zoneId()
        val daysInWeek = 7
        val sevenDaysAgo = now.atZone(zone).toLocalDate().minusDays((daysInWeek - 1).toLong()).atStartOfDay(zone).toInstant()
        val sessions = controller.sessionsEndingAfterFlow(sevenDaysAgo).first()
        val settings = controller.settingsFlow.first()
        val summaries = WearEngine.computeDailySummaries(sessions, settings.goalHours, now, zone)
        val goalMillis = settings.goalHours.toLong() * WearEngine.MILLIS_PER_HOUR
        return (0 until daysInWeek).map { daysAgo ->
            val date = now.atZone(zone).toLocalDate().minusDays(daysAgo.toLong())
            val summary = summaries.firstOrNull { it.date == date }
            val millis = summary?.totalMillis ?: 0L
            (millis.toFloat() / goalMillis).coerceIn(0f, 1f)
        }.reversed()
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        CallbackToFutureAdapter.getFuture { completer ->
            serviceScope.launch {
                runCatching { buildResources(requestParams) }
                    .onSuccess(completer::set)
                    .onFailure { error ->
                        if (error is CancellationException) {
                            completer.setCancelled()
                        } else {
                            completer.setException(error)
                        }
                    }
            }
            "PreciousTileResources"
        }

    internal suspend fun buildResources(requestParams: RequestBuilders.ResourcesRequest): ResourceBuilders.Resources {
        val key = TileRingResourceKey.decodeOrNull(requestParams.version) ?: run {
            val snapshot = controller.currentProgressSnapshot()
            val ringSizePx = computeRingSizePx(
                screenWidthDp = requestParams.deviceConfiguration.screenWidthDp,
                screenDensity = requestParams.deviceConfiguration.screenDensity,
            )
            TileRingResourceKey.fromProgress(snapshot, ringSizePx)
        }
        val cached = lastRenderedRing
        val ringImageBytes = if (cached != null && cached.first == key) {
            cached.second
        } else {
            OneRingRenderer.renderTileWebpBytes(
                context = this@PreciousTileService,
                sizePx = key.sizePx,
                progress = key.progressPercent / PERCENT_SCALE,
                status = key.status,
                isGoalReached = key.isGoalReached,
                isOvertime24h = key.isOvertime24h,
            ).also { bytes ->
                lastRenderedRing = key to bytes
            }
        }
        return ResourceBuilders.Resources.Builder()
            .setVersion(requestParams.version.ifEmpty { key.encode() })
            .addIdToImageMapping(
                RES_ONE_RING,
                ResourceBuilders.ImageResource.Builder()
                    .setInlineResource(
                        ResourceBuilders.InlineImageResource.Builder()
                            .setData(ringImageBytes)
                            .setWidthPx(key.sizePx)
                            .setHeightPx(key.sizePx)
                            .build(),
                    )
                    .build(),
            )
            .addIdToImageMapping(
                RES_PLAY,
                ResourceBuilders.ImageResource.Builder()
                    .setAndroidResourceByResId(
                        ResourceBuilders.AndroidImageResourceByResId.Builder()
                            .setResourceId(R.drawable.ic_play)
                            .build(),
                    )
                    .build(),
            )
            .addIdToImageMapping(
                RES_PAUSE,
                ResourceBuilders.ImageResource.Builder()
                    .setAndroidResourceByResId(
                        ResourceBuilders.AndroidImageResourceByResId.Builder()
                            .setResourceId(R.drawable.ic_pause)
                            .build(),
                    )
                    .build(),
            )
            .build()
    }

    @Suppress("DEPRECATION")
    private fun buildTileLayout(
        requestParams: RequestBuilders.TileRequest,
        progress: ActiveWearProgress,
        at: Instant,
        weekDots: List<Float> = emptyList(),
    ): LayoutElementBuilders.LayoutElement {
        val showEstimatedEndPill = progress.status == WearStatus.WEARING &&
            !progress.isGoalReached &&
            !progress.isOvertime24h &&
            progress.estimatedGoalEnd != null

        val subtitleColorHex = when {
            progress.isOvertime24h -> COLOR_SOFT_CRIMSON
            progress.isGoalReached -> COLOR_INCANDESCENT_GOLD
            progress.status == WearStatus.PAUSED -> COLOR_MUTED_OCHRE
            showEstimatedEndPill -> COLOR_ALABASTER
            else -> COLOR_WARM_STONE
        }
        val (buttonContainerHex, buttonContentHex) = when {
            progress.isOvertime24h -> COLOR_SOFT_CRIMSON to COLOR_ON_SOFT_CRIMSON
            progress.status == WearStatus.WEARING -> COLOR_SURFACE_HIGH to COLOR_ALABASTER
            progress.status == WearStatus.PAUSED -> COLOR_MUTED_OCHRE to COLOR_ON_ACCENT
            else -> COLOR_PRECIOUS_AMBER to COLOR_ON_ACCENT
        }
        val actionIconId = if (progress.status == WearStatus.WEARING) RES_PAUSE else RES_PLAY
        val actionLabel = when (progress.status) {
            WearStatus.WEARING -> getString(R.string.tracker_action_pause)
            WearStatus.PAUSED -> getString(R.string.tracker_action_resume)
            WearStatus.IDLE -> getString(R.string.tracker_action_start)
        }
        val subtitle = resolveTileSubtitle(progress, at)
        val tileA11y = getString(
            R.string.a11y_wear_duration,
            DurationFormat.hoursOf(progress.wornMillis),
            DurationFormat.minutesOf(progress.wornMillis),
        ) + ", " + subtitle

        val toggleClickable = clickable(
            id = CLICK_TOGGLE,
            action = ActionBuilders.LoadAction.Builder().build(),
        )
        val openAppClickable = ModifiersBuilders.Clickable.Builder()
            .setId(CLICK_OPEN_APP)
            .setOnClick(
                ActionBuilders.LaunchAction.Builder()
                    .setAndroidActivity(
                        ActionBuilders.AndroidActivity.Builder()
                            .setPackageName(packageName)
                            .setClassName(MainActivity::class.java.name)
                            .build(),
                    )
                    .build(),
            )
            .build()

        return materialScope(
            context = this,
            deviceConfiguration = requestParams.deviceConfiguration,
            allowDynamicTheme = false,
        ) {
            val styledSubtitle = buildSubtitleElement(
                subtitle = subtitle,
                subtitleColorHex = subtitleColorHex,
                asPill = showEstimatedEndPill,
            )
            buildTileBox(
                params = TileBoxParams(
                    tileA11y = tileA11y,
                    openAppClickable = openAppClickable,
                    weekDots = weekDots,
                    progress = progress,
                    styledSubtitle = styledSubtitle,
                    toggleClickable = toggleClickable,
                    buttonContainerHex = buttonContainerHex,
                    buttonContentHex = buttonContentHex,
                    actionIconId = actionIconId,
                    actionLabel = actionLabel,
                ),
            )
        }
    }

    private data class TileBoxParams(
        val tileA11y: String,
        val openAppClickable: ModifiersBuilders.Clickable,
        val weekDots: List<Float>,
        val progress: ActiveWearProgress,
        val styledSubtitle: LayoutElementBuilders.LayoutElement,
        val toggleClickable: ModifiersBuilders.Clickable,
        val buttonContainerHex: Int,
        val buttonContentHex: Int,
        val actionIconId: String,
        val actionLabel: String,
    )

    @Suppress("DEPRECATION")
    private fun MaterialScope.buildTileBox(params: TileBoxParams): LayoutElementBuilders.LayoutElement {
        return LayoutElementBuilders.Box.Builder()
            .setWidth(DimensionBuilders.expand())
            .setHeight(DimensionBuilders.expand())
                .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
                .setModifiers(
                    ModifiersBuilders.Modifiers.Builder()
                        .setBackground(
                            ModifiersBuilders.Background.Builder()
                                .setColor(ColorBuilders.argb(COLOR_OBSIDIAN))
                                .build(),
                        )
                        .setClickable(params.openAppClickable)
                        .setSemantics(
                            ModifiersBuilders.Semantics.Builder()
                                .setContentDescription(params.tileA11y)
                                .build(),
                        )
                        .build(),
                )
                .addContent(
                    LayoutElementBuilders.Image.Builder()
                        .setResourceId(RES_ONE_RING)
                        .setWidth(DimensionBuilders.expand())
                        .setHeight(DimensionBuilders.expand())
                        .setContentScaleMode(LayoutElementBuilders.CONTENT_SCALE_MODE_FIT)
                        .build(),
                )
                .addContent(
                    LayoutElementBuilders.Column.Builder()
                        .setWidth(DimensionBuilders.wrap())
                        .setHeight(DimensionBuilders.wrap())
                        .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                        .setModifiers(
                            ModifiersBuilders.Modifiers.Builder()
                                .setPadding(
                                    ModifiersBuilders.Padding.Builder()
                                        .setStart(DimensionBuilders.dp(CENTER_HORIZONTAL_PADDING_DP))
                                        .setEnd(DimensionBuilders.dp(CENTER_HORIZONTAL_PADDING_DP))
                                        .setTop(DimensionBuilders.dp(CENTER_TOP_OFFSET_DP))
                                        .build(),
                                )
                                .build(),
                        )
                        .addContent(
                            if (params.weekDots.isNotEmpty()) {
                                buildWeekConstellationRow(params.weekDots)
                            } else {
                                LayoutElementBuilders.Spacer.Builder()
                                    .setHeight(DimensionBuilders.dp(0f))
                                    .build()
                            },
                        )
                        .addContent(
                            LayoutElementBuilders.Spacer.Builder()
                                .setHeight(DimensionBuilders.dp(WEEK_TO_CLOCK_GAP_DP))
                                .build(),
                        )
                        .addContent(
                            text(
                                text = DurationFormat.formatClock(params.progress.wornMillis).layoutString,
                                typography = Typography.DISPLAY_MEDIUM,
                                color = COLOR_ALABASTER.argb,
                                maxLines = 1,
                            ),
                        )
                        .addContent(
                            LayoutElementBuilders.Spacer.Builder()
                                .setHeight(DimensionBuilders.dp(CLOCK_TO_SUBTITLE_GAP_DP))
                                .build(),
                        )
                        .addContent(params.styledSubtitle)
                        .addContent(
                            LayoutElementBuilders.Spacer.Builder()
                                .setHeight(DimensionBuilders.dp(SUBTITLE_TO_BUTTON_GAP_DP))
                                .build(),
                        )
                        .addContent(
                            compactButton(
                                onClick = params.toggleClickable,
                                horizontalAlignment = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER,
                                colors = ButtonColors(
                                    containerColor = params.buttonContainerHex.argb,
                                    iconColor = params.buttonContentHex.argb,
                                    labelColor = params.buttonContentHex.argb,
                                ),
                                iconContent = {
                                    icon(protoLayoutResourceId = params.actionIconId)
                                },
                                labelContent = {
                                    text(
                                        text = params.actionLabel.layoutString,
                                        maxLines = 1,
                                    )
                                },
                                modifier = LayoutModifier.contentDescription(params.actionLabel),
                            ),
                        )
                        .build(),
                )
                .build()
    }

    private fun buildWeekConstellationRow(weekDots: List<Float>): LayoutElementBuilders.LayoutElement {
        val rowBuilder = LayoutElementBuilders.Row.Builder()
            .setWidth(DimensionBuilders.wrap())
            .setHeight(DimensionBuilders.wrap())
        weekDots.forEachIndexed { index, dotProgress ->
            val dotColor = when {
                dotProgress >= 1f -> COLOR_INCANDESCENT_GOLD
                dotProgress > 0f -> COLOR_PRECIOUS_AMBER
                else -> COLOR_WARM_STONE
            }
            val alpha = if (dotProgress > 0f) ALPHA_OPAQUE else ALPHA_DIM
            rowBuilder.addContent(
                LayoutElementBuilders.Box.Builder()
                    .setWidth(DimensionBuilders.dp(WEEK_DOT_SIZE_DP))
                    .setHeight(DimensionBuilders.dp(WEEK_DOT_SIZE_DP))
                    .setModifiers(
                        ModifiersBuilders.Modifiers.Builder()
                            .setBackground(
                                ModifiersBuilders.Background.Builder()
                                    .setColor(ColorBuilders.argb((alpha shl ALPHA_SHIFT) or (dotColor and COLOR_MASK)))
                                    .setCorner(
                                        ModifiersBuilders.Corner.Builder()
                                            .setRadius(DimensionBuilders.dp(WEEK_DOT_SIZE_DP / HALF_DIVISOR))
                                            .build(),
                                    )
                                    .build(),
                            )
                            .build(),
                    )
                    .build(),
            )
            if (index < weekDots.lastIndex) {
                rowBuilder.addContent(
                    LayoutElementBuilders.Spacer.Builder()
                        .setWidth(DimensionBuilders.dp(WEEK_DOT_GAP_DP))
                        .build(),
                )
            }
        }
        return rowBuilder.build()
    }

    private fun MaterialScope.buildSubtitleElement(subtitle: String, subtitleColorHex: Int, asPill: Boolean): LayoutElementBuilders.LayoutElement {
        val subtitleElement: LayoutElementBuilders.LayoutElement = text(
            text = subtitle.layoutString,
            typography = Typography.LABEL_SMALL,
            color = subtitleColorHex.argb,
            maxLines = 1,
        )
        return if (asPill) {
            LayoutElementBuilders.Box.Builder()
                .setModifiers(
                    ModifiersBuilders.Modifiers.Builder()
                        .setBackground(
                            ModifiersBuilders.Background.Builder()
                                .setColor(ColorBuilders.argb(COLOR_PILL_SURFACE))
                                .setCorner(
                                    ModifiersBuilders.Corner.Builder()
                                        .setRadius(DimensionBuilders.dp(PILL_CORNER_RADIUS_DP))
                                        .build(),
                                )
                                .build(),
                        )
                        .setPadding(
                            ModifiersBuilders.Padding.Builder()
                                .setStart(DimensionBuilders.dp(PILL_HORIZONTAL_PADDING_DP))
                                .setEnd(DimensionBuilders.dp(PILL_HORIZONTAL_PADDING_DP))
                                .setTop(DimensionBuilders.dp(PILL_VERTICAL_PADDING_DP))
                                .setBottom(DimensionBuilders.dp(PILL_VERTICAL_PADDING_DP))
                                .build(),
                        )
                        .build(),
                )
                .addContent(subtitleElement)
                .build()
        } else {
            subtitleElement
        }
    }

    private fun resolveTileSubtitle(progress: ActiveWearProgress, at: Instant): String = when {
        progress.isOvertime24h -> getString(R.string.tracker_overtime_alert)
        progress.isGoalReached -> getString(R.string.tracker_goal_reached_subtitle)
        progress.status == WearStatus.PAUSED -> getString(R.string.tracker_paused_subtitle)
        progress.status == WearStatus.WEARING && progress.estimatedGoalEnd != null -> {
            val estimatedEnd = DurationFormat.formatEstimatedEnd(
                estimatedGoalEnd = progress.estimatedGoalEnd,
                now = at,
                zoneId = timeSource.zoneId(),
                is24Hour = DateFormat.is24HourFormat(this),
                locale = Locale.getDefault(),
            )
            if (estimatedEnd.isNextDay) {
                getString(R.string.tracker_estimated_end_tomorrow, estimatedEnd.formattedTime)
            } else {
                getString(R.string.tracker_estimated_end, estimatedEnd.formattedTime)
            }
        }
        else -> getString(R.string.tracker_ready_subtitle, progress.goalHours)
    }

    private fun computeRingSizePx(screenWidthDp: Int, screenDensity: Float): Int {
        val density = if (screenDensity > 0f) screenDensity else DEFAULT_DENSITY
        val estimated = (screenWidthDp * density).roundToInt()
        return estimated.coerceIn(
            TileRingResourceKey.MIN_RING_BITMAP_PX,
            TileRingResourceKey.MAX_RING_BITMAP_PX,
        )
    }

    companion object {
        internal const val MIN_ACTIVE_FRESHNESS_MS = 60_000L
        internal const val MAX_TIMELINE_ENTRIES = 9
        internal const val MAX_ACTIVE_FRESHNESS_MS = MAX_TIMELINE_ENTRIES * MIN_ACTIVE_FRESHNESS_MS
        internal const val IDLE_FRESHNESS_MS = 0L

        private const val MILLIS_PER_MINUTE = 60_000L
        private const val MILLIS_PER_HOUR = 3_600_000L
        private const val OVERTIME_HOURS = 24L

        internal fun computeTimelineSlices(progress: ActiveWearProgress, now: Instant): List<TileTimelineSlice> {
            val nowMs = now.toEpochMilli()
            if (progress.status != WearStatus.WEARING) {
                return listOf(TileTimelineSlice(nowMs, nowMs, progress, now))
            }

            val goalMillis = progress.goalHours * MILLIS_PER_HOUR
            val overtimeMillis = OVERTIME_HOURS * MILLIS_PER_HOUR
            val continuousSinceMs = progress.continuousSince?.toEpochMilli()
            val firstStepMs = MILLIS_PER_MINUTE - Math.floorMod(progress.wornMillis, MILLIS_PER_MINUTE)
            val slices = ArrayList<TileTimelineSlice>(MAX_TIMELINE_ENTRIES)

            var sliceStartMs = nowMs
            var elapsedOffsetMs = 0L
            for (index in 0 until MAX_TIMELINE_ENTRIES) {
                val sliceWornMillis = progress.wornMillis + elapsedOffsetMs
                val continuousMillis = if (continuousSinceMs != null) {
                    (nowMs - continuousSinceMs).coerceAtLeast(0L) + elapsedOffsetMs
                } else {
                    sliceWornMillis
                }
                val goalFlipped = !progress.isGoalReached && sliceWornMillis >= goalMillis
                val overtimeFlipped = !progress.isOvertime24h && continuousMillis >= overtimeMillis
                if (index > 0 && (goalFlipped || overtimeFlipped)) break

                val stepMs = if (index == 0) firstStepMs else MILLIS_PER_MINUTE
                val sliceEndMs = sliceStartMs + stepMs
                slices += TileTimelineSlice(
                    startMillis = sliceStartMs,
                    endMillis = sliceEndMs,
                    progress = progress.copy(wornMillis = sliceWornMillis),
                    at = Instant.ofEpochMilli(sliceStartMs),
                )
                sliceStartMs = sliceEndMs
                elapsedOffsetMs += stepMs
            }
            return slices
        }

        internal fun freshnessIntervalFor(status: WearStatus, slices: List<TileTimelineSlice>, now: Instant): Long {
            if (status != WearStatus.WEARING) return IDLE_FRESHNESS_MS
            val coveredMs = (slices.lastOrNull()?.endMillis ?: now.toEpochMilli()) - now.toEpochMilli()
            return coveredMs.coerceIn(MIN_ACTIVE_FRESHNESS_MS, MAX_ACTIVE_FRESHNESS_MS)
        }

        private const val CLICK_TOGGLE = "toggle_tracking"
        private const val CLICK_OPEN_APP = "open_app"
        private const val RES_ONE_RING = "one_ring_bg"
        private const val RES_PLAY = "ic_play"
        private const val RES_PAUSE = "ic_pause"
        private const val PERCENT_SCALE = 100f
        private const val DEFAULT_DENSITY = 2f
        private const val CENTER_HORIZONTAL_PADDING_DP = 32f
        private const val CENTER_TOP_OFFSET_DP = 6f
        private const val CLOCK_TO_SUBTITLE_GAP_DP = 4f
        private const val SUBTITLE_TO_BUTTON_GAP_DP = 4f
        private const val WEEK_TO_CLOCK_GAP_DP = 4f
        private const val WEEK_DOT_SIZE_DP = 5f
        private const val WEEK_DOT_GAP_DP = 4f
        private const val ALPHA_OPAQUE = 0xFF
        private const val ALPHA_DIM = 0x33
        private const val ALPHA_SHIFT = 24
        private const val COLOR_MASK = 0x00FFFFFF
        private const val HALF_DIVISOR = 2f
        private const val PILL_CORNER_RADIUS_DP = 999f
        private const val PILL_HORIZONTAL_PADDING_DP = 10f
        private const val PILL_VERTICAL_PADDING_DP = 3f

        private const val COLOR_OBSIDIAN = 0xFF000000.toInt()
        private const val COLOR_PILL_SURFACE = 0xFF1E1A16.toInt()
        private const val COLOR_SURFACE_HIGH = 0xFF26211B.toInt()
        private const val COLOR_ALABASTER = 0xFFF5EFE6.toInt()
        private const val COLOR_WARM_STONE = 0xFFB8AEA1.toInt()
        private const val COLOR_PRECIOUS_AMBER = 0xFFE6A14A.toInt()
        private const val COLOR_INCANDESCENT_GOLD = 0xFFFFD54F.toInt()
        private const val COLOR_MUTED_OCHRE = 0xFFD49A5E.toInt()
        private const val COLOR_SOFT_CRIMSON = 0xFFE06B6B.toInt()
        private const val COLOR_ON_ACCENT = 0xFF1A1004.toInt()
        private const val COLOR_ON_SOFT_CRIMSON = 0xFF2B0808.toInt()
    }
}
