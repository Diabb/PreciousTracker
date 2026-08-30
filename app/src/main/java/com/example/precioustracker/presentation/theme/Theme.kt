package com.example.precioustracker.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.dynamicColorScheme
import com.example.precioustracker.data.GoalPreferences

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

private val LightColorScheme = ColorScheme(
    primary = AppColors.LightPrimary,
    onPrimary = AppColors.LightOnPrimary,
    primaryContainer = AppColors.LightPrimaryContainer,
    onPrimaryContainer = AppColors.LightOnPrimaryContainer,
    secondary = AppColors.LightSecondary,
    onSecondary = AppColors.LightOnSecondary,
    secondaryContainer = AppColors.LightSecondaryContainer,
    onSecondaryContainer = AppColors.LightOnSecondaryContainer,
    tertiary = AppColors.LightTertiary,
    onTertiary = AppColors.LightOnTertiary,
    tertiaryContainer = AppColors.LightTertiaryContainer,
    onTertiaryContainer = AppColors.LightOnTertiaryContainer,
    background = AppColors.LightBackground,
    onBackground = AppColors.LightOnBackground,
    surfaceContainer = AppColors.LightSurfaceContainer,
    surfaceContainerHigh = AppColors.LightSurfaceContainerHigh,
    onSurface = AppColors.LightOnSurface,
    onSurfaceVariant = AppColors.LightOnSurfaceVariant,
    outline = Color(0xFFD4A0A8), // Rose poudré pour les bordures discrètes
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

/**
 * Thème principal de l'application PreciousTracker.
 * 
 * Stratégie de couleurs :
 * 1. Priorité à la couleur dynamique "Material You" si l'OS le supporte et que les couleurs sont disponibles.
 * 2. Repli vers [DarkColorScheme] (palette personnalisée) si les couleurs dynamiques sont absentes.
 * 3. Le mode clair utilise systématiquement [LightColorScheme].
 */
@Composable
fun PreciousTrackerTheme(
    theme: Int = GoalPreferences.THEME_DARK,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    
    val colors = when (theme) {
        GoalPreferences.THEME_DARK -> {
            // dynamicColorScheme renvoie null si non supporté ou non disponible
            val dynamic = dynamicColorScheme(context)
            if (dynamic != null) {
                dynamic.copy(background = AppColors.Background)
            } else {
                DarkColorScheme
            }
        }
        else -> LightColorScheme
    }
    
    MaterialTheme(
        colorScheme = colors,
        content = content
    )
}
