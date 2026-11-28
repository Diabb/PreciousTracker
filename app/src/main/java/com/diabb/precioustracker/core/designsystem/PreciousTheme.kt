package com.diabb.precioustracker.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.wear.compose.material3.MaterialTheme

@Composable
fun PreciousTheme(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalPreciousColors provides PreciousExtendedColors(),
    ) {
        MaterialTheme(
            colorScheme = PreciousColorScheme,
            typography = PreciousTypography,
            content = content,
        )
    }
}
