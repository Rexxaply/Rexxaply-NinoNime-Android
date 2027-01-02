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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikPoster
import com.ninonime.app.data.komik.KomikUpright
import com.ninonime.app.ui.komik.KomikCover
import com.ninonime.app.ui.komik.scoreText
import com.ninonime.app.ui.theme.Nn

/**
 * Sampul komik utuh dan selalu tegak: gambar mendatar dari daftar Komiku diganti sampul dari halaman infonya. [w] = perkiraan lebarnya di layar (px).
 * [crop] = memenuhi tempatnya tanpa latar buram (Favorit komik); [onResult] melaporkan gambarnya termuat atau tidak, hanya untuk [crop].
 */
@Composable
internal fun ComicImage(src: String, id: String, cover: String, title: String, modifier: Modifier = Modifier, w: Int = 300, crop: Boolean = false, onResult: (Boolean) -> Unit = {}) {
    val flat = KomikUpright.flat(src, cover)
    val known = if (flat) KomikUpright.of(id) else null
    if (flat && known == null) {
        val dir = LocalContext.current.cacheDir
        LaunchedEffect(id) { KomikUpright.find(dir, id) }
        // selama dicarikan, tempatnya dibiarkan kosong supaya gambar mendatarnya tidak sempat berkedip
        if (!KomikUpright.gaveUp(id)) { Box(modifier.background(Nn.S2)); return }
    }
    val from = known ?: cover
    if (crop) { KomikCover(from, src, title, modifier, w, onResult); return }
    val url = remember(from, w) { KomikPoster.sharp(KomikImg.direct(from), w) }
    if (!url.startsWith("http")) { KomikCover(from, src, title, modifier, w); return }      // tanpa gambar atau berkas di HP
    val headers = remember(src, from) { KomikPoster.referer(src, from)?.let { mapOf("Referer" to it) }.orEmpty() }
    WholeImage(url, modifier, headers, cropWide = true)
}

/** Kartu komik bergaya PC: sampul utuh 2:3 berpita jenis, skor di sudut kanan, judul dua baris. */
@Composable
internal fun ComicItem(c: KomikItem, modifier: Modifier = Modifier, note: String = "", onClick: () -> Unit) {
    Column(modifier.clip(CoverShape).clickable(onClick = onClick), Arrangement.spacedBy(7.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(COVER_RATIO).clip(CoverShape).background(Nn.S2)) {
            ComicImage(c.src, c.id, c.cover, c.title, Modifier.fillMaxSize())
            TypeRibbon(c.type, Modifier.align(Alignment.TopStart))
            scoreText(c.score, c.src).takeIf { it.isNotEmpty() }?.let { CoverBadge(it, Modifier.align(Alignment.TopEnd).padding(6.dp)) }
        }
        // [note] (mis. chapter terbaru) menempel di bawah judul
        Column(Modifier.padding(bottom = 2.dp), Arrangement.spacedBy(2.dp)) {
            CoverTitle(c.title, least = if (note.isEmpty()) 2 else 1)
            if (note.isNotEmpty()) androidx.compose.material3.Text(note, color = Nn.Mu, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 2.dp))
        }
    }
}
