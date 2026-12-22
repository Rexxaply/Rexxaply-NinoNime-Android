package com.ninonime.app.ui.quotes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn

/** Kutipan NinoNime yang sedang tampil: acak tiap aplikasi dibuka, bertahan selama aplikasi terbuka. */
internal object AnimeQuoteState {
    var index by mutableIntStateOf(ANIME_QUOTES.indices.random())
}

private val LINE = 20.sp

/**
 * Kutipan di bawah banner Beranda (Mode Tonton & Mode Baca): hanya teks, ketuk untuk kutipan lain.
 * Tingginya selalu dua baris supaya bagian di bawahnya tidak naik-turun saat kutipan berganti.
 */
@Composable
internal fun QuoteLine(quotes: List<String>, index: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val twoLines = with(LocalDensity.current) { (LINE * 2).toDp() }
    AnimatedContent(
        index, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "quote",
        modifier = modifier.fillMaxWidth().clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Ganti kutipan",
        ) { onChange((index + 1) % quotes.size) },
    ) { i ->
        Box(Modifier.fillMaxWidth().heightIn(min = twoLines), contentAlignment = Alignment.CenterStart) {
            Text(
                quotes[i], color = Nn.Soft,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp, lineHeight = LINE, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium),
            )
        }
    }
}
