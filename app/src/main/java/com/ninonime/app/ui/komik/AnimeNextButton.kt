package com.ninonime.app.ui.komik

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeAsk
import com.ninonime.app.data.AnimeNext
import com.ninonime.app.ui.common.Glyph
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

/** Jalan dari halaman komik ke animenya. [back] terisi bila halaman ini dibuka dari animenya sendiri: cukup kembali ke sana. */
class WatchLink(val back: (() -> Unit)?, val open: (Anime?, AnimeAsk) -> Unit)

/** "Tonton Animenya": muncul menyusul setelah halamannya tampil, atau keterangan kecil bila animenya belum tayang. */
@Composable
internal fun AnimeNextButton(src: String, title: String, link: WatchLink) {
    val s = remember(src, title) { AnimeNext() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(s) { if (link.back == null) s.load(src, title) }
    val soon = s.soon
    AnimatedVisibility(link.back != null || s.ready || soon != null, enter = fadeIn() + expandVertically()) {
        if (link.back == null && !s.ready) Text(soon.orEmpty(), color = Nn.Mu, fontSize = 12.5.sp, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, start = 2.dp))
        else {
            val shape = RoundedCornerShape(14.dp)
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp).height(44.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Gold.copy(alpha = .45f), shape)
                    .clickable(enabled = !s.busy) { link.back?.invoke() ?: scope.launch { val a = s.open(); link.open(a, s.ask()) } },
                Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                if (s.busy) CircularProgressIndicator(Modifier.size(18.dp), color = Nn.Gold, strokeWidth = 2.dp) else Glyph("anime", Nn.Gold, size = 20.dp)
                Text(if (s.busy) "Mencari animenya…" else s.label, color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}
