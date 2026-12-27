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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState

val MobileContentMaxWidth = 600.dp

object PreciousMobileColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF161412)
    val SurfaceElevated = Color(0xFF24201B)
    val HairlineBronze = Color(0xFF3E352B)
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
    surfaceVariant = PreciousMobileColors.SurfaceElevated,
    onSurfaceVariant = PreciousMobileColors.OnSurfaceMuted,
    outline = PreciousMobileColors.HairlineBronze,
    outlineVariant = PreciousMobileColors.SurfaceElevated,
    error = PreciousMobileColors.Error,
    onError = PreciousMobileColors.OnError,
    errorContainer = PreciousMobileColors.CrimsonContainer,
    onErrorContainer = PreciousMobileColors.OnSurface,
)

@Composable
fun PreciousCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = PreciousMobileColors.Surface,
        border = BorderStroke(1.dp, PreciousMobileColors.HairlineBronze),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

private val PreciousMobileTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontFeatureSettings = "tnum"),
        displayMedium = base.displayMedium.copy(fontFeatureSettings = "tnum"),
        headlineSmall = base.headlineSmall.copy(fontFeatureSettings = "tnum"),
        titleLarge = base.titleLarge.copy(fontFeatureSettings = "tnum"),
        titleMedium = base.titleMedium.copy(fontFeatureSettings = "tnum"),
        titleSmall = base.titleSmall.copy(fontFeatureSettings = "tnum"),
        labelLarge = base.labelLarge.copy(fontFeatureSettings = "tnum"),
        labelMedium = base.labelMedium.copy(fontFeatureSettings = "tnum"),
        labelSmall = base.labelSmall.copy(fontFeatureSettings = "tnum"),
        bodyMedium = base.bodyMedium.copy(fontFeatureSettings = "tnum"),
        bodySmall = base.bodySmall.copy(fontFeatureSettings = "tnum"),
    )
}

@Composable
fun PreciousMobileTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PreciousDarkColorScheme,
        typography = PreciousMobileTypography,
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
        color = PreciousMobileColors.Surface,
        border = BorderStroke(1.dp, PreciousMobileColors.HairlineBronze),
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
