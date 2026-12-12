package com.diabb.precioustracker.core.designsystem

import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

object PreciousMotion {
    const val DIAL_DURATION_MS = 380
    const val STATE_FADE_MS = 220

    fun dialSpec() = tween<Float>(durationMillis = DIAL_DURATION_MS)

    /**
     * Signature haptic pattern for goal-reached: short-short-long.
     * Uses VibrationEffect.createWaveform for precise timing without extra permissions.
     */
    fun performGoalReachedHaptic(vibrator: Vibrator?) {
        if (vibrator == null || !vibrator.hasVibrator()) return
        val timings = longArrayOf(0, 50, 30, 200)
        val amplitudes = intArrayOf(0, 180, 0, 255)
        runCatching {
            vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
        }
    }
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}
