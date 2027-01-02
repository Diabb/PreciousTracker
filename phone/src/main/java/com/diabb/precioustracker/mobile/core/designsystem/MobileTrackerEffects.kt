package com.diabb.precioustracker.mobile.core.designsystem

import android.provider.Settings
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val FULL_CIRCLE_DEG = 360f
private const val RING_RADIUS_RATIO = 0.42f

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

private val LIGHT_EMBER_BRONZE = Color(0xFFB86600)
private val LIGHT_EMBER_COPPER = Color(0xFFC47600)
private val LIGHT_EMBER_RUST = Color(0xFF9E5E00)

@Immutable
private data class MobileEmberParticle(
    val angleDeg: Float,
    val speedFactor: Float,
    val tangentialSign: Float,
    val radiusDp: Float,
    val delayFraction: Float,
    val color: Color,
    val lightColor: Color,
)

private val MobileForgedEmbers: List<MobileEmberParticle> = buildList(EMBER_COUNT) {
    val rng = Random(EMBER_SEED)
    val palette = arrayOf(EMBER_GOLD, EMBER_AMBER, EMBER_FORGE)
    val lightPalette = arrayOf(LIGHT_EMBER_BRONZE, LIGHT_EMBER_COPPER, LIGHT_EMBER_RUST)
    val stepDeg = FULL_CIRCLE_DEG / EMBER_COUNT
    for (index in 0 until EMBER_COUNT) {
        val jitter = (rng.nextFloat() - 0.5f) * stepDeg * 0.6f
        add(
            MobileEmberParticle(
                angleDeg = (index + 0.5f) * stepDeg + jitter,
                speedFactor = 0.60f + rng.nextFloat() * 0.65f,
                tangentialSign = if (index % 2 == 0) 1f else -1f,
                radiusDp = EMBER_BASE_RADIUS_DP * (0.7f + rng.nextFloat() * 0.6f),
                delayFraction = rng.nextFloat() * 0.24f,
                color = palette[index % palette.size],
                lightColor = lightPalette[index % lightPalette.size],
            ),
        )
    }
}

@Composable
fun rememberMobileReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

@Composable
fun rememberMobilePauseBreathingPhase(isPaused: Boolean, reducedMotion: Boolean): State<Float>? {
    if (!isPaused || reducedMotion) return null

    val transition = rememberInfiniteTransition(label = "mobile_pause_breathe")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = PAUSE_BREATHE_HALF_CYCLE_MS, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mobile_pause_breathe_phase",
    )
}

fun Modifier.mobilePauseBreathing(phase: State<Float>?): Modifier {
    if (phase == null) return this
    return graphicsLayer {
        val t = phase.value
        val scale = 1f - (1f - PAUSE_BREATHE_SCALE_MIN) * t
        scaleX = scale
        scaleY = scale
        alpha = 1f - (1f - PAUSE_BREATHE_ALPHA_MIN) * t
    }
}

@Composable
fun MobileGoalForgedEffectOverlay(triggerKey: Int, reducedMotion: Boolean, modifier: Modifier = Modifier) {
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

    val isDark = LocalPreciousMobilePalette.current.isDark

    Canvas(modifier = modifier.fillMaxSize()) {
        val minDim = minOf(size.width, size.height)
        if (minDim <= 0f) return@Canvas
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val ringRadius = minDim * RING_RADIUS_RATIO

        drawMobileHaloCircle(progress.value, centerX, centerY, ringRadius, isDark)
        drawMobileInwardWave(progress.value, centerX, centerY, ringRadius, isDark)
        drawMobileEmbers(progress.value, centerX, centerY, ringRadius, isDark)
    }
}

