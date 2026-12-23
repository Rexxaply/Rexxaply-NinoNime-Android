package com.ninonime.desktop.ui.talk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.agoText

/** Pil DEV / MOD, warnanya sama dengan di HP. */
@Composable
internal fun RolePill(role: String) {
    val (label, a, b) = when (role) {
        "developer" -> Triple("DEV", Color(0xFFE0242B), Color(0xFF7B3FF2))
        "moderator" -> Triple("MOD", Color(0xFF1E9E6A), Color(0xFF127048))
        else -> return
    }
    Text(label, Modifier.background(Brush.linearGradient(listOf(a, b)), RoundedCornerShape(7.dp)).padding(horizontal = 6.dp, vertical = 1.dp), Color.White, 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = .6.sp, maxLines = 1, softWrap = false)
}

internal fun ago(ms: Long?): String = if (ms == null) "" else agoText(((System.currentTimeMillis() - ms) / 3_600_000L).coerceAtLeast(0))
