package com.diabb.precioustracker.mobile.feature.settings

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.diabb.precioustracker.mobile.R
import com.diabb.precioustracker.mobile.core.data.MobileThemeMode
import com.diabb.precioustracker.mobile.core.designsystem.AlabasterPalette
import com.diabb.precioustracker.mobile.core.designsystem.LocalPreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.ObsidianPalette
import com.diabb.precioustracker.mobile.core.designsystem.OledPalette
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobilePalette
import com.diabb.precioustracker.mobile.core.designsystem.PreciousMobileTheme

private data class ThemeOptionSpec(val mode: MobileThemeMode, @param:StringRes val labelRes: Int, @param:StringRes val subtitleRes: Int)

private val TopRowThemeOptions = listOf(
    ThemeOptionSpec(MobileThemeMode.SYSTEM, R.string.settings_theme_system, R.string.settings_theme_system_desc),
    ThemeOptionSpec(MobileThemeMode.OBSIDIAN, R.string.settings_theme_dark, R.string.settings_theme_dark_desc),
)

private val BottomRowThemeOptions = listOf(
    ThemeOptionSpec(MobileThemeMode.OLED, R.string.settings_theme_oled, R.string.settings_theme_oled_desc),
    ThemeOptionSpec(MobileThemeMode.ALABASTER, R.string.settings_theme_light, R.string.settings_theme_light_desc),
)

private const val RING_RADIUS_RATIO = 0.21f
private const val RING_CENTER_Y_RATIO = 0.34f
private const val RING_START_ANGLE = 135f
private const val RING_SWEEP_ANGLE = 250f
private const val RING_TIME_BAR_HALF_RATIO = 0.52f
private const val KPI_TOP_RATIO = 0.61f
private const val KPI_HEIGHT_RATIO = 0.17f
private const val KPI_SIDE_MARGIN_RATIO = 0.10f
private const val KPI_GAP_RATIO = 0.05f
private const val KPI_ACCENT_INSET_RATIO = 0.18f
private const val KPI_ACCENT_WIDTH_RATIO = 0.44f
private const val KPI_BORDER_DP = 0.75f
private const val NAV_TOP_RATIO = 0.84f
private const val NAV_HEIGHT_RATIO = 0.10f
private const val NAV_WIDTH_RATIO = 0.62f
private const val NAV_DOT_INSET_RATIO = 0.22f
private const val NAV_DOT_RADIUS_RATIO = 0.24f
private const val SPLIT_TOP_X_RATIO = 0.60f
private const val SPLIT_BOTTOM_X_RATIO = 0.40f
private const val CHECK_START_X = 0.28f
private const val CHECK_START_Y = 0.52f
private const val CHECK_MID_X = 0.44f
private const val CHECK_MID_Y = 0.68f
private const val CHECK_END_X = 0.74f
private const val CHECK_END_Y = 0.34f
private const val FRAME_STROKE_DP = 1f
private const val RING_STROKE_DP = 2.6f
private const val KPI_CORNER_DP = 4f
private const val PREVIEW_CORNER_DP = 11f
private const val SELECTED_BG_DARK_ALPHA = 0.55f
private const val SELECTED_BG_LIGHT_ALPHA = 0.75f
private const val UNSELECTED_BORDER_ALPHA = 0.70f

@Composable
internal fun ThemeModePicker(selectedMode: MobileThemeMode, onSelectThemeMode: (MobileThemeMode) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ThemeOptionRow(TopRowThemeOptions, selectedMode, onSelectThemeMode)
        ThemeOptionRow(BottomRowThemeOptions, selectedMode, onSelectThemeMode)
    }
}

