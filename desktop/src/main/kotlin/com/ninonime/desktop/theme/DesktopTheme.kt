package com.ninonime.desktop.theme

import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object NinoColors {
    val Bg = Color(0xFF0B0D12)
    val Surface = Color(0xFF12151C)
    val SurfaceHigh = Color(0xFF1B2029)
    val Outline = Color(0xFF2A303C)
    val Accent = Color(0xFF8B7CFF)
    val TextPrimary = Color(0xFFF2F4F8)
    val TextMuted = Color(0xFF98A1B3)
    val Star = Color(0xFFFFC857)
}

private val scheme = darkColorScheme(
    primary = NinoColors.Accent,
    onPrimary = Color(0xFF10101A),
    background = NinoColors.Bg,
    onBackground = NinoColors.TextPrimary,
    surface = NinoColors.Surface,
    onSurface = NinoColors.TextPrimary,
    surfaceVariant = NinoColors.SurfaceHigh,
    onSurfaceVariant = NinoColors.TextMuted,
    outline = NinoColors.Outline,
)

private val scrollbar = ScrollbarStyle(
    minimalHeight = 40.dp,
    thickness = 8.dp,
    shape = RoundedCornerShape(4.dp),
    hoverDurationMillis = 200,
    unhoverColor = Color(0x44FFFFFF),
    hoverColor = Color(0x88FFFFFF),
)

@Composable
fun DesktopTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalScrollbarStyle provides scrollbar, content = content)
    }
}
