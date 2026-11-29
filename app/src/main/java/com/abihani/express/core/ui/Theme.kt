package com.abihani.express.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AbihaniRed = Color(0xFFC8102E)
val AbihaniRedDark = Color(0xFF960A20)
val AbihaniBlack = Color(0xFF0D0E12)
val AbihaniCharcoal = Color(0xFF181A20)
val AbihaniSurfaceNeutral = Color(0xFFF6F6F8)
val AbihaniCardNeutral = Color(0xFFFFFFFF)
val AbihaniBorderNeutral = Color(0xFFE2E4E9)
val AbihaniMutedText = Color(0xFF5F6472)

val AbihaniLightColors = lightColorScheme(
    primary = AbihaniRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE5EA),
    onPrimaryContainer = AbihaniRedDark,
    secondary = AbihaniBlack,
    onSecondary = Color.White,
    background = AbihaniSurfaceNeutral,
    onBackground = AbihaniBlack,
    surface = AbihaniCardNeutral,
    onSurface = AbihaniBlack,
    surfaceVariant = Color(0xFFECEEF2),
    onSurfaceVariant = AbihaniMutedText,
    outline = AbihaniBorderNeutral
)

val AbihaniDarkColors = darkColorScheme(
    primary = AbihaniRed,
    onPrimary = Color.White,
    primaryContainer = AbihaniRedDark,
    onPrimaryContainer = Color.White,
    secondary = Color.White,
    onSecondary = AbihaniBlack,
    background = AbihaniBlack,
    onBackground = Color.White,
    surface = AbihaniCharcoal,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF252830),
    onSurfaceVariant = Color(0xFFB3B8C5),
    outline = Color(0xFF323642)
)

@Composable
fun AbihaniTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) AbihaniDarkColors else AbihaniLightColors,
        content = content
    )
}
