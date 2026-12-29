package com.letmemidd.lightos.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun LightOSTheme(content: @Composable () -> Unit) {
    val colorScheme = darkColorScheme(
        primary = Color(0xFF7DD3FC),
        onPrimary = Color(0xFF082F49),
        primaryContainer = Color(0xFF164E63),
        onPrimaryContainer = Color(0xFFE0F2FE),
        secondary = Color(0xFFFFC857),
        onSecondary = Color(0xFF451A03),
        background = Color(0xFF08111F),
        onBackground = Color(0xFFF8FAFC),
        surface = Color(0xFF0D1B2E),
        onSurface = Color(0xFFF8FAFC),
        surfaceVariant = Color(0xFF16283F),
        onSurfaceVariant = Color(0xFFCBD5E1)
    )

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
