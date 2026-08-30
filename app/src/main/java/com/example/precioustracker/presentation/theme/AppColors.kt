package com.example.precioustracker.presentation.theme

import androidx.compose.ui.graphics.Color

/**
 * Définition statique des couleurs de l'application.
 * Ces palettes servent de repli (fallback) si la couleur dynamique du système
 * est indisponible, ou pour le rendu spécifique du mode clair.
 */
object AppColors {
    // --- DARK THEME (AMOLED) ---
    val Primary = Color(0xFFF0997B)
    val OnPrimary = Color(0xFF4A1B0C)
    val PrimaryContainer = Color(0xFF712B13)
    val OnPrimaryContainer = Color(0xFFF5C4B3)

    val Secondary = Color(0xFFD4A0A8)
    val OnSecondary = Color(0xFF241318)
    val SecondaryContainer = Color(0xFF3D2229)
    val OnSecondaryContainer = Color(0xFFF4C0D1)

    val Tertiary = Color(0xFFD4537E)
    val OnTertiary = Color(0xFF4B1528)
    val TertiaryContainer = Color(0xFF72243E)
    val OnTertiaryContainer = Color(0xFFF4C0D1)

    val Success = Color(0xFF81C784)
    val OnSuccess = Color(0xFF00390A)

    val Background = Color(0xFF000000)
    val OnBackground = Color(0xFFFBEAF0)

    val SurfaceContainer = Color(0xFF121212)
    val SurfaceContainerHigh = Color(0xFF1E1E1E)
    val OnSurface = Color(0xFFFBEAF0)
    val OnSurfaceVariant = Color(0xFFC9A8AF)
    val Outline = Color(0xFF8B7278)

    // --- LIGHT THEME ---
    val LightPrimary = Color(0xFF8E4A43)
    val LightOnPrimary = Color(0xFFFFFFFF)
    val LightPrimaryContainer = Color(0xFFFFDAD5)
    val LightOnPrimaryContainer = Color(0xFF3B0905)

    val LightSecondary = Color(0xFF775651)
    val LightOnSecondary = Color(0xFFFFFFFF)
    val LightSecondaryContainer = Color(0xFFFFDAD5)
    val LightOnSecondaryContainer = Color(0xFF2C1512)

    val LightTertiary = Color(0xFFD4537E)
    val LightOnTertiary = Color(0xFFFFFFFF)
    val LightTertiaryContainer = Color(0xFFFFD9E2)
    val LightOnTertiaryContainer = Color(0xFF3B071B)

    val LightBackground = Color(0xFFFAF8F8)
    val LightOnBackground = Color(0xFF1C1B1B)

    val LightSurfaceContainer = Color(0xFFFFFFFF)
    val LightSurfaceContainerHigh = Color(0xFFF4F0EF)
    val LightOnSurface = Color(0xFF1C1B1B)
    val LightOnSurfaceVariant = Color(0xFF534341)
    
    val LightSuccess = Color(0xFF2E6C39)
    val LightOnSuccess = Color(0xFFFFFFFF)
}
