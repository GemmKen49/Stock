package com.avesdrop.stocks.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFF5B63D),
    onPrimary = Color(0xFF1B1300),
    primaryContainer = Color(0xFF3A2C08),
    onPrimaryContainer = Color(0xFFFFE2A0),
    secondary = Color(0xFF5CC8FF),
    onSecondary = Color(0xFF00212F),
    tertiary = Color(0xFF2ECC71),
    onTertiary = Color(0xFF00210F),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2B0000),
    background = Color(0xFF0B0F14),
    onBackground = Color(0xFFE6EAF0),
    surface = Color(0xFF121821),
    onSurface = Color(0xFFE6EAF0),
    surfaceVariant = Color(0xFF1A2230),
    onSurfaceVariant = Color(0xFF9AA6B5),
    outline = Color(0xFF2A3445),
    outlineVariant = Color(0xFF222B3A),
)

private val LightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF9A6400),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE2A0),
    onPrimaryContainer = Color(0xFF301F00),
    secondary = Color(0xFF00658A),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFF138A4B),
    onTertiary = Color(0xFFFFFFFF),
    error = Color(0xFFD62F3A),
    onError = Color(0xFFFFFFFF),
    background = Color(0xFFF4F6F9),
    onBackground = Color(0xFF12171E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF12171E),
    surfaceVariant = Color(0xFFE8EDF4),
    onSurfaceVariant = Color(0xFF4A5565),
    outline = Color(0xFFC4CCD8),
    outlineVariant = Color(0xFFDDE3EC),
)

@Composable
fun StockBossTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}

/** Green for gains, red for losses. */
@Composable
fun changeColor(v: Double): Color = if (v >= 0.0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
