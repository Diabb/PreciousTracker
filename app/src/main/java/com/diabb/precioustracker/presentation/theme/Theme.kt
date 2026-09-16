package com.diabb.precioustracker.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.dynamicColorScheme

data class SuccessColors(
    val success: Color,
    val onSuccess: Color,
)

val LocalSuccessColors = staticCompositionLocalOf {
    SuccessColors(AppColors.Success, AppColors.OnSuccess)
}

private val DarkColorScheme = ColorScheme(
    primary = AppColors.Primary,
    onPrimary = AppColors.OnPrimary,
    primaryContainer = AppColors.PrimaryContainer,
    onPrimaryContainer = AppColors.OnPrimaryContainer,
    secondary = AppColors.Secondary,
    onSecondary = AppColors.OnSecondary,
    secondaryContainer = AppColors.SecondaryContainer,
    onSecondaryContainer = AppColors.OnSecondaryContainer,
    tertiary = AppColors.Tertiary,
    onTertiary = AppColors.OnTertiary,
    tertiaryContainer = AppColors.TertiaryContainer,
    onTertiaryContainer = AppColors.OnTertiaryContainer,
    background = AppColors.Background,
    onBackground = AppColors.OnBackground,
    surfaceContainer = AppColors.SurfaceContainer,
    surfaceContainerHigh = AppColors.SurfaceContainerHigh,
    onSurface = AppColors.OnSurface,
    onSurfaceVariant = AppColors.OnSurfaceVariant,
    outline = AppColors.Outline,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

/**
 * Thème principal de l'application PreciousTracker.
 * 
 * Stratégie de couleurs :
 * 1. Priorité aux couleurs dynamiques "Material You" si l'OS le supporte.
 * 2. Repli vers la palette [DarkColorScheme] (AMOLED) si indisponible.
 */
@Composable
fun PreciousTrackerTheme(
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dynamicColors = dynamicColorScheme(context)
    val colors = dynamicColors ?: DarkColorScheme

    val successColors = if (dynamicColors != null) {
        SuccessColors(
            success = dynamicColors.primary,
            onSuccess = dynamicColors.onPrimary,
        )
    } else {
        SuccessColors(
            success = AppColors.Success,
            onSuccess = AppColors.OnSuccess,
        )
    }

    CompositionLocalProvider(LocalSuccessColors provides successColors) {
        MaterialTheme(
            colorScheme = colors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
