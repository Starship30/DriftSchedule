package com.drift.schedule.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class LiquidGlassPalette(
    val isDark: Boolean,
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    val glassSurfaceTop: Color,
    val glassSurfaceBottom: Color,
    val glassHighlightTop: Color,
    val glassHighlightBottom: Color,
    val glassBorderStart: Color,
    val glassBorderEnd: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentSoft: Color,
    val danger: Color,
    val pillUnselected: Color
)

private val LightGlassPalette = LiquidGlassPalette(
    isDark = false,
    backgroundTop = Color(0xFFEAF2FF),
    backgroundBottom = Color(0xFFF4F7FC),
    orbPrimary = Color(0x5570A9FF),
    orbSecondary = Color(0x44A5B8FF),
    glassSurfaceTop = Color(0xCCFFFFFF),
    glassSurfaceBottom = Color(0x99EEF5FF),
    glassHighlightTop = Color(0xEEFFFFFF),
    glassHighlightBottom = Color(0xCCDFEBFD),
    glassBorderStart = Color(0xE6FFFFFF),
    glassBorderEnd = Color(0x55B8CCF0),
    textPrimary = Color(0xFF152238),
    textSecondary = Color(0xFF5D6D85),
    accent = Color(0xFF2B69DF),
    accentSoft = Color(0x1F2B69DF),
    danger = Color(0xFFD64545),
    pillUnselected = Color(0x66FFFFFF)
)

private val DarkGlassPalette = LiquidGlassPalette(
    isDark = true,
    backgroundTop = Color(0xFF0B1322),
    backgroundBottom = Color(0xFF101B2E),
    orbPrimary = Color(0x402C68D9),
    orbSecondary = Color(0x336C5CE7),
    glassSurfaceTop = Color(0x36FFFFFF),
    glassSurfaceBottom = Color(0x1A9BBBF0),
    glassHighlightTop = Color(0x4D8FB8FF),
    glassHighlightBottom = Color(0x242F5899),
    glassBorderStart = Color(0x66FFFFFF),
    glassBorderEnd = Color(0x1F8FB8FF),
    textPrimary = Color(0xFFF2F6FF),
    textSecondary = Color(0xFFA2B3CC),
    accent = Color(0xFF84B3FF),
    accentSoft = Color(0x2E84B3FF),
    danger = Color(0xFFFF7A7A),
    pillUnselected = Color(0x1FFFFFFF)
)

val LocalGlassPalette = staticCompositionLocalOf { LightGlassPalette }

@Composable
fun DriftScheduleTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkGlassPalette else LightGlassPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color(0xFF0A1931),
            background = palette.backgroundTop,
            onBackground = palette.textPrimary,
            surface = Color(0xFF17243A),
            onSurface = palette.textPrimary,
            surfaceVariant = Color(0xFF1F2F4A),
            onSurfaceVariant = palette.textSecondary,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            background = palette.backgroundTop,
            onBackground = palette.textPrimary,
            surface = Color(0xFFF6F9FF),
            onSurface = palette.textPrimary,
            surfaceVariant = Color(0xFFE7EFFC),
            onSurfaceVariant = palette.textSecondary,
            error = palette.danger
        )
    }

    CompositionLocalProvider(LocalGlassPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
