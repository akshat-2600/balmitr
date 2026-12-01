package org.balmitr.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val BalMitrColors = lightColorScheme(
    primary = Color(0xFF155E3B),
    onPrimary = Color.White,
    background = Color.White,
    surface = Color(0xFFF5F7F6),
    onSurface = Color(0xFF17211C),
    error = Color(0xFFB3261E),
    onError = Color.White,
)

@Composable
fun BalMitrTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BalMitrColors, content = content)
}
