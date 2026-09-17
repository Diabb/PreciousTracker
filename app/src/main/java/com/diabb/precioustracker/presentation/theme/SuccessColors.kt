package com.diabb.precioustracker.presentation.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Encapsule les couleurs de succès pour le thème Material 3.
 */
data class SuccessColors(
    val success: Color,
    val onSuccess: Color,
)

val LocalSuccessColors = staticCompositionLocalOf {
    SuccessColors(AppColors.Success, AppColors.OnSuccess)
}
