package com.diabb.precioustracker.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.core.domain.WearStatus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val AMBIENT_START_ANGLE = 138f
private const val AMBIENT_SWEEP_ANGLE = 264f
private const val AMBIENT_ALPHA = 0.55f
private const val AMBIENT_TRACK_ALPHA = 0.22f
private const val DEG_TO_RAD = (PI / 180.0).toFloat()
private const val PROGRESS_QUANTIZATION = 500f

private class DialLayerCacheKey {
    var width: Float = -1f
    var height: Float = -1f
    var isAmbient: Boolean = false
    var goalHours: Int = -1
    var palette: RuneFirePalette? = null
    var quantizedProgress: Int = -1

    fun matches(
        size: Size,
        ambient: Boolean,
        goal: Int,
        runePalette: RuneFirePalette,
        qProgress: Int,
    ): Boolean = width == size.width &&
        height == size.height &&
        isAmbient == ambient &&
        goalHours == goal &&
        palette == runePalette &&
        quantizedProgress == qProgress

    fun update(
        size: Size,
        ambient: Boolean,
        goal: Int,
        runePalette: RuneFirePalette,
        qProgress: Int,
    ) {
        width = size.width
        height = size.height
        isAmbient = ambient
        goalHours = goal
        palette = runePalette
        quantizedProgress = qProgress
    }
}

/**
 * Cadran « Runes de l'Anneau » : aucune barre classique — l'inscription elfique
 * courbée forme directement le cercle périmétrique et s'embrase progressivement en or
 * incandescent (ou en éclat sauge Lothlórien à l'objectif) au fil du temps de port.
 *
 * Optimisé GPU : les 32 glyphes sont pré-transformés une fois par taille dans
 * [drawWithCache] et enregistrés dans un `GraphicsLayer` matériel ; durant les gestes
 * de balayage du pager, un seul `drawLayer` est exécuté par frame.
 */
@Composable
fun PreciousDial(
    progress: Float,
    goalHours: Int,
    status: WearStatus,
    isGoalReached: Boolean,
    isAmbient: Boolean,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    val clampedProgress = progress.coerceIn(0f, 1f)
    // Kept as State<Float> so animation ticks only invalidate the Draw phase, never Composition.
    val animatedProgressState = animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = if (isAmbient || reducedMotion) snap() else PreciousMotion.dialSpec(),
        label = "dial_progress",
    )

    val colorScheme = MaterialTheme.colorScheme
    val extended = LocalPreciousColors.current
    val runePalette = remember(colorScheme.primary, extended, status, isGoalReached) {
        resolveRuneFirePalette(
            colorScheme = colorScheme,
            extended = extended,
            status = status,
            isGoalReached = isGoalReached,
        )
    }

    val dialLayer = rememberGraphicsLayer()
    val layerCacheKey = remember { DialLayerCacheKey() }
    val safeGoalHours = goalHours.coerceAtLeast(1)

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val minDim = size.minDimension
                val center = Offset(size.width / 2f, size.height / 2f)
                val glyphRadius = (minDim / 2f) - 11.5.dp.toPx()
                val cachedRing = if (glyphRadius > 0f) {
                    buildCachedElvishRing(center = center, glyphRadius = glyphRadius)
                } else {
                    null
                }

                onDrawBehind {
                    if (minDim <= 0f) return@onDrawBehind
                    val currentProgress = animatedProgressState.value
                    val qProgress = (currentProgress * PROGRESS_QUANTIZATION).roundToInt()

                    if (!layerCacheKey.matches(size, isAmbient, safeGoalHours, runePalette, qProgress)) {
                        dialLayer.record {
                            if (isAmbient) {
                                drawAmbientRing(
                                    center = center,
                                    minDim = minDim,
                                    goalHours = safeGoalHours,
                                    progress = currentProgress,
                                    colorScheme = colorScheme,
                                )
                            } else if (cachedRing != null) {
                                drawCachedElvishRing(
                                    ring = cachedRing,
                                    progress = currentProgress,
                                    palette = runePalette,
                                )
                            }
                        }
                        layerCacheKey.update(size, isAmbient, safeGoalHours, runePalette, qProgress)
                    }
                    drawLayer(dialLayer)
                }
            },
    )
}

