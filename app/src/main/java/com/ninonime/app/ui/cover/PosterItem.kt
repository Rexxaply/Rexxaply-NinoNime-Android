package com.ninonime.app.ui.cover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpSummary
import com.ninonime.app.data.MatureMode
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.rememberCardDecor
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.screens.DonghuaTag
import com.ninonime.app.ui.screens.MatureTag
import com.ninonime.app.ui.screens.MatureVeil
import com.ninonime.app.ui.screens.matureBlur
import com.ninonime.app.ui.theme.Nn

/** Lebar kartu di rak yang digeser: sedikit lebih besar di tablet. */
@Composable
internal fun shelfWidth(): Dp = if (LocalConfiguration.current.screenWidthDp >= 600) 136.dp else 112.dp

/** Kartu sampul bergaya PC: gambar utuh 2:3, satu lencana, judul dua baris. [from] = asal kartu untuk animasi sampul terbang. */
@Composable
internal fun PosterItem(a: Anime, ep: EpSummary?, modifier: Modifier = Modifier, from: String = "grid", label: String? = null, showCat: Boolean = false, onOpen: () -> Unit = {}) {
    val open = LocalOpenAnime.current
    val key = coverKey(a.id, from)
    val decor = rememberCardDecor(key)
    val go = { onOpen(); open(a, from) }
    // 18+ yang belum dikonfirmasi: tanya usia dulu, Info baru dibuka setelah disetujui
    Column(modifier.clickable { if (a.category == ContentCategory.MATURE) MatureMode.gate(go) else go() }, Arrangement.spacedBy(7.dp)) {
        Box(Modifier.fillMaxWidth().sharedCover(key).aspectRatio(COVER_RATIO).clip(CoverShape).background(Nn.S2)) {
            PosterImage(uprightCover(a), a.title, Modifier.fillMaxSize().matureBlur(a))
            val fade = Modifier.graphicsLayer { alpha = decor.value }
            EpisodeBadge(a, ep, label, Modifier.align(Alignment.TopStart).padding(6.dp).then(fade))
            // daftar campuran: penanda kecil untuk Donghua
            if (showCat && a.category == ContentCategory.DONGHUA) DonghuaTag(8f, Modifier.align(Alignment.BottomEnd).padding(6.dp).then(fade))
            if (a.category == ContentCategory.MATURE) MatureTag(8f, Modifier.align(Alignment.BottomEnd).padding(6.dp).then(fade))
            MatureVeil(a)
        }
        CoverTitle(a.title)
    }
}
