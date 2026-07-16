package com.chipco.confmessenger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Swap these for the booth's brand colors.
private val BoothPrimary = Color(0xFF0E7C86)
private val BoothSecondary = Color(0xFF23B5C8)

private val LightColors = lightColorScheme(
    primary = BoothPrimary,
    secondary = BoothSecondary
)

private val DarkColors = darkColorScheme(
    primary = BoothSecondary,
    secondary = BoothPrimary
)

@Composable
fun ConfMessengerTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) DarkColors else LightColors
    MaterialTheme(colorScheme = colors, content = content)
}
