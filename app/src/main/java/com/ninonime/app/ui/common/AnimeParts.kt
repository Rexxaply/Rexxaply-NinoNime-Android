package com.ninonime.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ninonime.app.BuildConfig
import com.ninonime.app.R
import com.ninonime.app.data.Anime
import com.ninonime.app.data.fmtScore
import com.ninonime.app.data.statusName
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Sampul anime. Versi demo selalu memakai sampul NinoNime; tanpa gambar → huruf pertama judul. */
@Composable
fun Cover(url: String, title: String, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Nn.S2), contentAlignment = Alignment.Center) {
        val model: Any? = if (BuildConfig.DEMO_DATA) R.drawable.demo_cover else url.ifEmpty { null }
        if (model != null) AsyncImage(model, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(title.trim().take(1).uppercase().ifEmpty { "?" }, color = Nn.Mu, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        content()
    }
}

/** Gambar sampul saja (tanpa bingkai/sudut): untuk kartu yang menggambar bentuknya sendiri. */
@Composable
fun CoverImage(url: String, title: String, modifier: Modifier = Modifier) {
    val isLocal = url.startsWith("file:") || url.startsWith("content:") || url.startsWith("cbz:")
    val model: Any? = if (BuildConfig.DEMO_DATA && !isLocal) R.drawable.demo_cover else url.ifEmpty { null }
    if (model != null) AsyncImage(model, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
    else Box(modifier.background(Nn.S2), contentAlignment = Alignment.Center) {
        Text(title.trim().take(1).uppercase().ifEmpty { "?" }, color = Nn.Mu, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/**
 * Sampul resolusi tinggi untuk kartu besar: mencoba versi asli/besar ([hdCoverUrl]) dengan ukuran decode sampai 900×1280 dan
 * filter kualitas tinggi (sampul diperbesar/zoom di carousel). Bila versi besar gagal dimuat, otomatis kembali ke URL asli.
 * [onReady] dipanggil saat gambarnya tampil, atau saat semuanya gagal.
 */
@Composable
fun HdCoverImage(url: String, title: String, modifier: Modifier = Modifier, maxW: Int = 900, onReady: () -> Unit = {}) {
    if (BuildConfig.DEMO_DATA || url.isBlank()) { LaunchedEffect(url) { onReady() }; CoverImage(url, title, modifier); return }
    val hd = remember(url) { com.ninonime.app.data.source.hdCoverUrl(url) }
    var useHd by remember(url) { mutableStateOf(hd != url) }
    val req = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
        .data(if (useHd) hd else url).size(maxW.coerceIn(360, 900).let { w -> coil.size.Size(w, w * 64 / 45) }).crossfade(false).build()
    AsyncImage(
        req, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop,
        filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
        onSuccess = { onReady() }, onError = { if (useHd) useHd = false else onReady() },
    )
}

/** Foto profil pengguna: selalu memuat URL aslinya (tidak ikut diganti sampul demo pada build DEMO_DATA). */
@Composable
fun AvatarImage(url: String, modifier: Modifier = Modifier) =
    AsyncImage(url, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)

/** Lencana skor ★ 8,45 di pojok sampul (class .cv-score di web). */
@Composable
fun ScoreBadge(score: Double?, modifier: Modifier = Modifier) {
    val t = fmtScore(score); if (t.isEmpty()) return
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xCC0B1018)).padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(NnIcons.get("star", 2f), null, tint = Nn.Gold, modifier = Modifier.size(10.dp))
        Text(t, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
    }
}

/** Kartu anime di grid (class .an-card di web): sampul, label Tayang, skor, jumlah episode, judul, jenis · tahun. */
@Composable
fun AnimeCard(a: Anime, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    Column(modifier.clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Cover(a.cover, a.title, Modifier.fillMaxWidth().aspectRatio23()) {
            if (statusName(a) == "Ongoing") Text(      // sama dengan status di Info (anime yang sudah habis episodenya tidak lagi "Tayang")
                "Tayang", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(7.dp)).background(Nn.Red).padding(horizontal = 6.dp, vertical = 2.dp),
            )
            ScoreBadge(a.score, Modifier.align(Alignment.TopEnd).padding(6.dp))
            a.eps?.let {
                Text(
                    "$it eps", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Nn.Tx,
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xCC0B1018)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Text(a.title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(a.type.ifEmpty { null }, a.year?.toString()).joinToString(" · "), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), maxLines = 1)
    }
}

/** Sampul berbentuk potret 2:3 (tinggi = 1,5 × lebar). */
fun Modifier.aspectRatio23(): Modifier = this.then(Modifier.aspectRatio(2f / 3f))
