package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.MangaAsk
import com.ninonime.app.data.MangaNext
import com.ninonime.app.data.MangaTarget
import com.ninonime.app.ui.common.Glyph
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

/** Buka komik dari halaman anime. Komik null = tidak ada di sumber mana pun: pencarian Ninokuu dibuka dengan bekal di sampingnya. */
val LocalOpenManga = compositionLocalOf<(MangaTarget?, MangaAsk) -> Unit> { { _, _ -> } }

/** Terisi bila halaman Info ini dibuka dari halaman komiknya sendiri: "Lanjut ke Manga" cukup kembali ke sana, tanpa menumpuk halaman baru. */
val LocalMangaBelow = compositionLocalOf<(() -> Unit)?> { null }

/** "Lanjut ke Manga" di halaman Info anime; chapternya menyusul tanpa mengubah ukuran tombol. */
@Composable
internal fun MangaNextButton(s: MangaNext, modifier: Modifier = Modifier) {
    val go = LocalOpenManga.current
    val below = LocalMangaBelow.current
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(14.dp)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Gold.copy(alpha = .45f), shape)
                .clickable(enabled = !s.busy) { below?.invoke() ?: scope.launch { val t = s.open(); go(t, s.ask()) } }.padding(vertical = 13.dp, horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (s.busy) CircularProgressIndicator(Modifier.padding(1.dp).size(18.dp), color = Nn.Gold, strokeWidth = 2.dp)
            else Glyph("manga", Nn.Gold, size = 20.dp)
            Text(if (s.busy) "Mencari manganya…" else s.label, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        s.note?.let { Text(it, color = Nn.Mu, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 2.dp)) }
    }
}
