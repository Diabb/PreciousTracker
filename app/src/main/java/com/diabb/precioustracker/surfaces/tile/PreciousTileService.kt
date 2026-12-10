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
import androidx.wear.protolayout.material3.ProgressIndicatorColors
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.circularProgressIndicator
import androidx.wear.protolayout.material3.icon
import androidx.wear.protolayout.material3.iconButton
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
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
import com.diabb.precioustracker.core.di.IoDispatcher
import com.diabb.precioustracker.core.domain.ActiveWearProgress
import com.diabb.precioustracker.core.domain.DurationFormat
import com.diabb.precioustracker.core.domain.TimeSource
import com.diabb.precioustracker.core.domain.TrackingController
import com.diabb.precioustracker.core.domain.WearStatus
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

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

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        CallbackToFutureAdapter.getFuture { completer ->
            serviceScope.launch {
                runCatching {
                    if (requestParams.currentState.lastClickableId == CLICK_TOGGLE) {
                        controller.togglePrimaryAction()
                    }
                    val progress = controller.currentProgressSnapshot()
                    val layout = buildTileLayout(requestParams, progress)
                    TileBuilders.Tile.Builder()
                        .setResourcesVersion(RESOURCES_VERSION)
                        .setFreshnessIntervalMillis(FRESHNESS_MS)
                        .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout))
                        .build()
                }.onSuccess(completer::set).onFailure(completer::setException)
            }
            "PreciousTileRequest"
        }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        CallbackToFutureAdapter.getFuture { completer ->
            completer.set(
                ResourceBuilders.Resources.Builder()
                    .setVersion(RESOURCES_VERSION)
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
                    .build(),
            )
            "PreciousTileResources"
        }

    @Suppress("DEPRECATION")
    private fun buildTileLayout(requestParams: RequestBuilders.TileRequest, progress: ActiveWearProgress): LayoutElementBuilders.LayoutElement {
        val indicatorHex = when {
            progress.isOvertime24h -> COLOR_SOFT_CRIMSON
            progress.isGoalReached -> COLOR_MINERAL_SAGE
            progress.status == WearStatus.PAUSED -> COLOR_MUTED_OCHRE
            else -> COLOR_PRECIOUS_AMBER
        }
        val onAccentHex = if (progress.isOvertime24h) COLOR_ON_SOFT_CRIMSON else COLOR_ON_ACCENT
        val subtitleColorHex = if (progress.isOvertime24h) COLOR_SOFT_CRIMSON else COLOR_WARM_STONE
        val actionIconId = if (progress.status == WearStatus.WEARING) RES_PAUSE else RES_PLAY
        val actionLabel = when (progress.status) {
            WearStatus.WEARING -> getString(R.string.tracker_action_pause)
            WearStatus.PAUSED -> getString(R.string.tracker_action_resume)
            WearStatus.IDLE -> getString(R.string.tracker_action_start)
        }
        val subtitle = when {
            progress.isOvertime24h -> getString(R.string.tracker_overtime_alert)
            progress.isGoalReached -> getString(R.string.tracker_goal_reached_subtitle)
            progress.status == WearStatus.PAUSED -> getString(R.string.tracker_paused_subtitle)
            progress.status == WearStatus.WEARING && progress.estimatedGoalEnd != null -> {
                val zone = timeSource.zoneId()
                val endZoned = progress.estimatedGoalEnd.atZone(zone)
                val nowZoned = timeSource.now().atZone(zone)
                val formattedTime = DurationFormat.formatTimeOfDay(
                    instant = progress.estimatedGoalEnd,
                    zoneId = zone,
                    is24Hour = DateFormat.is24HourFormat(this),
                    locale = Locale.getDefault(),
                )
                if (endZoned.toLocalDate() != nowZoned.toLocalDate()) {
                    getString(R.string.tracker_estimated_end_tomorrow, formattedTime)
                } else {
                    getString(R.string.tracker_estimated_end, formattedTime)
                }
            }
            else -> getString(R.string.tracker_ready_subtitle, progress.goalHours)
        }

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
            LayoutElementBuilders.Box.Builder()
                .setWidth(DimensionBuilders.expand())
                .setHeight(DimensionBuilders.expand())
                .setModifiers(
                    ModifiersBuilders.Modifiers.Builder()
                        .setBackground(
                            ModifiersBuilders.Background.Builder()
                                .setColor(ColorBuilders.argb(COLOR_OBSIDIAN))
                                .build(),
                        )
                        .setClickable(openAppClickable)
                        .build(),
                )
                .addContent(
                    circularProgressIndicator(
                        staticProgress = progress.progress.coerceIn(0f, 1f),
                        colors = ProgressIndicatorColors(
                            indicatorColor = indicatorHex.argb,
                            trackColor = COLOR_DEEP_BRONZE.argb,
                        ),
                    ),
                )
                .addContent(
                    primaryLayout(
                        titleSlot = {
                            text(
                                text = subtitle.layoutString,
                                typography = Typography.LABEL_SMALL,
                                color = subtitleColorHex.argb,
                            )
                        },
                        mainSlot = {
                            text(
                                text = DurationFormat.formatClock(progress.wornMillis).layoutString,
                                typography = Typography.DISPLAY_MEDIUM,
                                color = COLOR_ALABASTER.argb,
                            )
                        },
                        bottomSlot = {
                            iconButton(
                                onClick = toggleClickable,
                                colors = ButtonColors(
                                    containerColor = indicatorHex.argb,
                                    iconColor = onAccentHex.argb,
                                ),
                                iconContent = {
                                    icon(protoLayoutResourceId = actionIconId)
                                },
                                modifier = LayoutModifier.contentDescription(actionLabel),
                            )
                        },
                    ),
                )
                .build()
        }
    }

    companion object {
        private const val RESOURCES_VERSION = "v2_1"
        private const val FRESHNESS_MS = 60_000L
        private const val CLICK_TOGGLE = "toggle_tracking"
        private const val CLICK_OPEN_APP = "open_app"
        private const val RES_PLAY = "ic_play"
        private const val RES_PAUSE = "ic_pause"

        private const val COLOR_OBSIDIAN = 0xFF000000.toInt()
        private const val COLOR_DEEP_BRONZE = 0xFF24201B.toInt()
        private const val COLOR_ALABASTER = 0xFFF5EFE6.toInt()
        private const val COLOR_WARM_STONE = 0xFFB8AEA1.toInt()
        private const val COLOR_PRECIOUS_AMBER = 0xFFE6A14A.toInt()
        private const val COLOR_MINERAL_SAGE = 0xFF72C894.toInt()
        private const val COLOR_MUTED_OCHRE = 0xFFD49A5E.toInt()
        private const val COLOR_SOFT_CRIMSON = 0xFFE06B6B.toInt()
        private const val COLOR_ON_ACCENT = 0xFF1A1004.toInt()
        private const val COLOR_ON_SOFT_CRIMSON = 0xFF2B0808.toInt()
    }
}