@Composable
private fun ThemeOptionRow(options: List<ThemeOptionSpec>, selectedMode: MobileThemeMode, onSelectThemeMode: (MobileThemeMode) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        options.forEach { option ->
            ThemePreviewCard(
                option = option,
                selected = selectedMode == option.mode,
                onClick = { onSelectThemeMode(option.mode) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ThemePreviewCard(option: ThemeOptionSpec, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalPreciousMobilePalette.current
    val shape = RoundedCornerShape(16.dp)
    val selectedContainer = palette.primaryContainer.copy(
        alpha = if (palette.isDark) SELECTED_BG_DARK_ALPHA else SELECTED_BG_LIGHT_ALPHA,
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) selectedContainer else palette.surfaceHigh,
        label = "themeCardContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> palette.primary
            palette.isOled -> palette.hairline
            else -> palette.hairline.copy(alpha = UNSELECTED_BORDER_ALPHA)
        },
        label = "themeCardBorder",
    )

    Surface(
        modifier = modifier
            .clip(shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        shape = shape,
        color = containerColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(PREVIEW_CORNER_DP.dp)),
            ) {
                ThemeMiniScreenPreview(mode = option.mode, modifier = Modifier.fillMaxSize())
                if (selected) {
                    SelectedCheckBadge(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(20.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = stringResource(option.labelRes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) palette.primary else palette.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(option.subtitleRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ThemeMiniScreenPreview(mode: MobileThemeMode, modifier: Modifier = Modifier) {
    val frameColor = LocalPreciousMobilePalette.current.hairline
    Canvas(modifier = modifier) {
        when (mode) {
            MobileThemeMode.SYSTEM -> {
                val topX = size.width * SPLIT_TOP_X_RATIO
                val bottomX = size.width * SPLIT_BOTTOM_X_RATIO
                val lightHalf = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(topX, 0f)
                    lineTo(bottomX, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                val darkHalf = Path().apply {
                    moveTo(topX, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width, size.height)
                    lineTo(bottomX, size.height)
                    close()
                }
                clipPath(lightHalf) { drawMiniScreen(AlabasterPalette) }
                clipPath(darkHalf) { drawMiniScreen(ObsidianPalette) }
                drawLine(
                    color = frameColor,
                    start = Offset(topX, 0f),
                    end = Offset(bottomX, size.height),
                    strokeWidth = FRAME_STROKE_DP.dp.toPx(),
                )
            }
            MobileThemeMode.OBSIDIAN -> drawMiniScreen(ObsidianPalette)
            MobileThemeMode.OLED -> drawMiniScreen(OledPalette)
            MobileThemeMode.ALABASTER -> drawMiniScreen(AlabasterPalette)
        }
        val cornerPx = PREVIEW_CORNER_DP.dp.toPx()
        val strokePx = FRAME_STROKE_DP.dp.toPx()
        drawRoundRect(
            color = frameColor.copy(alpha = UNSELECTED_BORDER_ALPHA),
            topLeft = Offset(strokePx / 2f, strokePx / 2f),
            size = Size(size.width - strokePx, size.height - strokePx),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = strokePx),
        )
    }
}

private fun DrawScope.drawMiniScreen(preview: PreciousMobilePalette) {
    drawRect(color = preview.background)

    val ringRadius = size.height * RING_RADIUS_RATIO
    val ringCenter = Offset(size.width / 2f, size.height * RING_CENTER_Y_RATIO)
    val ringStroke = RING_STROKE_DP.dp.toPx()
    val arcTopLeft = Offset(ringCenter.x - ringRadius, ringCenter.y - ringRadius)
    val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
    drawCircle(
        color = preview.track,
        radius = ringRadius,
        center = ringCenter,
        style = Stroke(width = ringStroke),
    )
    drawArc(
        color = preview.primary,
        startAngle = RING_START_ANGLE,
        sweepAngle = RING_SWEEP_ANGLE,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcSize,
        style = Stroke(width = ringStroke, cap = StrokeCap.Round),
    )
    val barHalf = ringRadius * RING_TIME_BAR_HALF_RATIO
    drawLine(
        color = preview.onSurface,
        start = Offset(ringCenter.x - barHalf, ringCenter.y),
        end = Offset(ringCenter.x + barHalf, ringCenter.y),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )

    val marginX = size.width * KPI_SIDE_MARGIN_RATIO
    val gapX = size.width * KPI_GAP_RATIO
    val cardWidth = (size.width - marginX * 2f - gapX) / 2f
    val cardTop = size.height * KPI_TOP_RATIO
    val cardHeight = size.height * KPI_HEIGHT_RATIO
    val kpiCorner = CornerRadius(KPI_CORNER_DP.dp.toPx(), KPI_CORNER_DP.dp.toPx())
    val showCardBorder = preview.isOled || !preview.isDark
    val borderStroke = Stroke(width = KPI_BORDER_DP.dp.toPx())

    listOf(marginX to preview.primary, (marginX + cardWidth + gapX) to preview.success).forEach { (left, accent) ->
        drawRoundRect(
            color = preview.surface,
            topLeft = Offset(left, cardTop),
            size = Size(cardWidth, cardHeight),
            cornerRadius = kpiCorner,
        )
        if (showCardBorder) {
            drawRoundRect(
                color = preview.hairline,
                topLeft = Offset(left, cardTop),
                size = Size(cardWidth, cardHeight),
                cornerRadius = kpiCorner,
                style = borderStroke,
            )
        }
        val accentStartX = left + cardWidth * KPI_ACCENT_INSET_RATIO
        val accentY = cardTop + cardHeight / 2f
        drawLine(
            color = accent,
            start = Offset(accentStartX, accentY),
            end = Offset(accentStartX + cardWidth * KPI_ACCENT_WIDTH_RATIO, accentY),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }

    val navWidth = size.width * NAV_WIDTH_RATIO
    val navHeight = size.height * NAV_HEIGHT_RATIO
    val navLeft = (size.width - navWidth) / 2f
    val navTop = size.height * NAV_TOP_RATIO
    val navCorner = CornerRadius(navHeight / 2f, navHeight / 2f)
    drawRoundRect(
        color = if (preview.isDark) preview.surfaceHigh else preview.surface,
        topLeft = Offset(navLeft, navTop),
        size = Size(navWidth, navHeight),
        cornerRadius = navCorner,
    )
    if (showCardBorder) {
        drawRoundRect(
            color = preview.hairline,
            topLeft = Offset(navLeft, navTop),
            size = Size(navWidth, navHeight),
            cornerRadius = navCorner,
            style = borderStroke,
        )
    }
    drawCircle(
        color = preview.primary,
        radius = navHeight * NAV_DOT_RADIUS_RATIO,
        center = Offset(navLeft + navWidth * NAV_DOT_INSET_RATIO, navTop + navHeight / 2f),
    )
}

@Composable
private fun SelectedCheckBadge(modifier: Modifier = Modifier) {
    val palette = LocalPreciousMobilePalette.current
    Canvas(modifier = modifier) {
        drawCircle(color = palette.primary)
        val checkPath = Path().apply {
            moveTo(size.width * CHECK_START_X, size.height * CHECK_START_Y)
            lineTo(size.width * CHECK_MID_X, size.height * CHECK_MID_Y)
            lineTo(size.width * CHECK_END_X, size.height * CHECK_END_Y)
        }
        drawPath(
            path = checkPath,
            color = palette.onPrimary,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF090807)
@Composable
private fun ThemeModePickerObsidianPreview() {
    PreciousMobileTheme(themeMode = MobileThemeMode.OBSIDIAN) {
        Surface(color = LocalPreciousMobilePalette.current.surface) {
            ThemeModePicker(
                selectedMode = MobileThemeMode.OBSIDIAN,
                onSelectThemeMode = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFFEFEAE1)
@Composable
private fun ThemeModePickerAlabasterPreview() {
    PreciousMobileTheme(themeMode = MobileThemeMode.ALABASTER) {
        Surface(color = LocalPreciousMobilePalette.current.surface) {
            ThemeModePicker(
                selectedMode = MobileThemeMode.SYSTEM,
                onSelectThemeMode = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
