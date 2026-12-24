package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val XtreamDarkColorScheme = darkColorScheme(
    primary = XtreamAmber,
    onPrimary = Color(0xFF0B0B0E),
    primaryContainer = Color(0xFF3D2E08),
    onPrimaryContainer = Color(0xFFFFE57F),
    secondary = XtreamGoldLight,
    onSecondary = Color(0xFF0B0B0E),
    secondaryContainer = Color(0xFF33280A),
    onSecondaryContainer = Color(0xFFFFFCE6),
    tertiary = XtreamGoldDark,
    onTertiary = Color(0xFF0B0B0E),
    background = XtreamBlack,
    onBackground = XtreamTextPrimary,
    surface = XtreamSurface,
    onSurface = XtreamTextPrimary,
    surfaceVariant = XtreamSurfaceVariant,
    onSurfaceVariant = XtreamTextSecondary,
    outline = XtreamBorder,
    outlineVariant = Color(0xFF352D1B)
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = XtreamDarkColorScheme,
        typography = Typography,
        content = content
    )
}
