package com.ninonime.app.ui.cover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.WatchEntry
import com.ninonime.app.data.source.drama.DramaCovers
import com.ninonime.app.data.source.samehadaku.SamehadakuSource
import com.ninonime.app.ui.common.CoverImage

/* Sampul bergaya PC: selalu tampil utuh, tidak dipotong. Banner, Top 10, dan New Update sengaja tidak memakai berkas di folder ini. */

/** Bentuk semua sampul: tegak 2:3. */
internal const val COVER_RATIO = 2f / 3f
internal val CoverShape = RoundedCornerShape(12.dp)

/**
 * Menampilkan gambar utuh. Beda tipis (sampul MyAnimeList 0,71 di kartu 0,67) dipaskan saja supaya tidak ada garis di tepinya; beda jauh
 * dibiarkan bersela, dan selanya diisi versi buram gambar itu.
 */
internal object NearFit : ContentScale {
    private const val SLACK = 1.08f

    fun fills(image: Float, place: Float): Boolean = maxOf(image, place) / minOf(image, place) <= SLACK

    override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor {
        val x = dstSize.width / srcSize.width; val y = dstSize.height / srcSize.height
        val fit = minOf(x, y)
        return if (maxOf(x, y) / fit <= SLACK) ScaleFactor(x, y) else ScaleFactor(fit, fit)
    }
}

/** Gambar [url] utuh di tempat berbentuk [ratio]. [cropWide] = gambar mendatar tetap dipotong memenuhi tempatnya (daftar Komiku hanya punya gambar mendatar). */
@Composable
internal fun WholeImage(url: String, modifier: Modifier = Modifier, headers: Map<String, String> = emptyMap(), ratio: Float = COVER_RATIO, cropWide: Boolean = false, onReady: () -> Unit = {}) {
    val ctx = LocalContext.current
    var shape by remember(url) { mutableStateOf<Float?>(null) }      // lebar : tinggi gambarnya, diketahui setelah termuat
    val r = shape
    val crop = cropWide && r != null && r > .9f
    val request = remember(url, headers) { ImageRequest.Builder(ctx).data(url).apply { headers.forEach { (k, v) -> addHeader(k, v) } }.crossfade(true).build() }
    Box(modifier) {
        if (r != null && !crop && !NearFit.fills(r, ratio)) {
            SoftCover(url, Modifier.fillMaxSize(), headers)
            Box(Modifier.fillMaxSize().background(Color(0x40080C14)))
        }
        AsyncImage(
            request, null, Modifier.fillMaxSize(), contentScale = if (crop) ContentScale.Crop else NearFit,
            onError = { DramaCovers.failed(url); SharpCovers.failed(url) },
            onSuccess = { s -> onReady(); val d = s.result.drawable; if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) shape = d.intrinsicWidth.toFloat() / d.intrinsicHeight },
        )
    }
}

/** Versi buram sampul: gambar yang sama dimuat dalam ukuran mungil lalu dibentangkan, jadi ringan di semua HP. */
@Composable
internal fun SoftCover(url: String, modifier: Modifier = Modifier, headers: Map<String, String> = emptyMap()) {
    if (url.isEmpty()) return
    val ctx = LocalContext.current
    val request = remember(url, headers) {
        ImageRequest.Builder(ctx).data(url).apply { headers.forEach { (k, v) -> addHeader(k, v) } }.size(16, 24).precision(Precision.EXACT).memoryCacheKey("soft|$url").crossfade(true).build()
    }
    AsyncImage(request, null, modifier, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
}

/** Sampul anime. Berkas di HP dan judul tanpa gambar memakai cara lama. */
@Composable
internal fun PosterImage(url: String, title: String, modifier: Modifier = Modifier) {
    if (BuildConfig.DEMO_DATA || !url.startsWith("http")) { CoverImage(url, title, modifier); return }
    // alamatnya bisa berganti ke sampul yang lebih tajam: yang lama tetap di bawah sampai yang baru tampil, jadi tidak berkedip
    var under by remember(title) { mutableStateOf("") }
    Box(modifier) {
        if (under.isNotEmpty() && under != url) WholeImage(under, Modifier.fillMaxSize())
        WholeImage(url, Modifier.fillMaxSize(), onReady = { under = url })
    }
}

/**
 * Alamat sampul tegak: poster Samehadaku yang ditemukan di latar belakang langsung menggantikan cuplikan episodenya, dan sampul Drama & Film
 * yang kosong atau gagal dimuat digantikan sampul judul yang sama dari sumber lain ([DramaCovers]). [sharp] = pakai sampul besar dari
 * [SharpCovers] bila sudah ada; dimatikan untuk latar buram dan warna halaman, yang tidak butuh gambar besar.
 */
@Composable
internal fun uprightCover(a: Anime, sharp: Boolean = true): String {
    if (a.category == ContentCategory.DRAMA) return dramaCover(a)
    if (sharp) SharpCovers.of(a)?.let { return it }
    val posters by SamehadakuSource.posterUpdates.collectAsState()
    return if (a.sourceId == "samehadaku") posters[a.sourceKey] ?: a.cover else a.cover
}

@Composable
private fun dramaCover(a: Anime): String {
    val swaps by DramaCovers.swaps.collectAsState()
    val slot = remember(a) { DramaCovers.slotOf(a) }
    if (a.cover.isBlank()) LaunchedEffect(slot) { DramaCovers.fill(a) }
    return swaps[slot] ?: a.cover
}

/** Sampul entri Riwayat; Drama & Film ikut memakai pengganti dari sumber lain. */
@Composable
internal fun watchCover(e: WatchEntry): String =
    if (e.category != ContentCategory.DRAMA) e.cover
    else dramaCover(remember(e.animeId, e.cover) { Anime(id = e.animeId, title = e.title, cover = e.cover, category = e.category, sourceId = e.sourceId, sourceKey = e.sourceKey) })

/** Sampul Drama & Film memenuhi tempatnya (banner Hub); gagal dimuat = pengganti dari sumber lain dicari. */
@Composable
internal fun DramaFillCover(a: Anime, modifier: Modifier = Modifier) {
    val url = uprightCover(a)
    if (BuildConfig.DEMO_DATA || !url.startsWith("http")) CoverImage(url, a.title, modifier)
    else AsyncImage(url, null, modifier, contentScale = ContentScale.Crop, onError = { DramaCovers.failed(url) })
}
