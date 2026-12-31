package com.ninonime.app.ui.komik

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ninonime.app.R
import com.ninonime.app.data.AppMode
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikDirect
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikPoster
import com.ninonime.app.ui.screens.ChatButton
import com.ninonime.app.ui.screens.NotifBell
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Sumber yang tidak memberi skor (Ninokuu: NO_SCORE). */
private val NO_SCORE = setOf("komiku")

/** Skor "7,0" (koma, 1 desimal) atau "" bila tidak ada / sumber tanpa skor. */
fun scoreText(score: String, src: String): String {
    if (src in NO_SCORE) return ""
    val v = score.replace(',', '.').toDoubleOrNull() ?: return ""
    if (v <= 0 || v > 10) return ""
    return String.format(java.util.Locale("id"), "%.1f", v)
}

fun typeName(t: String): String = when (t.lowercase()) { "manga" -> "Manga"; "manhwa" -> "Manhwa"; "manhua" -> "Manhua"; else -> t.replaceFirstChar { it.uppercase() } }
fun srcName(id: String): String = KOMIK_SOURCES.firstOrNull { it.id == id }?.name ?: id

/** Permintaan gambar sampul dengan Referer yang cocok untuk sumbernya. */
internal fun coverRequest(ctx: android.content.Context, url: String, src: String, w: Int): ImageRequest =
    ImageRequest.Builder(ctx).data(KomikPoster.sharp(KomikImg.direct(url), w)).apply { KomikPoster.referer(src, url)?.let { addHeader("Referer", it) } }.crossfade(true).build()

/** Sampul komik: dimuat langsung dari situs asal dengan Referer yang cocok (tidak lewat Supabase). [w] = perkiraan lebar gambarnya di layar (px). [onReady] = gambarnya tampil atau gagal. [onResult] = berhasil atau tidak (gambar kosong = tidak). */
@Composable
fun KomikCover(url: String, src: String, title: String, modifier: Modifier = Modifier, w: Int = 300, onResult: (Boolean) -> Unit = {}, onReady: () -> Unit = {}) {
    val real = remember(url, w) { KomikPoster.sharp(KomikImg.direct(url), w) }
    if (real.isEmpty()) {
        LaunchedEffect(url) { onReady(); onResult(false) }
        Box(modifier.background(Nn.S2), contentAlignment = Alignment.Center) {
            Text(title.trim().take(1).uppercase().ifEmpty { "?" }, color = Nn.Mu, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        }
        return
    }
    val ctx = LocalContext.current
    AsyncImage(
        coverRequest(ctx, url, src, w), contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop,
        onSuccess = { onReady(); onResult(true) }, onError = { onReady(); onResult(false) },
    )
}

/**
 * Gambar banner Beranda: menunggu poster tajam dari [KomikPoster] (selama itu banner menampilkan animasi pemuatnya sendiri), lalu cadangan ke
 * gambar daftarnya bila posternya gagal dimuat. Potongannya condong ke atas supaya wajah di poster tidak tertutup judul.
 */
@Composable
fun KomikBannerImage(item: KomikItem, modifier: Modifier = Modifier, onReady: () -> Unit = {}) {
    val key = "${item.src}|${item.id}"
    val url = KomikPoster.urls[key] ?: return
    var broken by remember(url) { mutableStateOf(false) }
    if (broken) { KomikCover(item.cover, item.src, item.title, modifier, 600, onReady = onReady); return }
    val ctx = LocalContext.current
    fun request(w: Int, h: Int) = ImageRequest.Builder(ctx).data(url).size(w, h).crossfade(false).apply {
        if ("anilist.co" !in url) KomikPoster.referer(item.src, item.cover)?.let { addHeader("Referer", it) }
    }.build()
    val high = androidx.compose.ui.graphics.FilterQuality.High
    if (KomikPoster.small[key] == true) Box(modifier) {
        // gambarnya kecil dan tidak ada yang lebih besar: utuh di tengah, latarnya gambar yang sama dalam ukuran mungil (jadi buram halus)
        AsyncImage(request(20, 28), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = high)
        Box(Modifier.fillMaxSize().background(Color(0x66080C14)))
        AsyncImage(
            request(1080, 1620), null, Modifier.align(Alignment.Center).fillMaxHeight(.56f).aspectRatio(.7f).clip(RoundedCornerShape(14.dp)),
            contentScale = ContentScale.Crop, filterQuality = high, onSuccess = { onReady() }, onError = { broken = true },
        )
    } else AsyncImage(
        request(1080, 1620), null, modifier, contentScale = ContentScale.Crop, alignment = androidx.compose.ui.BiasAlignment(0f, -.45f),
        filterQuality = high, onSuccess = { onReady() }, onError = { broken = true },
    )
}

/** Lencana skor "★ 7,0" di pojok poster. */
@Composable
fun ScoreTag(score: String, src: String, modifier: Modifier = Modifier) {
    val t = scoreText(score, src); if (t.isEmpty()) return
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xCC0B1018)).padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(NnIcons.get("star", 2f), null, tint = Nn.Gold, modifier = Modifier.size(10.dp))
        Text(t, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
    }
}

