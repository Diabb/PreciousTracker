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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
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

/**
 * Cadran horloger périmétrique : graduations horaires physiques, repère d'objectif,
 * arc de progression et curseur de position. Bascule en filaire monochrome en mode Ambient.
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

    val extended = LocalPreciousColors.current
    val colorScheme = MaterialTheme.colorScheme
    val activeColor = when {
        isAmbient -> colorScheme.onSurface.copy(alpha = AMBIENT_ALPHA)
        isGoalReached -> extended.sage
        status == WearStatus.PAUSED -> extended.ochre
        else -> colorScheme.primary
    }
    val trackColor = if (isAmbient) {
        colorScheme.onSurface.copy(alpha = AMBIENT_TRACK_ALPHA)
    } else {
        extended.dialTrack
    }
    val inactiveTickColor = if (isAmbient) {
        colorScheme.onSurface.copy(alpha = AMBIENT_TRACK_ALPHA)
    } else {
        extended.dialTickInactive
    }
    val markerCenterColor = colorScheme.background

    Canvas(modifier = modifier.fillMaxSize()) {
        val strokeWidth = if (isAmbient) 1.5.dp.toPx() else 5.dp.toPx()
        val inset = 9.dp.toPx() + strokeWidth / 2f
        val diameter = size.minDimension - inset * 2f
        if (diameter <= 0f) return@Canvas

        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = diameter / 2f

        // Background track arc
        drawArc(
            color = trackColor,
            startAngle = DIAL_START_ANGLE,
            sweepAngle = DIAL_SWEEP_ANGLE,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )

        // Physical hourly tick marks nested just inside the bezel arc
        drawHourTicks(
            center = center,
            arcRadius = radius,
            strokeWidth = strokeWidth,
            goalHours = goalHours.coerceAtLeast(1),
            progress = animatedProgress,
            activeColor = activeColor,
            inactiveColor = inactiveTickColor,
            isAmbient = isAmbient,
        )

        // Active progress arc
        val sweep = DIAL_SWEEP_ANGLE * animatedProgress
        if (sweep > 0.5f) {
            drawArc(
                color = activeColor,
                startAngle = DIAL_START_ANGLE,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }

        // Tactile watch-hand position pip on the active tip (interactive mode only)
        val isInteractiveActive = !isAmbient && status != WearStatus.IDLE
        val isPartiallyFilled = animatedProgress > 0f && animatedProgress < 1f
        if (isInteractiveActive && isPartiallyFilled) {
            val tipRad = (DIAL_START_ANGLE + sweep) * DEG_TO_RAD
            val tip = Offset(
                x = center.x + radius * cos(tipRad),
                y = center.y + radius * sin(tipRad),
            )
            drawCircle(
                color = activeColor,
                radius = 4.5.dp.toPx(),
                center = tip,
            )
            drawCircle(
                color = markerCenterColor,
                radius = 1.75.dp.toPx(),
                center = tip,
            )
        }
    }
}

private fun DrawScope.drawHourTicks(
    center: Offset,
    arcRadius: Float,
    strokeWidth: Float,
    goalHours: Int,
    progress: Float,
    activeColor: Color,
    inactiveColor: Color,
    isAmbient: Boolean,
) {
    val tickOuter = arcRadius - strokeWidth / 2f - 2.5.dp.toPx()
    val minorLength = if (isAmbient) 2.5.dp.toPx() else 3.5.dp.toPx()
    val majorLength = if (isAmbient) 4.dp.toPx() else 6.dp.toPx()
    val tickStroke = if (isAmbient) 1.dp.toPx() else 1.25.dp.toPx()

    for (hour in 0..goalHours) {
        val fraction = hour.toFloat() / goalHours.toFloat()
        val angleRad = (DIAL_START_ANGLE + DIAL_SWEEP_ANGLE * fraction) * DEG_TO_RAD
        val isMajor = hour == 0 || hour == goalHours || (goalHours >= 10 && hour % 5 == 0)
        val length = if (isMajor) majorLength else minorLength
        val reached = fraction <= progress + 0.001f && progress > 0f
        val tickColor = if (reached) activeColor.copy(alpha = 0.85f) else inactiveColor

        val cosA = cos(angleRad)
        val sinA = sin(angleRad)
        drawLine(
            color = tickColor,
            start = Offset(center.x + (tickOuter - length) * cosA, center.y + (tickOuter - length) * sinA),
            end = Offset(center.x + tickOuter * cosA, center.y + tickOuter * sinA),
            strokeWidth = if (isMajor) tickStroke * 1.3f else tickStroke,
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
