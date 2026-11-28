package com.diabb.precioustracker.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme

object PreciousTokens {
    val Obsidian = Color(0xFF000000)
    val WarmCharcoal = Color(0xFF161412)
    val DeepBronze = Color(0xFF24201B)
    val HairlineBronze = Color(0xFF383129)

    val Alabaster = Color(0xFFF5EFE6)
    val WarmStone = Color(0xFFB8AEA1)

    val PreciousAmber = Color(0xFFE6A14A)
    val OnPreciousAmber = Color(0xFF1A1004)
    val AmberContainer = Color(0xFF332310)

    val MineralSage = Color(0xFF72C894)
    val OnMineralSage = Color(0xFF072112)
    val SageContainer = Color(0xFF12291C)

    val MutedOchre = Color(0xFFD49A5E)
    val OnMutedOchre = Color(0xFF1E1306)

    val SoftCrimson = Color(0xFFE06B6B)
    val OnSoftCrimson = Color(0xFF2B0808)
    val CrimsonContainer = Color(0xFF3A1414)
}

@Immutable
data class PreciousExtendedColors(
    val sage: Color = PreciousTokens.MineralSage,
    val onSage: Color = PreciousTokens.OnMineralSage,
    val sageContainer: Color = PreciousTokens.SageContainer,
    val ochre: Color = PreciousTokens.MutedOchre,
    val onOchre: Color = PreciousTokens.OnMutedOchre,
    val dialTrack: Color = PreciousTokens.DeepBronze,
    val dialTickInactive: Color = PreciousTokens.HairlineBronze,
)

val LocalPreciousColors = staticCompositionLocalOf { PreciousExtendedColors() }

val PreciousColorScheme = ColorScheme(
    primary = PreciousTokens.PreciousAmber,
    primaryDim = PreciousTokens.MutedOchre,
    primaryContainer = PreciousTokens.AmberContainer,
    onPrimary = PreciousTokens.OnPreciousAmber,
    onPrimaryContainer = PreciousTokens.Alabaster,
    secondary = PreciousTokens.MineralSage,
    secondaryDim = PreciousTokens.MineralSage,
    secondaryContainer = PreciousTokens.SageContainer,
    onSecondary = PreciousTokens.OnMineralSage,
    onSecondaryContainer = PreciousTokens.Alabaster,
    tertiary = PreciousTokens.MutedOchre,
    tertiaryDim = PreciousTokens.MutedOchre,
    tertiaryContainer = PreciousTokens.DeepBronze,
    onTertiary = PreciousTokens.OnMutedOchre,
    onTertiaryContainer = PreciousTokens.Alabaster,
    surfaceContainerLow = PreciousTokens.WarmCharcoal,
    surfaceContainer = PreciousTokens.WarmCharcoal,
    surfaceContainerHigh = PreciousTokens.DeepBronze,
    onSurface = PreciousTokens.Alabaster,
    onSurfaceVariant = PreciousTokens.WarmStone,
    outline = PreciousTokens.HairlineBronze,
    outlineVariant = PreciousTokens.DeepBronze,
    background = PreciousTokens.Obsidian,
    onBackground = PreciousTokens.Alabaster,
    error = PreciousTokens.SoftCrimson,
    errorDim = PreciousTokens.SoftCrimson,
    errorContainer = PreciousTokens.CrimsonContainer,
    onError = PreciousTokens.OnSoftCrimson,
    onErrorContainer = PreciousTokens.Alabaster,
)
