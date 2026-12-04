package com.unknown.apkcloner.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Night = darkColorScheme(
    primary = Color(0xFF4388FF),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF8BAEFF),
    onSecondary = Color(0xFF08152A),
    background = Color(0xFF0B0F19),
    onBackground = Color(0xFFF5F7FA),
    surface = Color(0xFF151C2C),
    onSurface = Color(0xFFF5F7FA),
    surfaceVariant = Color(0xFF1C2638),
    onSurfaceVariant = Color(0xFF9BA8BC),
    error = Color(0xFFFF5D67),
    outline = Color(0xFF354258)
)

private val Day = lightColorScheme(
    primary = Color(0xFF1769E0),
    onPrimary = Color.White,
    secondary = Color(0xFF345D9E),
    background = Color(0xFFF5F7FB),
    onBackground = Color(0xFF111827),
    surface = Color.White,
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFE9EEF6),
    onSurfaceVariant = Color(0xFF4F5D72),
    error = Color(0xFFBA1A1A),
    outline = Color(0xFFCBD4E2)
)

@Composable
fun ApkClonerTheme(
    themePreference: String,
    content: @Composable () -> Unit
) {
    val dark = when (themePreference) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }
    MaterialTheme(
        colorScheme = if (dark) Night else Day,
        content = content
    )
}
