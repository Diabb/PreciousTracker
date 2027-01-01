@file:Suppress("MatchingDeclarationName")

package com.diabb.precioustracker.mobile.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.data.MobileThemeMode
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState

val MobileContentMaxWidth = 600.dp

object PreciousMobileColors {
    val Background = Color(0xFF0B0A09)
    val SurfaceLowest = Color(0xFF0E0C0A)
    val SurfaceLow = Color(0xFF151210)
    val Surface = Color(0xFF191613)
    val SurfaceHigh = Color(0xFF221E1A)
    val SurfaceHighest = Color(0xFF2C2621)
    val SurfaceElevated = Color(0xFF24201B)
    val HairlineBronze = Color(0xFF3A3128)
    val Primary = Color(0xFFE6A14A)
    val OnPrimary = Color(0xFF1A1004)
    val AmberContainer = Color(0xFF332310)
    val Success = Color(0xFF72C894)
    val OnSuccess = Color(0xFF072112)
    val SageContainer = Color(0xFF12291C)
    val Error = Color(0xFFE06B6B)
    val OnError = Color(0xFF2B0808)
    val DestructiveContainer = Color(0xFFC93B3B)
    val OnDestructive = Color(0xFFFFFFFF)
    val CrimsonContainer = Color(0xFF3A1414)
    val OnSurface = Color(0xFFF5EFE6)
    val OnSurfaceMuted = Color(0xFFB8AEA1)
    val Track = Color(0xFF352F29)
}

@Immutable
data class PreciousMobilePalette(
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val hairline: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onSurface: Color,
    val onSurfaceMuted: Color,
    val track: Color,
    val isDark: Boolean,
    val isOled: Boolean = false,
)

private val ObsidianPalette = PreciousMobilePalette(
    background = Color(0xFF090807),
    surface = Color(0xFF141210),
    surfaceHigh = Color(0xFF1D1A16),
    surfaceHighest = Color(0xFF27231E),
    hairline = Color(0xFF322C25),
    primary = Color(0xFFE5A04C),
    onPrimary = Color(0xFF191005),
    primaryContainer = Color(0xFF332310),
    success = Color(0xFF6BC292),
    onSuccess = Color(0xFF062112),
    successContainer = Color(0xFF12291C),
    error = Color(0xFFDC6A65),
    onError = Color(0xFF2B0808),
    errorContainer = Color(0xFF3A1414),
    onSurface = Color(0xFFF4EFE8),
    onSurfaceMuted = Color(0xFFB5ACA0),
    track = Color(0xFF2A251F),
    isDark = true,
)

private val OledPalette = PreciousMobilePalette(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceHigh = Color(0xFF12100E),
    surfaceHighest = Color(0xFF1D1A16),
    hairline = Color(0xFF2B251E),
    primary = Color(0xFFE5A04C),
    onPrimary = Color(0xFF191005),
    primaryContainer = Color(0xFF2E1F0E),
    success = Color(0xFF6BC292),
    onSuccess = Color(0xFF062112),
    successContainer = Color(0xFF0F2418),
    error = Color(0xFFE2716C),
    onError = Color(0xFF2B0808),
    errorContainer = Color(0xFF341111),
    onSurface = Color(0xFFF4EFE8),
    onSurfaceMuted = Color(0xFFB0A699),
    track = Color(0xFF221E19),
    isDark = true,
    isOled = true,
)

private val AlabasterPalette = PreciousMobilePalette(
    background = Color(0xFFEFEAE1),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFE6DFD3),
    surfaceHighest = Color(0xFFD8D0C2),
    hairline = Color(0xFFC5BCAE),
    primary = Color(0xFF8A4F0B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF4E3CE),
    success = Color(0xFF17653E),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFD8EDE1),
    error = Color(0xFFA32D29),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF7DCDA),
    onSurface = Color(0xFF17130F),
    onSurfaceMuted = Color(0xFF524A40),
    track = Color(0xFFCFC7B8),
    isDark = false,
)

val LocalPreciousMobilePalette = staticCompositionLocalOf { ObsidianPalette }

