package com.diabb.precioustracker.presentation.theme

import androidx.compose.ui.graphics.Color

/**
 * Définition statique des couleurs de l'application.
 * Cette palette sert de repli (fallback) si la couleur dynamique du système est indisponible.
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
}
