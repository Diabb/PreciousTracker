package com.diabb.precioustracker.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val EMBER_PARTICLE_COUNT = 14
private const val EMBER_DURATION_MS = 2_000L
private const val EMBER_GRAVITY_DP = 12f
private const val EMBER_SPREAD_DP = 8f
private const val EMBER_SIZE_DP = 2.5f

private data class EmberParticle(
    val angle: Float,
    val distance: Float,
    val speed: Float,
    val size: Float,
    val delayFrac: Float,
    val hueShift: Float,
)

private fun generateEmbers(): List<EmberParticle> {
    val rng = Random.Default
    return List(EMBER_PARTICLE_COUNT) {
        EmberParticle(
            angle = rng.nextFloat() * 360f,
            distance = rng.nextFloat(),
            speed = 0.6f + rng.nextFloat() * 0.8f,
            size = EMBER_SIZE_DP * (0.6f + rng.nextFloat() * 0.8f),
            delayFrac = rng.nextFloat() * 0.3f,
            hueShift = rng.nextFloat(),
        )
    }
}

/**
 * Brief ember particle burst shown when the daily goal is reached.
 *
 * Renders for [EMBER_DURATION_MS] only, then stops invalidating — zero battery cost
 * after the animation completes. Uses additive blending on pure black OLED background
 * so only the ember pixels consume power.
 */
@Composable
fun EmberGoalBurstOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    var active by remember { mutableStateOf(false) }
    val particles = remember { generateEmbers() }

    LaunchedEffect(visible) {
        if (visible) {
            active = true
            delay(EMBER_DURATION_MS)
            active = false
        } else {
            active = false
        }
    }

    if (!active) return

    val progress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = EMBER_DURATION_MS.toInt()),
        label = "ember_burst",
    )

    val density = LocalDensity.current
    val gravityPx = with(density) { EMBER_GRAVITY_DP.dp.toPx() }
    val spreadPx = with(density) { EMBER_SPREAD_DP.dp.toPx() }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawEmbers(particles, progress, gravityPx, spreadPx, size)
    }
}

private fun DrawScope.drawEmbers(
    particles: List<EmberParticle>,
    progress: Float,
    gravityPx: Float,
    spreadPx: Float,
    canvasSize: androidx.compose.ui.geometry.Size,
) {
    val cx = canvasSize.width / 2f
    val cy = canvasSize.height / 2f
    val radius = minOf(canvasSize.width, canvasSize.height) * 0.42f

    particles.forEach { ember ->
        val localProgress = ((progress - ember.delayFrac) / (1f - ember.delayFrac)).coerceIn(0f, 1f)
        if (localProgress <= 0f) return@forEach

        val angleRad = Math.toRadians(ember.angle.toDouble())
        val startX = cx + cos(angleRad).toFloat() * radius
        val startY = cy + sin(angleRad).toFloat() * radius

        val travel = localProgress * ember.speed * spreadPx * 6f
        val emberX = startX + cos(angleRad).toFloat() * travel
        val emberY = startY + sin(angleRad).toFloat() * travel - localProgress * gravityPx * localProgress

        val alpha = (1f - localProgress).coerceIn(0f, 1f)
        val emberColor = when {
            ember.hueShift < 0.33f -> Color(0xFFFF6D00)
            ember.hueShift < 0.66f -> Color(0xFFFFD54F)
            else -> Color(0xFFD84300)
        }

        drawContext.canvas.drawCircle(
            center = Offset(emberX, emberY),
            radius = ember.size * (1f - localProgress * 0.5f),
            paint = androidx.compose.ui.graphics.Paint().apply {
                color = emberColor.copy(alpha = alpha * 0.9f)
                blendMode = BlendMode.Plus
            },
        )
    }
}

/**
 * Single-frame white flash overlay shown when the goal is reached.
 * Alpha animates from 0.35 to 0 in 150ms — imperceptible as a "flash" but
 * creates a subtle brightness pulse on the OLED. Costs one frame of extra pixels.
 */
@Composable
fun GoalReachedFlashOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    var active by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            active = true
            delay(150)
            active = false
        } else {
            active = false
        }
    }

    if (!active) return

    val alpha by animateFloatAsState(
        targetValue = 0f,
        animationSpec = tween(durationMillis = 150),
        label = "goal_flash",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            color = Color.White.copy(alpha = 0.35f * (1f - alpha)),
            blendMode = BlendMode.Plus,
        )
    }
}
