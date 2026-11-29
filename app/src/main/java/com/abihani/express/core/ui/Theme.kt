package com.abihani.express.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AbihaniDarkColors = darkColorScheme(
    primary = Color(0xFFFF4D6D),
    onPrimary = Color.White,
    secondary = Color(0xFF00D4AA),
    background = Color(0xFF0B0B0E),
    surface = Color(0xFF14141A),
    onBackground = Color.White,
    onSurface = Color.White
)

@Composable
fun AbihaniTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AbihaniDarkColors,
        content = content
    )
}
