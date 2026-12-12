package com.diabb.precioustracker.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import com.diabb.precioustracker.core.domain.WearStatus

private const val PAUSE_BREATHE_DURATION_MS = 2_400
private const val PAUSE_BREATHE_SCALE_MIN = 0.985f
private const val IGNITION_DURATION_MS = 1_800

/**
 * Subtle breathing scale for the ring when the session is paused.
 * Only applies when the screen is active (not ambient) to save battery.
 * Returns a Modifier that scales the content by a gentle oscillation.
 */
@Composable
fun rememberPauseBreathing(
    status: WearStatus,
    isAmbient: Boolean,
    reducedMotion: Boolean,
): Modifier {
    var phase by remember { mutableStateOf(0f) }

    LaunchedEffect(status, isAmbient, reducedMotion) {
        if (status == WearStatus.PAUSED && !isAmbient && !reducedMotion) {
            phase = 1f
        } else {
            phase = 0f
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (phase > 0f) PAUSE_BREATHE_SCALE_MIN else 1f,
        animationSpec = tween(durationMillis = PAUSE_BREATHE_DURATION_MS / 2),
        label = "pause_breathe",
    )

    return if (phase > 0f) Modifier.scale(scale) else Modifier
}

/**
 * One-shot ignition animation: runes light up progressively when a session starts.
 * Returns a progress value 0→1 over [IGNITION_DURATION_MS], or null if not active.
 * Battery-safe: animation runs once, then stops.
 */
@Composable
fun rememberIgnitionProgress(
    status: WearStatus,
    isAmbient: Boolean,
    reducedMotion: Boolean,
): Float? {
    var ignitionActive by remember { mutableStateOf(false) }
    var hasTriggered by remember { mutableStateOf(false) }

    LaunchedEffect(status) {
        val shouldIgnite = status == WearStatus.WEARING && !hasTriggered && !isAmbient && !reducedMotion
        if (shouldIgnite) {
            hasTriggered = true
            ignitionActive = true
        } else if (status != WearStatus.WEARING) {
            hasTriggered = false
            ignitionActive = false
        }
    }

    val progress by animateFloatAsState(
        targetValue = if (ignitionActive) 1f else 0f,
        animationSpec = tween(durationMillis = IGNITION_DURATION_MS),
        label = "rune_ignition",
        finishedListener = { ignitionActive = false },
    )

    return if (ignitionActive || progress > 0f) progress else null
}
