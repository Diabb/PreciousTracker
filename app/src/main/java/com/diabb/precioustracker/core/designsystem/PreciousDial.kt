package com.diabb.precioustracker.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import com.diabb.precioustracker.core.domain.WearStatus
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val DIAL_START_ANGLE = 145f
private const val DIAL_SWEEP_ANGLE = 250f
private const val AMBIENT_ALPHA = 0.55f
private const val AMBIENT_TRACK_ALPHA = 0.22f
private const val DEG_TO_RAD = (PI / 180.0).toFloat()

private data class DialPalette(
    val start: Color,
    val active: Color,
    val tip: Color,
    val glow: Color,
    val track: Color,
    val inactiveTick: Color,
    val markerCore: Color,
    val useGradient: Boolean,
)

/**
 * Cadran « Anneau Forgé » : bandeau métallique périmétrique à double filet,
 * gravures calligraphiques obliques qui s'éveillent au passage de la chaleur,
 * dégradé or fondu → braise dorée (ou éclat sauge Lothlórien à l'objectif)
 * et bascule filaire monochrome en mode Ambient.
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
    val animatedProgress by animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = if (isAmbient || reducedMotion) snap() else PreciousMotion.dialSpec(),
        label = "dial_progress",
    )

    val palette = resolveDialPalette(
        colorScheme = MaterialTheme.colorScheme,
        extended = LocalPreciousColors.current,
        status = status,
        isGoalReached = isGoalReached,
        isAmbient = isAmbient,
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val strokeWidth = if (isAmbient) 1.5.dp.toPx() else 5.5.dp.toPx()
        val inset = 9.dp.toPx() + strokeWidth / 2f
        val diameter = size.minDimension - inset * 2f
        if (diameter <= 0f) return@Canvas

        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = diameter / 2f

        drawRingTrack(topLeft, arcSize, diameter, strokeWidth, palette, isAmbient)

        if (isAmbient) {
            drawAmbientTicks(
                center = center,
                arcRadius = radius,
                strokeWidth = strokeWidth,
                goalHours = goalHours.coerceAtLeast(1),
                progress = animatedProgress,
                awakenedColor = palette.tip,
                inactiveColor = palette.inactiveTick,
            )
        } else {
            drawOuterHourNotches(
                center = center,
                arcRadius = radius,
                strokeWidth = strokeWidth,
                goalHours = goalHours.coerceAtLeast(1),
                progress = animatedProgress,
                awakenedColor = palette.tip,
                inactiveColor = palette.inactiveTick,
            )
            drawElvishRingInscription(
                center = center,
                glyphRadius = radius - strokeWidth / 2f - 6.8.dp.toPx(),
                startAngleDeg = DIAL_START_ANGLE,
                sweepAngleDeg = DIAL_SWEEP_ANGLE,
                progress = animatedProgress,
                awakenedColor = palette.tip,
                fireGlowColor = palette.glow,
                dormantColor = palette.inactiveTick.copy(alpha = 0.62f),
            )
        }

        val sweep = DIAL_SWEEP_ANGLE * animatedProgress
        if (sweep > 0.5f) {
            drawForgedArc(topLeft, arcSize, center, sweep, strokeWidth, palette, isAmbient)
        }

        val isInteractiveActive = !isAmbient && status != WearStatus.IDLE
        val isPartiallyFilled = animatedProgress > 0f && animatedProgress < 1f
        if (isInteractiveActive && isPartiallyFilled) {
            drawLeadingTip(center, radius, sweep, palette)
        }
    }
}

private fun resolveDialPalette(
    colorScheme: ColorScheme,
    extended: PreciousExtendedColors,
    status: WearStatus,
    isGoalReached: Boolean,
    isAmbient: Boolean,
): DialPalette = when {
    isAmbient -> {
        val mono = colorScheme.onSurface.copy(alpha = AMBIENT_ALPHA)
        val monoTrack = colorScheme.onSurface.copy(alpha = AMBIENT_TRACK_ALPHA)
        DialPalette(
            start = mono,
            active = mono,
            tip = mono,
            glow = Color.Transparent,
            track = monoTrack,
            inactiveTick = monoTrack,
            markerCore = colorScheme.background,
            useGradient = false,
        )
    }
    isGoalReached -> DialPalette(
        start = extended.sageDeep,
        active = extended.sage,
        tip = extended.sageBright,
        glow = extended.sageGlow,
        track = extended.dialTrack,
        inactiveTick = extended.dialTickInactive,
        markerCore = colorScheme.background,
        useGradient = true,
    )
    status == WearStatus.PAUSED -> DialPalette(
        start = extended.ochre,
        active = extended.ochre,
        tip = extended.ochre,
        glow = Color.Transparent,
        track = extended.dialTrack,
        inactiveTick = extended.dialTickInactive,
        markerCore = colorScheme.background,
        useGradient = false,
    )
    else -> DialPalette(
        start = extended.goldDeep,
        active = colorScheme.primary,
        tip = extended.emberGold,
        glow = extended.forgeGlow,
        track = extended.dialTrack,
        inactiveTick = extended.dialTickInactive,
        markerCore = colorScheme.background,
        useGradient = true,
    )
}

private fun DrawScope.drawRingTrack(
    topLeft: Offset,
    arcSize: Size,
    diameter: Float,
    strokeWidth: Float,
    palette: DialPalette,
    isAmbient: Boolean,
) {
    drawArc(
        color = palette.track,
        startAngle = DIAL_START_ANGLE,
        sweepAngle = DIAL_SWEEP_ANGLE,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
    )
    if (!isAmbient) {
        val rimOffset = strokeWidth / 2f + 1.dp.toPx()
        val rimDiameter = diameter + rimOffset * 2f
        drawArc(
            color = palette.inactiveTick.copy(alpha = 0.55f),
            startAngle = DIAL_START_ANGLE,
            sweepAngle = DIAL_SWEEP_ANGLE,
            useCenter = false,
            topLeft = Offset((size.width - rimDiameter) / 2f, (size.height - rimDiameter) / 2f),
            size = Size(rimDiameter, rimDiameter),
            style = Stroke(width = 0.85.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawForgedArc(
    topLeft: Offset,
    arcSize: Size,
    center: Offset,
    sweep: Float,
    strokeWidth: Float,
    palette: DialPalette,
    isAmbient: Boolean,
) {
    if (!isAmbient && palette.glow != Color.Transparent) {
        drawArc(
            color = palette.glow,
            startAngle = DIAL_START_ANGLE,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth * 2.1f, cap = StrokeCap.Round),
        )
    }
    if (!palette.useGradient) {
        drawArc(
            color = palette.active,
            startAngle = DIAL_START_ANGLE,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
        return
    }
    val sweepFraction = (sweep / 360f).coerceIn(0.02f, 0.98f)
    val arcBrush = Brush.sweepGradient(
        0.0f to palette.start,
        (sweepFraction * 0.62f) to palette.active,
        sweepFraction to palette.tip,
        1.0f to palette.start,
        center = center,
    )
    rotate(degrees = DIAL_START_ANGLE, pivot = center) {
        drawArc(
            brush = arcBrush,
            startAngle = 0f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawLeadingTip(
    center: Offset,
    radius: Float,
    sweep: Float,
    palette: DialPalette,
) {
    val tipRad = (DIAL_START_ANGLE + sweep) * DEG_TO_RAD
    val tip = Offset(
        x = center.x + radius * cos(tipRad),
        y = center.y + radius * sin(tipRad),
    )
    if (palette.glow != Color.Transparent) {
        drawCircle(
            color = palette.glow,
            radius = 7.5.dp.toPx(),
            center = tip,
        )
    }
    drawCircle(
        color = palette.tip,
        radius = 4.2.dp.toPx(),
        center = tip,
    )
    drawCircle(
        color = palette.markerCore,
        radius = 1.6.dp.toPx(),
        center = tip,
    )
}

private fun DrawScope.drawOuterHourNotches(
    center: Offset,
    arcRadius: Float,
    strokeWidth: Float,
    goalHours: Int,
    progress: Float,
    awakenedColor: Color,
    inactiveColor: Color,
) {
    val notchRadius = arcRadius + strokeWidth / 2f + 2.5.dp.toPx()
    for (hour in 0..goalHours) {
        val isMajor = hour == 0 || hour == goalHours || (goalHours >= 10 && hour % 5 == 0)
        val fraction = hour.toFloat() / goalHours.toFloat()
        val angleRad = (DIAL_START_ANGLE + DIAL_SWEEP_ANGLE * fraction) * DEG_TO_RAD
        val reached = fraction <= progress + 0.001f && progress > 0f
        val dotColor = if (reached) awakenedColor.copy(alpha = 0.9f) else inactiveColor
        drawCircle(
            color = dotColor,
            radius = if (isMajor) 1.35.dp.toPx() else 0.75.dp.toPx(),
            center = Offset(
                x = center.x + notchRadius * cos(angleRad),
                y = center.y + notchRadius * sin(angleRad),
            ),
        )
    }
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
        val angleRad = (DIAL_START_ANGLE + DIAL_SWEEP_ANGLE * fraction) * DEG_TO_RAD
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
