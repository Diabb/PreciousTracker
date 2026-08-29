package com.example.trackerano.tile

import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material3.ButtonDefaults.filledButtonColors
import androidx.wear.protolayout.material3.ButtonDefaults.filledVariantButtonColors
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.button
import androidx.wear.protolayout.material3.circularProgressIndicator
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.icon
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.types.argb
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.example.trackerano.R
import com.example.trackerano.data.GoalPreferences
import com.example.trackerano.data.SessionStatus
import com.example.trackerano.domain.GetTodayProgressUseCase
import com.example.trackerano.domain.TrackingEngine
import com.example.trackerano.domain.UpdateManager
import com.example.trackerano.notifications.GoalScheduler
import com.example.trackerano.presentation.theme.AppColors
import dagger.hilt.android.AndroidEntryPoint
import androidx.compose.ui.graphics.toArgb
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.Locale
import javax.inject.Inject

/**
 * Service gérant la Tuile (Tile) interactive de Wear OS.
 * Affiche la progression actuelle et permet de lancer/mettre en pause le suivi
 * directement depuis le carrousel de tuiles de la montre.
 */
@AndroidEntryPoint
class TrackingTileService : TileService() {
    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    @Inject
    lateinit var engine: TrackingEngine
    @Inject
    lateinit var getTodayProgressUseCase: GetTodayProgressUseCase
    @Inject
    lateinit var goalPreferences: GoalPreferences
    @Inject
    lateinit var scheduler: GoalScheduler
    @Inject
    lateinit var updateManager: UpdateManager

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        return CallbackToFutureAdapter.getFuture { completer ->
            serviceScope.launch {
                try {
                    val now = Instant.now()
                    val todayProgress = getTodayProgressUseCase.invokeOnce(now)
                    val activeSession = todayProgress.activeSession
                    
                    val clickableId = requestParams.currentState.lastClickableId
                    if (clickableId.isNotEmpty()) {
                        when (clickableId) {
                            ID_TOGGLE -> {
                                if (activeSession == null) engine.start()
                                else if (activeSession.status == SessionStatus.TRACKING) engine.pause(activeSession.id)
                                else if (activeSession.status == SessionStatus.PAUSED) engine.resume(activeSession.id)
                            }
                        }
                    }

                    val hours = todayProgress.totalMillis / (1000 * 60 * 60)
                    val minutes = (todayProgress.totalMillis / (1000 * 60)) % 60
                    val timeStr = String.format(Locale.getDefault(), "%02d:%02d", hours, minutes)
                    val percentage = (todayProgress.progress * 100).toInt()

                    val isTracking = activeSession?.status == SessionStatus.TRACKING
                    val isPaused = activeSession?.status == SessionStatus.PAUSED

                    val customColorScheme = ColorScheme(
                        primary = AppColors.Primary.toArgb().argb,
                        onPrimary = AppColors.OnPrimary.toArgb().argb,
                        primaryContainer = AppColors.PrimaryContainer.toArgb().argb,
                        onPrimaryContainer = AppColors.OnPrimaryContainer.toArgb().argb,
                        secondary = AppColors.Secondary.toArgb().argb,
                        onSecondary = AppColors.OnSecondary.toArgb().argb,
                        secondaryContainer = AppColors.SecondaryContainer.toArgb().argb,
                        onSecondaryContainer = AppColors.OnSecondaryContainer.toArgb().argb,
                        tertiary = AppColors.Tertiary.toArgb().argb,
                        onTertiary = AppColors.OnTertiary.toArgb().argb,
                        tertiaryContainer = AppColors.TertiaryContainer.toArgb().argb,
                        onTertiaryContainer = AppColors.OnTertiaryContainer.toArgb().argb,
                        background = AppColors.Background.toArgb().argb,
                        onBackground = AppColors.OnBackground.toArgb().argb,
                        surfaceContainer = AppColors.SurfaceContainer.toArgb().argb,
                        surfaceContainerHigh = AppColors.SurfaceContainerHigh.toArgb().argb,
                        onSurface = AppColors.OnSurface.toArgb().argb,
                        onSurfaceVariant = AppColors.OnSurfaceVariant.toArgb().argb,
                        outline = AppColors.Outline.toArgb().argb
                    )

                    val tile = TileBuilders.Tile.Builder()
                        .setResourcesVersion(RESOURCES_VERSION)
                        .setTileTimeline(
                            TimelineBuilders.Timeline.fromLayoutElement(
                                materialScope(
                                    context = this@TrackingTileService,
                                    deviceConfiguration = requestParams.deviceConfiguration,
                                    allowDynamicTheme = false,
                                    defaultColorScheme = customColorScheme
                                ) {
                                    LayoutElementBuilders.Box.Builder()
                                        .addContent(
                                            circularProgressIndicator(
                                                staticProgress = todayProgress.progress
                                            )
                                        )
                                        .addContent(
                                            primaryLayout(
                                                titleSlot = {
                                                    text(
                                                        "RING".layoutString,
                                                        typography = Typography.LABEL_SMALL,
                                                        color = colorScheme.primary
                                                    )
                                                },
                                                mainSlot = {
                                                    LayoutElementBuilders.Column.Builder()
                                                        .addContent(
                                                            text(
                                                                timeStr.layoutString,
                                                                typography = Typography.DISPLAY_MEDIUM,
                                                                color = if (todayProgress.isGoalReached) colorScheme.tertiary else colorScheme.onSurface
                                                            )
                                                        )
                                                        .addContent(
                                                            text(
                                                                "$percentage %".layoutString,
                                                                typography = Typography.TITLE_SMALL,
                                                                color = if (todayProgress.isGoalReached) colorScheme.tertiary else colorScheme.onSurfaceVariant
                                                            )
                                                        )
                                                        .build()
                                                },
                                                bottomSlot = {
                                                    button(
                                                        onClick = ModifiersBuilders.Clickable.Builder()
                                                            .setId(ID_TOGGLE)
                                                            .setOnClick(ActionBuilders.LoadAction.Builder().build())
                                                            .build(),
                                                        labelContent = {
                                                            val lbl = when {
                                                                activeSession == null -> "DÉMARRER"
                                                                isTracking -> "PAUSE"
                                                                else -> "REPRENDRE"
                                                            }
                                                            text(lbl.layoutString)
                                                        },
                                                        iconContent = {
                                                            val iconId = when {
                                                                isTracking -> ID_PAUSE_ICON
                                                                else -> ID_PLAY_ICON
                                                            }
                                                            icon(iconId)
                                                        },
                                                        colors = if (isPaused) filledVariantButtonColors() else filledButtonColors()
                                                    )
                                                }
                                            )
                                        )
                                        .build()
                                }
                            )
                        ).build()
                    completer.set(tile)
                } catch (e: Exception) {
                    completer.setException(e)
                }
            }
            "TrackingTileRequest"
        }
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> {
        return CallbackToFutureAdapter.getFuture { completer ->
            completer.set(
                ResourceBuilders.Resources.Builder()
                    .setVersion(RESOURCES_VERSION)
                    .addIdToImageMapping(ID_PLAY_ICON, ResourceBuilders.ImageResource.Builder()
                        .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder()
                            .setResourceId(R.drawable.ic_play)
                            .build())
                        .build())
                    .addIdToImageMapping(ID_PAUSE_ICON, ResourceBuilders.ImageResource.Builder()
                        .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder()
                            .setResourceId(R.drawable.ic_pause)
                            .build())
                        .build())
                    .build()
            )
            "TrackingTileResourcesRequest"
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
    }

    companion object {
        private const val ID_TOGGLE = "toggle"
        private const val ID_PLAY_ICON = "ic_play"
        private const val ID_PAUSE_ICON = "ic_pause"
        private const val RESOURCES_VERSION = "17"
    }
}