private fun DrawScope.drawMobileHaloCircle(progress: Float, centerX: Float, centerY: Float, ringRadius: Float, isDark: Boolean) {
    if (progress >= HALO_PHASE_END) return
    val haloNorm = progress / HALO_PHASE_END
    val haloAlpha = sin(haloNorm * Math.PI).toFloat().coerceIn(0f, 1f) * HALO_PEAK_ALPHA
    if (haloAlpha <= 0f) return
    val diameter = ringRadius * 2f
    drawArc(
        color = (if (isDark) EMBER_GOLD else LIGHT_EMBER_BRONZE).copy(alpha = haloAlpha),
        startAngle = 0f,
        sweepAngle = FULL_CIRCLE_DEG,
        useCenter = false,
        topLeft = Offset(centerX - ringRadius, centerY - ringRadius),
        size = Size(diameter, diameter),
        style = Stroke(width = HALO_STROKE_DP.dp.toPx(), cap = StrokeCap.Round),
        blendMode = if (isDark) BlendMode.Plus else BlendMode.SrcOver,
    )
}

private fun DrawScope.drawMobileInwardWave(progress: Float, centerX: Float, centerY: Float, ringRadius: Float, isDark: Boolean) {
    if (progress >= WAVE_PHASE_END) return
    val waveNorm = progress / WAVE_PHASE_END
    val eased = 1f - (1f - waveNorm) * (1f - waveNorm)
    val waveAlpha = (1f - waveNorm) * WAVE_PEAK_ALPHA
    val waveRadius = (ringRadius - eased * WAVE_INWARD_DP.dp.toPx()).coerceAtLeast(1f)
    val diameter = waveRadius * 2f
    drawArc(
        color = (if (isDark) EMBER_AMBER else LIGHT_EMBER_COPPER).copy(alpha = waveAlpha),
        startAngle = 0f,
        sweepAngle = FULL_CIRCLE_DEG,
        useCenter = false,
        topLeft = Offset(centerX - waveRadius, centerY - waveRadius),
        size = Size(diameter, diameter),
        style = Stroke(width = WAVE_STROKE_DP.dp.toPx(), cap = StrokeCap.Round),
        blendMode = if (isDark) BlendMode.Plus else BlendMode.SrcOver,
    )
}

private fun DrawScope.drawMobileEmbers(progress: Float, centerX: Float, centerY: Float, ringRadius: Float, isDark: Boolean) {
    val inwardPx = EMBER_INWARD_TRAVEL_DP.dp.toPx()
    val tangentialPx = EMBER_TANGENTIAL_DRIFT_DP.dp.toPx()
    val risePx = EMBER_RISE_DP.dp.toPx()
    val blendMode = if (isDark) BlendMode.Plus else BlendMode.SrcOver

    MobileForgedEmbers.forEach { ember ->
        val span = (1f - ember.delayFraction).coerceAtLeast(0.01f)
        val local = ((progress - ember.delayFraction) / span).coerceIn(0f, 1f)
        if (local <= 0f || local >= 1f) return@forEach

        val eased = 1f - (1f - local) * (1f - local)
        val angleRad = Math.toRadians(ember.angleDeg.toDouble())
        val cosA = cos(angleRad).toFloat()
        val sinA = sin(angleRad).toFloat()

        val dist = ringRadius - eased * inwardPx * ember.speedFactor
        val tangent = eased * tangentialPx * ember.tangentialSign
        val x = centerX + cosA * dist - sinA * tangent
        val y = centerY + sinA * dist + cosA * tangent - eased * risePx
        val fade = (1f - local) * (1f - local)
        val coreRadiusPx = ember.radiusDp.dp.toPx() * (1f - local * 0.4f)
        val center = Offset(x, y)
        val emberColor = if (isDark) ember.color else ember.lightColor

        drawCircle(
            color = emberColor.copy(alpha = fade * EMBER_GLOW_ALPHA_SCALE),
            radius = coreRadiusPx * EMBER_GLOW_RADIUS_MULTIPLIER,
            center = center,
            blendMode = blendMode,
        )
        drawCircle(
            color = emberColor.copy(alpha = fade * EMBER_CORE_ALPHA_SCALE),
            radius = coreRadiusPx,
            center = center,
            blendMode = blendMode,
        )
    }
}
