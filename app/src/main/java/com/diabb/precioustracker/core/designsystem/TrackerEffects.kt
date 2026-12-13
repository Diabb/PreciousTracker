package com.diabb.precioustracker.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.diabb.precioustracker.feature.TrackerTestTags
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val RING_START_ANGLE_DEG = 130f
private const val RING_SWEEP_ANGLE_DEG = 280f
private const val RING_RADIUS_RATIO = 0.41f

private const val EMBER_COUNT = 22
private const val EMBER_SEED = 42
private const val EMBER_DURATION_MS = 1_650
private const val EMBER_INWARD_TRAVEL_DP = 28f
private const val EMBER_TANGENTIAL_DRIFT_DP = 10f
private const val EMBER_RISE_DP = 8f
private const val EMBER_BASE_RADIUS_DP = 3.0f
private const val EMBER_GLOW_RADIUS_MULTIPLIER = 2.1f
private const val EMBER_GLOW_ALPHA_SCALE = 0.28f
private const val EMBER_CORE_ALPHA_SCALE = 0.95f

private const val HALO_PHASE_END = 0.42f
private const val HALO_PEAK_ALPHA = 0.65f
private const val HALO_STROKE_DP = 10f

private const val WAVE_PHASE_END = 0.50f
private const val WAVE_INWARD_DP = 16f
private const val WAVE_PEAK_ALPHA = 0.55f
private const val WAVE_STROKE_DP = 2.5f

private const val PAUSE_BREATHE_HALF_CYCLE_MS = 1_350
private const val PAUSE_BREATHE_SCALE_MIN = 0.965f
private const val PAUSE_BREATHE_ALPHA_MIN = 0.48f

private val EMBER_GOLD = Color(0xFFFFE5A0)
private val EMBER_AMBER = Color(0xFFFFA033)
private val EMBER_FORGE = Color(0xFFE85D1A)

@Immutable
private data class EmberParticle(
    val angleDeg: Float,
    val speedFactor: Float,
    val tangentialSign: Float,
    val radiusDp: Float,
    val delayFraction: Float,
    val color: Color,
)

private val ForgedEmbers: List<EmberParticle> = buildList(EMBER_COUNT) {
    val rng = Random(EMBER_SEED)
    val palette = arrayOf(EMBER_GOLD, EMBER_AMBER, EMBER_FORGE)
    val stepDeg = RING_SWEEP_ANGLE_DEG / EMBER_COUNT
    for (index in 0 until EMBER_COUNT) {
        val jitter = (rng.nextFloat() - 0.5f) * stepDeg * 0.6f
        add(
            EmberParticle(
                angleDeg = RING_START_ANGLE_DEG + (index + 0.5f) * stepDeg + jitter,
                speedFactor = 0.60f + rng.nextFloat() * 0.65f,
                tangentialSign = if (index % 2 == 0) 1f else -1f,
                radiusDp = EMBER_BASE_RADIUS_DP * (0.7f + rng.nextFloat() * 0.6f),
                delayFraction = rng.nextFloat() * 0.24f,
                color = palette[index % palette.size],
            ),
        )
    }
}

/**
 * Remembers the breathing animation phase (0..1) while PAUSED on an active screen.
 * Allocates zero animations in Ambient mode, reduced-motion mode, or non-paused states.
 */
@Composable
fun rememberPauseBreathingPhase(isPaused: Boolean, isAmbient: Boolean, reducedMotion: Boolean): State<Float>? {
    if (!isPaused || isAmbient || reducedMotion) return null

    val transition = rememberInfiniteTransition(label = "pause_breathe")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = PAUSE_BREATHE_HALF_CYCLE_MS, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pause_breathe_phase",
    )
}

/**
 * Draw-phase breathing modifier for the ring while PAUSED, reading [phase] inside [graphicsLayer].
 */
fun Modifier.pauseBreathing(phase: State<Float>?): Modifier {
    if (phase == null) return this
    return graphicsLayer {
        val t = phase.value
        val scale = 1f - (1f - PAUSE_BREATHE_SCALE_MIN) * t
        scaleX = scale
        scaleY = scale
        alpha = 1f - (1f - PAUSE_BREATHE_ALPHA_MIN) * t
    }
}

/**
 * One-shot forged-ring celebration overlay (golden arc halo, inward shockwave, and 22 warm embers)
 * played once on a real false->true goal transition, then completely unmounted.
 */
@Composable
fun GoalForgedEffectOverlay(triggerKey: Int, reducedMotion: Boolean, modifier: Modifier = Modifier) {
    var active by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(triggerKey, reducedMotion) {
        if (triggerKey <= 0 || reducedMotion) {
            active = false
            return@LaunchedEffect
        }
        active = true
        progress.snapTo(0f)
        try {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = EMBER_DURATION_MS, easing = LinearEasing),
            )
        } finally {
            active = false
        }
    }

    if (!active) return

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag(TrackerTestTags.GOAL_FORGED_OVERLAY),
    ) {
        drawGoalForgedFrame(progress = progress.value)
    }
}

