package com.ninonime.desktop.theme

import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Jakarta = FontFamily(
    Font("font/PlusJakartaSans-Regular.ttf", FontWeight.Normal),
    Font("font/PlusJakartaSans-Bold.ttf", FontWeight.Bold),
)

private val scheme = darkColorScheme(
    primary = Nn.Red, onPrimary = Color.White, secondary = Nn.Gold, onSecondary = Color(0xFF2A1600),
    background = Nn.Bg, onBackground = Nn.Tx, surface = Nn.S1, onSurface = Nn.Tx, surfaceVariant = Nn.S2, onSurfaceVariant = Nn.Mu,
    outline = Nn.Line, error = Nn.RedT,
)

private val scrollbar = ScrollbarStyle(
    minimalHeight = 44.dp, thickness = 8.dp, shape = RoundedCornerShape(4.dp), hoverDurationMillis = 200,
    unhoverColor = Color(0x3DFFFFFF), hoverColor = Color(0x80FFFFFF),
)

@Composable
fun NinoTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme) {
    CompositionLocalProvider(
        LocalScrollbarStyle provides scrollbar,
        LocalContentColor provides Nn.Tx,
        LocalTextStyle provides TextStyle(fontFamily = Jakarta, fontSize = 14.sp, color = Nn.Tx),
        content = content,
    )
}