/** Kartu rak New Update (Ninokuu .gcard): poster + skor kanan atas, judul di bawah, tipe di bawah judul. */
@Composable
fun KomikCard(item: KomikItem, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.72f).bookCover(item.src, item.id, 12.dp) { m -> KomikCover(item.cover, item.src, item.title, m) }.clip(RoundedCornerShape(12.dp)).background(Nn.S2)) {
            KomikCover(item.cover, item.src, item.title, Modifier.fillMaxSize())
            ScoreTag(item.score, item.src, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Text(item.title, color = Nn.Tx, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp, bottom = 4.dp))
        if (item.type.isNotEmpty()) Text(typeName(item.type), color = Nn.Mu, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(start = 1.dp, top = 1.dp))
    }
}

/** Baris ringkas (tampilan daftar, Ninokuu .mn-row): sampul kecil, judul, "Sumber · Tipe". */
@Composable
fun KomikRowCard(item: KomikItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        com.ninonime.app.ui.cover.ComicImage(item.src, item.id, item.cover, item.title, Modifier.size(width = 44.dp, height = 66.dp).clip(RoundedCornerShape(8.dp)).background(Nn.S2))
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Nn.Ok))
                Text(listOf(srcName(item.src), typeName(item.type)).filter { it.isNotEmpty() }.joinToString(" · "), color = Nn.Mu, fontSize = 11.5.sp, maxLines = 1)
            }
        }
    }
}

/** Chip biasa (outline; aktif merah muda). */
@Composable
fun KomikChip(label: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        label, color = if (on) Nn.RedT else Nn.Mu, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier.clip(shape).background(if (on) Color(0x29E0242B) else Nn.S1).border(BorderStroke(1.dp, if (on) Color(0x66E0242B) else Nn.Line), shape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
        maxLines = 1,
    )
}

/** Chip tipe (Semua/Manga/…): aktif = putih solid teks gelap (Ninokuu .chip.on). */
@Composable
fun TypeChip(label: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val bg by animateColorAsState(if (on) Color.White else Nn.S1, tween(160), label = "tc")
    Text(
        label, color = if (on) Nn.Bg else Nn.Soft, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
        modifier = Modifier.clip(shape).background(bg).border(1.dp, if (on) Color.White else Nn.Line, shape).clickable(onClick = onClick).padding(horizontal = 15.dp, vertical = 7.dp),
    )
}

/**
 * Pemilih sumber gaya Ninokuu (.seg): satu wadah membulat menyatu, sumber aktif merah solid teks putih.
 * Sumber yang belum siap (WestManga) hanya memunculkan toast.
 */
@Composable
fun SourceSegmented(cur: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val track = rememberMorphTrack()
    val sel = KOMIK_SOURCES.indexOfFirst { it.id == cur }.coerceAtLeast(0)
    Box(modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(4.dp)) {
        // kapsul merah yang meregang dari pilihan lama ke pilihan baru (morph ala iOS)
        MorphPill(track, sel, Nn.Red, 11.dp, Modifier.height(34.dp))
        // 5 sumber selalu muat dalam satu baris (lebar sama, tanpa geser); nama panjang mengecil lewat ukuran huruf
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            KOMIK_SOURCES.forEachIndexed { i, s ->
                val on = s.id == cur
                val tx = androidx.compose.ui.graphics.lerp(Nn.Mu, Color.White, track.cover(i))
                Box(
                    Modifier.weight(1f).track(track, i).height(34.dp).clip(RoundedCornerShape(11.dp))
                        .clickable(remember { MutableInteractionSource() }, null) { if (s.ready) onPick(s.id) else com.ninonime.app.ui.common.NnToast.show("${s.name} menyusul di tahap berikutnya.") }
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(s.name, color = tx, fontSize = 10.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false, letterSpacing = (-.1).sp) }
            }
        }
    }
}

/** Kepala Mode Baca: logo Ninokuu (Beranda) atau judul halaman; di kanan tombol Beralih, Chat Publik, lonceng. */
@Composable
fun KomikHeader(title: String? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        if (title == null) Image(painterResource(R.drawable.nk_wordmark), contentDescription = "Ninokuu", modifier = Modifier.height(40.dp))      // 40dp: tampak sebesar logo NinoNime (gambar NinoNime punya ruang kosong di tepinya)
        else Text(title, color = Nn.Tx, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SwitchModeButton(toRead = false); ChatButton(); NotifBell()
        }
    }
}