private fun DrawScope.drawGoalForgedFrame(progress: Float) {
    val minDim = minOf(size.width, size.height)
    if (minDim <= 0f) return
    val centerX = size.width / 2f
    val centerY = size.height / 2f
    val ringRadius = minDim * RING_RADIUS_RATIO

    drawHaloArc(progress, centerX, centerY, ringRadius)
    drawInwardWave(progress, centerX, centerY, ringRadius)
    drawEmbers(progress, centerX, centerY, ringRadius)
}

private fun DrawScope.drawHaloArc(progress: Float, centerX: Float, centerY: Float, ringRadius: Float) {
    if (progress >= HALO_PHASE_END) return
    val haloNorm = progress / HALO_PHASE_END
    val haloAlpha = sin(haloNorm * Math.PI).toFloat().coerceIn(0f, 1f) * HALO_PEAK_ALPHA
    if (haloAlpha <= 0f) return
    val arcSize = ringRadius * 2f
    drawArc(
        color = EMBER_GOLD.copy(alpha = haloAlpha),
        startAngle = RING_START_ANGLE_DEG,
        sweepAngle = RING_SWEEP_ANGLE_DEG,
        useCenter = false,
        topLeft = Offset(centerX - ringRadius, centerY - ringRadius),
        size = Size(arcSize, arcSize),
        style = Stroke(width = HALO_STROKE_DP.dp.toPx(), cap = StrokeCap.Round),
        blendMode = BlendMode.Plus,
    )
}

private fun DrawScope.drawInwardWave(progress: Float, centerX: Float, centerY: Float, ringRadius: Float) {
    if (progress >= WAVE_PHASE_END) return
    val waveNorm = progress / WAVE_PHASE_END
    val eased = 1f - (1f - waveNorm) * (1f - waveNorm)
    val waveAlpha = (1f - waveNorm) * WAVE_PEAK_ALPHA
    val waveRadius = (ringRadius - eased * WAVE_INWARD_DP.dp.toPx()).coerceAtLeast(1f)
    val arcSize = waveRadius * 2f
    drawArc(
        color = EMBER_AMBER.copy(alpha = waveAlpha),
        startAngle = RING_START_ANGLE_DEG,
        sweepAngle = RING_SWEEP_ANGLE_DEG,
        useCenter = false,
        topLeft = Offset(centerX - waveRadius, centerY - waveRadius),
        size = Size(arcSize, arcSize),
        style = Stroke(width = WAVE_STROKE_DP.dp.toPx(), cap = StrokeCap.Round),
        blendMode = BlendMode.Plus,
    )
}

private fun DrawScope.drawEmbers(progress: Float, centerX: Float, centerY: Float, ringRadius: Float) {
    val inwardPx = EMBER_INWARD_TRAVEL_DP.dp.toPx()
    val tangentialPx = EMBER_TANGENTIAL_DRIFT_DP.dp.toPx()
    val risePx = EMBER_RISE_DP.dp.toPx()

    ForgedEmbers.forEach { ember ->
        val span = (1f - ember.delayFraction).coerceAtLeast(0.01f)
        val local = ((progress - ember.delayFraction) / span).coerceIn(0f, 1f)
        if (local <= 0f || local >= 1f) return@forEach

        val eased = 1f - (1f - local) * (1f - local)
        val angleRad = Math.toRadians(ember.angleDeg.toDouble())
        val cosA = cos(angleRad).toFloat()
        val sinA = sin(angleRad).toFloat()

        // Drift inward from the 280° ring so embers stay fully visible inside the circular watch screen.
        val dist = ringRadius - eased * inwardPx * ember.speedFactor
        val tangent = eased * tangentialPx * ember.tangentialSign
        val x = centerX + cosA * dist - sinA * tangent
        val y = centerY + sinA * dist + cosA * tangent - eased * risePx
        val fade = (1f - local) * (1f - local)
        val coreRadiusPx = ember.radiusDp.dp.toPx() * (1f - local * 0.4f)
        val center = Offset(x, y)

        drawCircle(
            color = ember.color.copy(alpha = fade * EMBER_GLOW_ALPHA_SCALE),
            radius = coreRadiusPx * EMBER_GLOW_RADIUS_MULTIPLIER,
            center = center,
            blendMode = BlendMode.Plus,
        )
        drawCircle(
            color = ember.color.copy(alpha = fade * EMBER_CORE_ALPHA_SCALE),
            radius = coreRadiusPx,
            center = center,
            blendMode = BlendMode.Plus,
        )
    }
}
