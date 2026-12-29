package com.letmemidd.lightos.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * LightOS is always pure black on the main surface (Light Phone style),
 * regardless of the system theme.
 */
@Composable
fun LightOSTheme(content: @Composable () -> Unit) {
    val colorScheme = darkColorScheme(
        primary = Color.White,
        onPrimary = Color.Black,
        primaryContainer = Color.White,
        onPrimaryContainer = Color.Black,
        secondary = Color(0xFFA1A1AA),
        onSecondary = Color.Black,
        background = Color.Black,
        onBackground = Color.White,
        surface = Color.Black,
        onSurface = Color.White,
        surfaceVariant = Color(0xFF111113),
        onSurfaceVariant = Color(0xFFA1A1AA)
    )

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