/**
 * Tombol beralih mode, di kiri tombol Chat: kotak ikon 42dp seragam dengan Chat & Lonceng, berisi logo mini aplikasi tujuan
 * dan lencana panah-tukar emas kecil di pojok. Gerbang tertutup (build main) → titik emas + dialog "Segera hadir".
 */
@Composable
fun SwitchModeButton(toRead: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    val soon = toRead && !com.ninonime.app.data.komik.KomikConfig.open
    Box(
        modifier.size(42.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable { AppMode.requestSwitch() }
            .semantics { contentDescription = if (soon) "Ninokuu segera hadir" else "Beralih ke " + if (toRead) "Ninokuu" else "NinoNime" },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(if (toRead) com.ninonime.app.R.drawable.nk_logo else com.ninonime.app.R.drawable.nn_icon), null,
            modifier = Modifier.size(if (toRead) 26.dp else 24.dp).clip(RoundedCornerShape(7.dp)),
        )
        // lencana tukar (emas) di pojok kanan bawah
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 4.dp).size(13.dp).clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFFFFE9A3), Nn.Gold))).border(1.dp, Nn.S1, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(KomikIcons.get("swap", 3f), null, tint = Color(0xFF2A1600), modifier = Modifier.size(8.dp)) }
        if (soon) Box(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp).size(7.dp).clip(CircleShape).background(Nn.Gold))
    }
}

/** Tombol ikon persegi membulat (urutan, tata letak, filter). [badge] = angka kecil merah (jumlah filter aktif). */
@Composable
fun KomikIconBtn(icon: String, desc: String, on: Boolean = false, size: Dp = 36.dp, badge: Int = 0, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box {
        Box(
            Modifier.size(size).clip(shape).background(if (on) Color(0x29E0242B) else Nn.S1).border(1.dp, if (on) Color(0x66E0242B) else Nn.Line, shape).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(KomikIcons.get(icon), desc, tint = if (on) Nn.RedT else Nn.Tx, modifier = Modifier.size(17.dp)) }
        if (badge > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 0.dp).size(16.dp).clip(CircleShape).background(Nn.Red), contentAlignment = Alignment.Center) {
            Text("$badge", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Pilihan tampilan & kategori yang dibagi antara Beranda dan Pencarian (bertahan selama aplikasi terbuka). */
object KomikBrowseState {
    var listLayout by mutableStateOf(false)
    /** Dari "Jelajah kategori"/"Lihat semua" di Beranda: diterapkan Pencarian sekali lalu dikosongkan. */
    var pendingType by mutableStateOf<String?>(null)
    var pendingSrc by mutableStateOf<String?>(null)
}

/** Kilau kerangka (shimmer) untuk muatan: satu nilai bersama, digambar sebagai gradien bergeser. */
@Composable
fun shimmerBrush(): Brush {
    val t = rememberInfiniteTransition(label = "shim")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "shimX")
    return Brush.linearGradient(
        listOf(Nn.S1, Color(0xFF222C3B), Nn.S1),
        start = androidx.compose.ui.geometry.Offset(x * 600f - 300f, 0f), end = androidx.compose.ui.geometry.Offset(x * 600f + 300f, 300f),
    )
}

/** Kerangka kartu grid (poster + 2 baris teks). [ratio] = bentuk sampulnya. */
@Composable
fun SkeletonCard(brush: Brush, ratio: Float = com.ninonime.app.ui.cover.COVER_RATIO) {
    Column {
        Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(12.dp)).background(brush))
        Box(Modifier.padding(top = 8.dp).fillMaxWidth(0.85f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(brush))
        Box(Modifier.padding(top = 6.dp).fillMaxWidth(0.45f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(brush))
    }
}

/** Kerangka baris (tampilan daftar). */
@Composable
fun SkeletonRow(brush: Brush) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 44.dp, height = 66.dp).clip(RoundedCornerShape(8.dp)).background(brush))
        Column(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth(0.7f).height(11.dp).clip(RoundedCornerShape(5.dp)).background(brush))
            Box(Modifier.padding(top = 7.dp).fillMaxWidth(0.35f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(brush))
        }
    }
}

@Composable
fun KomikLoading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp)) }
}

@Composable
fun KomikMessage(text: String, retry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, color = Nn.Mu, fontSize = 13.sp)
        if (retry != null) {
            Spacer(Modifier.height(10.dp))
            Text("Coba lagi", color = Nn.Gold, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(CircleShape).clickable(onClick = retry).padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}