private val PreciousDarkColorScheme = darkColorScheme(
    primary = ObsidianPalette.primary,
    onPrimary = ObsidianPalette.onPrimary,
    primaryContainer = ObsidianPalette.primaryContainer,
    onPrimaryContainer = ObsidianPalette.onSurface,
    secondary = ObsidianPalette.success,
    onSecondary = ObsidianPalette.onSuccess,
    secondaryContainer = ObsidianPalette.successContainer,
    onSecondaryContainer = ObsidianPalette.onSurface,
    background = ObsidianPalette.background,
    onBackground = ObsidianPalette.onSurface,
    surface = ObsidianPalette.surface,
    onSurface = ObsidianPalette.onSurface,
    surfaceVariant = ObsidianPalette.surfaceHigh,
    onSurfaceVariant = ObsidianPalette.onSurfaceMuted,
    surfaceContainerLowest = ObsidianPalette.background,
    surfaceContainerLow = ObsidianPalette.surface,
    surfaceContainer = ObsidianPalette.surface,
    surfaceContainerHigh = ObsidianPalette.surfaceHigh,
    surfaceContainerHighest = ObsidianPalette.surfaceHighest,
    outline = ObsidianPalette.hairline,
    outlineVariant = ObsidianPalette.surfaceHighest,
    error = ObsidianPalette.error,
    onError = ObsidianPalette.onError,
    errorContainer = ObsidianPalette.errorContainer,
    onErrorContainer = ObsidianPalette.onSurface,
)

private val PreciousOledColorScheme = darkColorScheme(
    primary = OledPalette.primary,
    onPrimary = OledPalette.onPrimary,
    primaryContainer = OledPalette.primaryContainer,
    onPrimaryContainer = OledPalette.onSurface,
    secondary = OledPalette.success,
    onSecondary = OledPalette.onSuccess,
    secondaryContainer = OledPalette.successContainer,
    onSecondaryContainer = OledPalette.onSurface,
    background = OledPalette.background,
    onBackground = OledPalette.onSurface,
    surface = OledPalette.surface,
    onSurface = OledPalette.onSurface,
    surfaceVariant = OledPalette.surfaceHigh,
    onSurfaceVariant = OledPalette.onSurfaceMuted,
    surfaceContainerLowest = OledPalette.background,
    surfaceContainerLow = OledPalette.surface,
    surfaceContainer = OledPalette.surface,
    surfaceContainerHigh = OledPalette.surfaceHigh,
    surfaceContainerHighest = OledPalette.surfaceHighest,
    outline = OledPalette.hairline,
    outlineVariant = OledPalette.surfaceHighest,
    error = OledPalette.error,
    onError = OledPalette.onError,
    errorContainer = OledPalette.errorContainer,
    onErrorContainer = OledPalette.onSurface,
)

private val PreciousLightColorScheme = lightColorScheme(
    primary = AlabasterPalette.primary,
    onPrimary = AlabasterPalette.onPrimary,
    primaryContainer = AlabasterPalette.primaryContainer,
    onPrimaryContainer = AlabasterPalette.onSurface,
    secondary = AlabasterPalette.success,
    onSecondary = AlabasterPalette.onSuccess,
    secondaryContainer = AlabasterPalette.successContainer,
    onSecondaryContainer = AlabasterPalette.onSurface,
    background = AlabasterPalette.background,
    onBackground = AlabasterPalette.onSurface,
    surface = AlabasterPalette.surface,
    onSurface = AlabasterPalette.onSurface,
    surfaceVariant = AlabasterPalette.surfaceHigh,
    onSurfaceVariant = AlabasterPalette.onSurfaceMuted,
    surfaceContainerLowest = AlabasterPalette.surface,
    surfaceContainerLow = AlabasterPalette.background,
    surfaceContainer = AlabasterPalette.surface,
    surfaceContainerHigh = AlabasterPalette.surfaceHigh,
    surfaceContainerHighest = AlabasterPalette.surfaceHighest,
    outline = AlabasterPalette.hairline,
    outlineVariant = AlabasterPalette.surfaceHighest,
    error = AlabasterPalette.error,
    onError = AlabasterPalette.onError,
    errorContainer = AlabasterPalette.errorContainer,
    onErrorContainer = AlabasterPalette.onSurface,
)

