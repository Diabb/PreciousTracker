package com.diabb.precioustracker.presentation.theme

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Typography

/**
 * Typographie centrale Wear OS Material 3 pour PreciousTracker.
 * Chiffres tabulaires ("tnum") sur le compteur principal pour éviter le tremblement horizontal.
 */
val AppTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(
            fontSize = 46.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-1).sp,
            fontFeatureSettings = "tnum",
        ),
        labelSmall = labelSmall.copy(
            fontSize = 12.sp,
        ),
    )
}
