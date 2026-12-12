package com.diabb.precioustracker.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.wear.compose.material3.MaterialTheme

private val DefaultPreciousExtendedColors = PreciousExtendedColors()

@Composable
fun PreciousTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalPreciousColors provides DefaultPreciousExtendedColors,
    ) {
        MaterialTheme(
            colorScheme = PreciousColorScheme,
            typography = PreciousTypography,
            content = content,
        )
    }
}