private val PreciousShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun PreciousCard(
    modifier: Modifier = Modifier,
    containerColor: Color = LocalPreciousMobilePalette.current.surface,
    border: BorderStroke? = defaultCardBorder(LocalPreciousMobilePalette.current),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        border = border,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

internal fun defaultCardBorder(palette: PreciousMobilePalette): BorderStroke? = when {
    palette.isOled -> BorderStroke(1.dp, palette.hairline)
    !palette.isDark -> BorderStroke(1.dp, palette.hairline.copy(alpha = 0.7f))
    else -> null
}

@Composable
fun PreciousTonalTile(
    modifier: Modifier = Modifier,
    containerColor: Color = LocalPreciousMobilePalette.current.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = defaultCardBorder(LocalPreciousMobilePalette.current),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

@Composable
fun PreciousSectionLabel(text: String, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    Text(
        text = text.uppercase(locale),
        style = MaterialTheme.typography.labelSmall,
        color = LocalPreciousMobilePalette.current.onSurfaceMuted,
        modifier = modifier,
    )
}

@Composable
fun PreciousLoadingCard(text: String, modifier: Modifier = Modifier) {
    PreciousCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = LocalPreciousMobilePalette.current.primary,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = LocalPreciousMobilePalette.current.onSurfaceMuted,
            )
        }
    }
}

private val PreciousMobileTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold, letterSpacing = (-1.2).sp),
        displayMedium = base.displayMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp),
        headlineSmall = base.headlineSmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        titleLarge = base.titleLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleMedium = base.titleMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold),
        labelMedium = base.labelMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
        labelSmall = base.labelSmall.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp),
        bodyMedium = base.bodyMedium.copy(fontFeatureSettings = "tnum"),
        bodySmall = base.bodySmall.copy(fontFeatureSettings = "tnum"),
    )
}

@Composable
fun isPreciousDarkTheme(themeMode: MobileThemeMode): Boolean = when (themeMode) {
    MobileThemeMode.SYSTEM -> isSystemInDarkTheme()
    MobileThemeMode.OBSIDIAN -> true
    MobileThemeMode.ALABASTER -> false
}

@Composable
fun PreciousMobileTheme(themeMode: MobileThemeMode = MobileThemeMode.SYSTEM, oledBlackEnabled: Boolean = false, content: @Composable () -> Unit) {
    val useDark = isPreciousDarkTheme(themeMode)
    val palette = when {
        !useDark -> AlabasterPalette
        oledBlackEnabled -> OledPalette
        else -> ObsidianPalette
    }
    val colorScheme = when {
        !useDark -> PreciousLightColorScheme
        oledBlackEnabled -> PreciousOledColorScheme
        else -> PreciousDarkColorScheme
    }
    CompositionLocalProvider(LocalPreciousMobilePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PreciousMobileTypography,
            shapes = PreciousShapes,
            content = content,
        )
    }
}

@Composable
fun ConnectionBanner(
    connectionState: WatchConnectionState,
    isSyncing: Boolean,
    lastSyncLabel: String?,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPreciousMobilePalette.current
    val (accent, title) = when (connectionState) {
        is WatchConnectionState.Connected -> palette.success to connectionState.displayName
        WatchConnectionState.Disconnected -> palette.primary to stringResource(R.string.connection_offline_title)
        WatchConnectionState.WatchAppNotInstalled -> palette.primary to stringResource(R.string.connection_watch_missing_title)
        WatchConnectionState.AutonomousLocal -> palette.primary to stringResource(R.string.connection_autonomous_title)
        WatchConnectionState.PlayServicesUnavailable -> palette.error to stringResource(R.string.connection_gms_missing_title)
    }
    val syncLabel = if (connectionState is WatchConnectionState.Connected || connectionState == WatchConnectionState.Disconnected) {
        lastSyncLabel
    } else {
        null
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(999.dp),
        color = if (palette.isDark) palette.surfaceHigh else palette.surface,
        border = defaultCardBorder(palette),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(accent, RoundedCornerShape(4.dp)),
            )
            Row(
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (syncLabel != null) {
                    Text(
                        text = "· ${stringResource(R.string.connection_sync_short, syncLabel)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = palette.onSurfaceMuted,
                        maxLines = 1,
                    )
                }
            }
            if (isSyncing) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = palette.primary,
                    )
                }
            } else if (connectionState is WatchConnectionState.Connected) {
                IconButton(onClick = onRefreshClick, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = stringResource(R.string.action_refresh),
                        tint = palette.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
