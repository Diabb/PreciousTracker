package com.diabb.precioustracker.presentation.theme

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Typography

/**
 * Typographie centrale Wear OS Material 3 pour PreciousTracker.
 */
val AppTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(
            fontSize = 50.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-1).sp,
        ),
        labelSmall = labelSmall.copy(
            fontSize = 11.sp,
        ),
    )
}