private fun resolveRuneFirePalette(
    colorScheme: ColorScheme,
    extended: PreciousExtendedColors,
    status: WearStatus,
    isGoalReached: Boolean,
): RuneFirePalette = when {
    isGoalReached -> RuneFirePalette(
        dormant = extended.dormantRune,
        core = extended.sageCore,
        innerFire = extended.sage,
        outerBloom = extended.sageDeep,
        hasFireGlow = true,
    )
    status == WearStatus.PAUSED -> RuneFirePalette(
        dormant = extended.dormantRune,
        core = extended.ochre,
        innerFire = extended.goldDeep,
        outerBloom = extended.goldDeep,
        hasFireGlow = false,
    )
    else -> RuneFirePalette(
        dormant = extended.dormantRune,
        core = extended.emberCore,
        innerFire = colorScheme.primary,
        outerBloom = extended.moltenEmber,
        hasFireGlow = true,
    )
}

private fun DrawScope.drawAmbientRing(
    center: Offset,
    minDim: Float,
    goalHours: Int,
    progress: Float,
    colorScheme: ColorScheme,
) {
    val strokeWidth = 1.5.dp.toPx()
    val inset = 10.dp.toPx() + strokeWidth / 2f
    val diameter = minDim - inset * 2f
    if (diameter <= 0f) return

    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
    val arcSize = Size(diameter, diameter)
    val mono = colorScheme.onSurface.copy(alpha = AMBIENT_ALPHA)
    val monoTrack = colorScheme.onSurface.copy(alpha = AMBIENT_TRACK_ALPHA)

    drawArc(
        color = monoTrack,
        startAngle = AMBIENT_START_ANGLE,
        sweepAngle = AMBIENT_SWEEP_ANGLE,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
    )

    val sweep = AMBIENT_SWEEP_ANGLE * progress
    if (sweep > 0.5f) {
        drawArc(
            color = mono,
            startAngle = AMBIENT_START_ANGLE,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
    }

    drawAmbientTicks(
        center = center,
        arcRadius = diameter / 2f,
        strokeWidth = strokeWidth,
        goalHours = goalHours,
        progress = progress,
        awakenedColor = mono,
        inactiveColor = monoTrack,
    )
}

private fun DrawScope.drawAmbientTicks(
    center: Offset,
    arcRadius: Float,
    strokeWidth: Float,
    goalHours: Int,
    progress: Float,
    awakenedColor: Color,
    inactiveColor: Color,
) {
    val tickOuter = arcRadius - strokeWidth / 2f - 2.5.dp.toPx()
    val minorLength = 2.5.dp.toPx()
    val majorLength = 4.dp.toPx()
    val tickStroke = 1.dp.toPx()

    for (hour in 0..goalHours) {
        val fraction = hour.toFloat() / goalHours.toFloat()
        val angleRad = (AMBIENT_START_ANGLE + AMBIENT_SWEEP_ANGLE * fraction) * DEG_TO_RAD
        val isMajor = hour == 0 || hour == goalHours || (goalHours >= 10 && hour % 5 == 0)
        val length = if (isMajor) majorLength else minorLength
        val reached = fraction <= progress + 0.001f && progress > 0f
        val tickColor = if (reached) awakenedColor else inactiveColor
        val cosA = cos(angleRad)
        val sinA = sin(angleRad)
        drawLine(
            color = tickColor,
            start = Offset(center.x + (tickOuter - length) * cosA, center.y + (tickOuter - length) * sinA),
            end = Offset(center.x + tickOuter * cosA, center.y + tickOuter * sinA),
            strokeWidth = if (isMajor) tickStroke * 1.25f else tickStroke,
            cap = StrokeCap.Round,
        )
    }
}

@WearPreviewDevices
@Composable
private fun PreciousDialActivePreview() {
    PreciousTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            PreciousDial(
                progress = 0.58f,
                goalHours = 15,
                status = WearStatus.WEARING,
                isGoalReached = false,
                isAmbient = false,
            )
            Text(
                text = "08:42",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

@WearPreviewDevices
@Composable
private fun PreciousDialGoalReachedPreview() {
    PreciousTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            PreciousDial(
                progress = 1f,
                goalHours = 15,
                status = WearStatus.WEARING,
                isGoalReached = true,
                isAmbient = false,
            )
            Text(
                text = "15:04",
                style = MaterialTheme.typography.displayLarge,
                color = LocalPreciousColors.current.sage,
            )
        }
    }
}
