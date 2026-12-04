package com.abihani.express.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Core Abihani Express editorial & brand palette (60% obsidian/bone, 30% distinct surfaces/edges, 10% crimson/gold)
val BrandRed = Color(0xFFD92D3A)
val BrandRedDark = Color(0xFFA81C28)
val BrandRedTint = Color(0xFFFF4757)
val BrandGold = Color(0xFFE7C27A)
val BoneLight = Color(0xFFF5F0E6)
val BoneMuted = Color(0xFFC4BEB2)

// Ground, stepped surfaces, and crisp shape boundaries
val ObsidianGround = Color(0xFF0B0B0F)
val InkBlack = Color(0xFF121318)
val CharcoalSurface = Color(0xFF171820)
val ElevatedCard = Color(0xFF20222C)
val ChromeBorder = Color(0xFF3A3E4E)

// Warm editorial surface & border tokens
val WarmPaper = Color(0xFF15161C)
val PureCard = Color(0xFF1E2029)
val SoftStone = Color(0xFF282B37)
val HairlineStone = Color(0xFF4B5063)
val MutedSlate = Color(0xFFC4BEB2)

// Semantic aliases so all screens share one centralized palette
val OnyxBlack = ObsidianGround
val CoralPulse = BrandRedTint
val EmeraldTrust = BrandGold
val TextPrimary = BoneLight
val TextSecondary = BoneMuted

private val AbihaniColorScheme = darkColorScheme(
    primary = BrandRed,
    onPrimary = BoneLight,
    primaryContainer = BrandRedDark,
    onPrimaryContainer = BoneLight,
    secondary = BrandGold,
    onSecondary = ObsidianGround,
    secondaryContainer = ElevatedCard,
    onSecondaryContainer = BrandGold,
    tertiary = BrandGold,
    onTertiary = ObsidianGround,
    background = ObsidianGround,
    onBackground = BoneLight,
    surface = ObsidianGround,
    onSurface = BoneLight,
    surfaceVariant = CharcoalSurface,
    onSurfaceVariant = BoneMuted,
    outline = ChromeBorder,
    outlineVariant = HairlineStone,
    error = BrandRedTint,
    onError = BoneLight
)

@Composable
fun AbihaniTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AbihaniColorScheme,
        content = content
    )
}

@Composable
fun AbihaniExpressTheme(content: @Composable () -> Unit) {
    AbihaniTheme(content = content)
}
