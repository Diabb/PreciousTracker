@file:Suppress("MatchingDeclarationName")

package com.diabb.precioustracker.mobile.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.diabb.precioustracker.mobile.R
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

private val PreciousDarkColorScheme = darkColorScheme(
    primary = PreciousMobileColors.Primary,
    onPrimary = PreciousMobileColors.OnPrimary,
    primaryContainer = PreciousMobileColors.AmberContainer,
    onPrimaryContainer = PreciousMobileColors.OnSurface,
    secondary = PreciousMobileColors.Success,
    onSecondary = PreciousMobileColors.OnSuccess,
    secondaryContainer = PreciousMobileColors.SageContainer,
    onSecondaryContainer = PreciousMobileColors.OnSurface,
    background = PreciousMobileColors.Background,
    onBackground = PreciousMobileColors.OnSurface,
    surface = PreciousMobileColors.Surface,
    onSurface = PreciousMobileColors.OnSurface,
    surfaceVariant = PreciousMobileColors.SurfaceHigh,
    onSurfaceVariant = PreciousMobileColors.OnSurfaceMuted,
    surfaceContainerLowest = PreciousMobileColors.SurfaceLowest,
    surfaceContainerLow = PreciousMobileColors.SurfaceLow,
    surfaceContainer = PreciousMobileColors.Surface,
    surfaceContainerHigh = PreciousMobileColors.SurfaceHigh,
    surfaceContainerHighest = PreciousMobileColors.SurfaceHighest,
    outline = PreciousMobileColors.HairlineBronze,
    outlineVariant = PreciousMobileColors.SurfaceHighest,
    error = PreciousMobileColors.Error,
    onError = PreciousMobileColors.OnError,
    errorContainer = PreciousMobileColors.CrimsonContainer,
    onErrorContainer = PreciousMobileColors.OnSurface,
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
    containerColor: Color = PreciousMobileColors.Surface,
    border: BorderStroke? = null,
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

@Composable
fun PreciousTonalTile(modifier: Modifier = Modifier, containerColor: Color = PreciousMobileColors.Surface, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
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
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = PreciousMobileColors.OnSurfaceMuted,
        modifier = modifier,
    )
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
fun PreciousMobileTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PreciousDarkColorScheme,
        typography = PreciousMobileTypography,
        shapes = PreciousShapes,
        content = content,
    )
}

@Composable
fun ConnectionBanner(
    connectionState: WatchConnectionState,
    isSyncing: Boolean,
    lastSyncLabel: String?,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (accent, title) = when (connectionState) {
        is WatchConnectionState.Connected -> PreciousMobileColors.Success to connectionState.displayName
        WatchConnectionState.Disconnected -> PreciousMobileColors.Primary to stringResource(R.string.connection_offline_title)
        WatchConnectionState.WatchAppNotInstalled -> PreciousMobileColors.Primary to stringResource(R.string.connection_watch_missing_title)
        WatchConnectionState.AutonomousLocal -> PreciousMobileColors.Primary to stringResource(R.string.connection_autonomous_title)
        WatchConnectionState.PlayServicesUnavailable -> PreciousMobileColors.Error to stringResource(R.string.connection_gms_missing_title)
    }
    val syncLabel = if (connectionState is WatchConnectionState.Connected || connectionState == WatchConnectionState.Disconnected) {
        lastSyncLabel
    } else {
        null
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(999.dp),
        color = PreciousMobileColors.SurfaceHigh,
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
                    color = PreciousMobileColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (syncLabel != null) {
                    Text(
                        text = "· ${stringResource(R.string.connection_sync_short, syncLabel)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = PreciousMobileColors.OnSurfaceMuted,
                        maxLines = 1,
                    )
                }
            }
            if (isSyncing) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = PreciousMobileColors.Primary,
                    )
                }
            } else if (connectionState is WatchConnectionState.Connected) {
                IconButton(onClick = onRefreshClick, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = stringResource(R.string.action_refresh),
                        tint = PreciousMobileColors.Primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
