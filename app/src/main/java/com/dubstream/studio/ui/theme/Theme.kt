package com.dubstream.studio.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object DubColors {
    val BgObsidian = Color(0xFF06080F)
    val GlassSurface = Color(0xFF121826)
    val GlassCard = Color(0xFF1A2236)
    val BorderSoft = Color(0x22FFFFFF)
    val BorderBright = Color(0x44FFFFFF)
    val RoseNeon = Color(0xFFFF2E63)
    val OrangeGlow = Color(0xFFFF6B35)
    val CyanNeon = Color(0xFF38BDF8)
    val Emerald = Color(0xFF22C55E)
    val TextPrimary = Color(0xFFF5F7FF)
    val TextMuted = Color(0xFF97A3BA)
}

private val StudioColorScheme = darkColorScheme(
    primary = DubColors.RoseNeon,
    secondary = DubColors.CyanNeon,
    tertiary = DubColors.OrangeGlow,
    background = DubColors.BgObsidian,
    surface = DubColors.GlassSurface,
    surfaceVariant = DubColors.GlassCard,
    onPrimary = Color.White,
    onBackground = DubColors.TextPrimary,
    onSurface = DubColors.TextPrimary,
    onSurfaceVariant = DubColors.TextMuted,
    outline = DubColors.BorderSoft
)

@Composable
fun DubStreamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioColorScheme,
        content = content
    )
}
