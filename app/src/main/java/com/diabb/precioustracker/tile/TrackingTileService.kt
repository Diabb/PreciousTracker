package com.diabb.precioustracker.tile

import android.os.SystemClock

import androidx.compose.ui.graphics.toArgb
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material3.ButtonDefaults.filledButtonColors
import androidx.wear.protolayout.material3.ButtonDefaults.filledTonalButtonColors
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.circularProgressIndicator
import androidx.wear.protolayout.material3.icon
import androidx.wear.protolayout.material3.iconButton
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.primaryLayout
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.modifiers.LayoutModifier
import androidx.wear.protolayout.modifiers.contentDescription
import androidx.wear.protolayout.types.argb
import androidx.wear.protolayout.types.layoutString
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.diabb.precioustracker.R
import com.diabb.precioustracker.data.SessionStatus
import com.diabb.precioustracker.data.TrackingRepository
import com.diabb.precioustracker.domain.DurationFormatter
import com.diabb.precioustracker.domain.usecase.GetActiveWearDayProgressUseCase
import com.diabb.precioustracker.domain.usecase.ToggleTrackingUseCase
import com.diabb.precioustracker.presentation.theme.AppColors
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Service gérant la Tuile (Tile) interactive de Wear OS.
 * Affiche la progression actuelle et permet de lancer/mettre en pause le suivi.
 */
@AndroidEntryPoint
class TrackingTileService : TileService() {
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    @Inject lateinit var toggleTrackingUseCase: ToggleTrackingUseCase
    @Inject lateinit var getActiveWearDayProgressUseCase: GetActiveWearDayProgressUseCase
    @Inject lateinit var repository: TrackingRepository

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        return CallbackToFutureAdapter.getFuture { completer ->
            serviceScope.launch {
                runCatching {
                    val clickableId = requestParams.currentState.lastClickableId
                    if (clickableId == ID_TOGGLE && shouldHandleToggle()) {
                        toggleTrackingUseCase()
                    }

                    val wearDay = getActiveWearDayProgressUseCase.invokeOnce()
                    val activeSession = repository.getActiveSession()

                    val effectiveWear = wearDay?.effectiveWearMillis ?: 0L
                    val progress = wearDay?.progress ?: 0f
                    val isGoalReached = wearDay?.isGoalReached ?: false
                    val timeStr = DurationFormatter.formatHoursMinutes(effectiveWear)
                    val percentage = (progress * 100).toInt()
                    val isTracking = activeSession?.status == SessionStatus.TRACKING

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
                        outline = AppColors.Outline.toArgb().argb,
                    )

                    TileBuilders.Tile.Builder()
                        .setResourcesVersion(RESOURCES_VERSION)
                        // Rafraîchir la tuile toute les heures même sans interaction :
                        // évite un temps de port figé si l'utilisateur ne rouvre pas l'app.
                        .setFreshnessIntervalMillis(FRESHNESS_INTERVAL_MS)
                        .setTileTimeline(
                            TimelineBuilders.Timeline.fromLayoutElement(
                                materialScope(
                                    context = this@TrackingTileService,
                                    deviceConfiguration = requestParams.deviceConfiguration,
                                    allowDynamicTheme = true,
                                    defaultColorScheme = customColorScheme,
                                ) {
                                    val successColor = AppColors.Success.toArgb().argb
                                    val statusColor = if (isGoalReached) successColor else colorScheme.onSurface
                                    val percentColor = if (isGoalReached) successColor else colorScheme.onSurfaceVariant
                                    LayoutElementBuilders.Box.Builder()
                                        .addContent(circularProgressIndicator(staticProgress = progress))
                                        .addContent(
                                            primaryLayout(
                                                titleSlot = {
                                                    text(
                                                        getString(R.string.tile_title).layoutString,
                                                        typography = Typography.LABEL_SMALL,
                                                        color = colorScheme.primary,
                                                    )
                                                },
                                                mainSlot = {
                                                    LayoutElementBuilders.Column.Builder()
                                                        .addContent(text(timeStr.layoutString, typography = Typography.DISPLAY_MEDIUM, color = statusColor))
                                                        .addContent(
                                                            text(
                                                                "$percentage %".layoutString,
                                                                typography = Typography.TITLE_SMALL,
                                                                color = percentColor,
                                                            ),
                                                        )
                                                        .build()
                                                },
                                                bottomSlot = {
                                                    val a11yLabel = when {
                                                        activeSession == null -> getString(R.string.tile_a11y_start)
                                                        isTracking -> getString(R.string.tile_a11y_pause)
                                                        else -> getString(R.string.tile_a11y_resume)
                                                    }
                                                    iconButton(
                                                        onClick = ModifiersBuilders.Clickable.Builder()
                                                            .setId(ID_TOGGLE)
                                                            .setOnClick(ActionBuilders.LoadAction.Builder().build())
                                                            .build(),
                                                        iconContent = { icon(if (isTracking) ID_PAUSE_ICON else ID_PLAY_ICON) },
                                                        colors = if (isTracking) filledTonalButtonColors() else filledButtonColors(),
                                                        modifier = LayoutModifier.contentDescription(a11yLabel),
                                                    )
                                                },
                                            )
                                        ).build()
                                }
                            )
                        ).build()
                }.onSuccess { tile ->
                    completer.set(tile)
                }.onFailure { exception ->
                    Timber.e(exception, "Error handling Tile request")
                    completer.setException(exception)
                }
            }
            "TrackingTileRequest"
        }
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> {
        return CallbackToFutureAdapter.getFuture { completer ->
            completer.set(
                ResourceBuilders.Resources.Builder()
                    .setVersion(RESOURCES_VERSION)
                    .addIdToImageMapping(
                        ID_PLAY_ICON,
                        ResourceBuilders.ImageResource.Builder()
                            .setAndroidResourceByResId(
                                ResourceBuilders.AndroidImageResourceByResId.Builder()
                                    .setResourceId(R.drawable.ic_play)
                                    .build(),
                            ).build(),
                    )
                    .addIdToImageMapping(
                        ID_PAUSE_ICON,
                        ResourceBuilders.ImageResource.Builder()
                            .setAndroidResourceByResId(
                                ResourceBuilders.AndroidImageResourceByResId.Builder()
                                    .setResourceId(R.drawable.ic_pause)
                                    .build(),
                            ).build(),
                    )
                    .build(),
            )
            "TrackingTileResourcesRequest"
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
    }

    /**
     * Anti-rebond : le toggle n'est exécuté qu'une fois par clic. Si le système
     * relance onTileRequest avec le même lastClickableId (perte de visibilité,
     * refresh), le dernier clic déjà traité n'est pas rejoué.
     */
    private var lastHandledToggleClickAt: Long = 0L

    private fun shouldHandleToggle(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - lastHandledToggleClickAt < TOGGLE_DEBOUNCE_MS) return false
        lastHandledToggleClickAt = now
        return true
    }

    companion object {
        private const val TOGGLE_DEBOUNCE_MS = 2_000L
        private const val ID_TOGGLE = "toggle"
        private const val ID_PLAY_ICON = "ic_play"
        private const val ID_PAUSE_ICON = "ic_pause"
        private const val RESOURCES_VERSION = "19"
        private const val FRESHNESS_INTERVAL_MS = 60L * 60 * 1000 // 1 h
    }
}
