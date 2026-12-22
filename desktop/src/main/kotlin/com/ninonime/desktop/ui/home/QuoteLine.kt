package com.ninonime.desktop.ui.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.quotes.ANIME_QUOTES
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn

/** Kutipan hari itu; daftar kutipannya milik bersama dengan HP. */
@Composable
fun QuoteLine() {
    val m = LocalMetrics.current
    val i = (java.time.LocalDate.now().toEpochDay() % ANIME_QUOTES.size).toInt()
    Text(ANIME_QUOTES[i], Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), fontSize = m.text.sp, lineHeight = (m.text * 1.5f).sp, fontStyle = FontStyle.Italic, color = Nn.Soft, textAlign = TextAlign.Center)
}
