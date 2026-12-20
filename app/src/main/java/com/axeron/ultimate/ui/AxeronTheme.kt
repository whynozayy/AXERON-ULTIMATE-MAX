package com.axeron.ultimate.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AxeronColors = darkColorScheme(
    primary = Color(0xFFE43B5F),
    onPrimary = Color.White,
    secondary = Color(0xFFB66BFF),
    background = Color(0xFF08080B),
    surface = Color(0xFF17171D),
    surfaceVariant = Color(0xFF24242C),
    onBackground = Color(0xFFF4F0F2),
    onSurface = Color(0xFFF4F0F2),
    onSurfaceVariant = Color(0xFFB8B2B8)
)

@Composable
fun AxeronTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AxeronColors, content = content)
}
