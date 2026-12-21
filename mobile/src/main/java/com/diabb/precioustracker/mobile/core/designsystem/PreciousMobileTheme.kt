@file:Suppress("MatchingDeclarationName")

package com.diabb.precioustracker.mobile.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.datalayer.WatchConnectionState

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
    val CrimsonContainer = Color(0xFF3A1414)
    val OnSurface = Color(0xFFF5EFE6)
    val OnSurfaceMuted = Color(0xFFB8AEA1)
    val Track = Color(0xFF2E2924)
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

@Composable
fun PreciousMobileTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PreciousDarkColorScheme,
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
    val (accent, title, subtitle) = when (connectionState) {
        is WatchConnectionState.Connected -> Triple(
            PreciousMobileColors.Success,
            stringResource(R.string.connection_connected, connectionState.displayName),
            lastSyncLabel?.let { stringResource(R.string.connection_last_sync, it) },
        )
        WatchConnectionState.Disconnected -> Triple(
            PreciousMobileColors.Primary,
            stringResource(R.string.connection_offline_title),
            lastSyncLabel?.let { stringResource(R.string.connection_last_sync, it) }
                ?: stringResource(R.string.connection_offline_hint),
        )
        WatchConnectionState.WatchAppNotInstalled -> Triple(
            PreciousMobileColors.Primary,
            stringResource(R.string.connection_watch_missing_title),
            stringResource(R.string.connection_watch_missing_hint),
        )
        WatchConnectionState.PlayServicesUnavailable -> Triple(
            PreciousMobileColors.Error,
            stringResource(R.string.connection_gms_missing_title),
            stringResource(R.string.connection_gms_missing_hint),
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = PreciousMobileColors.Surface,
        border = BorderStroke(1.dp, PreciousMobileColors.HairlineBronze),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(accent, RoundedCornerShape(5.dp)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = PreciousMobileColors.OnSurface,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = PreciousMobileColors.OnSurfaceMuted,
                    )
                }
            }
            if (isSyncing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = PreciousMobileColors.Primary,
                )
            } else if (connectionState is WatchConnectionState.Connected) {
                TextButton(onClick = onRefreshClick) {
                    Text(text = stringResource(R.string.action_refresh))
                }
            }
        }
    }
}

@Composable
fun PreciousHeroRing(progress: Float, ringColor: Color, modifier: Modifier = Modifier, strokeWidth: Dp = 18.dp, content: @Composable () -> Unit = {}) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = PreciousMobileColors.Track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            val clamped = progress.coerceIn(0f, 1f)
            if (clamped > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = clamped * 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        content()
    }
}
