package com.diabb.precioustracker.core.designsystem

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

object PreciousMotion {
    const val DIAL_DURATION_MS = 380
    const val STATE_FADE_MS = 220

    // Forged-ring signature haptic: short - short - long.
    private val GOAL_HAPTIC_TIMINGS_MS = longArrayOf(0L, 45L, 55L, 45L, 70L, 180L)
    private val GOAL_HAPTIC_AMPLITUDES = intArrayOf(0, 140, 0, 190, 0, 255)

    fun dialSpec() = tween<Float>(durationMillis = DIAL_DURATION_MS)

    fun performGoalReachedHaptic(context: Context) {
        val vibrator = runCatching {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        }.getOrNull()
        performGoalReachedHaptic(vibrator)
    }

    internal fun performGoalReachedHaptic(vibrator: Vibrator?) {
        if (vibrator == null || !vibrator.hasVibrator()) return
        runCatching {
            val effect = if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(GOAL_HAPTIC_TIMINGS_MS, GOAL_HAPTIC_AMPLITUDES, -1)
            } else {
                VibrationEffect.createWaveform(GOAL_HAPTIC_TIMINGS_MS, -1)
            }
            vibrator.vibrate(effect)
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
