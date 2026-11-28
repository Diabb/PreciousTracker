package com.diabb.precioustracker.presentation.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Shapes
import androidx.wear.compose.material3.dynamicColorScheme

/**
 * Formes (Shapes) centrales Wear OS Material 3 pour PreciousTracker.
 */
val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
)

/**
 * Encapsule les couleurs sémantiques de succès (objectif atteint).
 * Conservées distinctes de la couleur primaire même en thème dynamique.
 */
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
 * 3. Jeton sémantique [LocalSuccessColors] toujours distinct de la couleur primaire.
 */
@Composable
fun PreciousTrackerTheme(
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors = dynamicColorScheme(context) ?: DarkColorScheme
    val successColors = SuccessColors(
        success = AppColors.Success,
        onSuccess = AppColors.OnSuccess,
    )

    CompositionLocalProvider(LocalSuccessColors provides successColors) {
        MaterialTheme(
            colorScheme = colors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
