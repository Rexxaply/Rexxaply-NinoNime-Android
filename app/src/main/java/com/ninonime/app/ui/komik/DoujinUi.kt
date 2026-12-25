package com.ninonime.app.ui.komik

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ninonime.app.ui.cover.WholeImage
import com.ninonime.app.ui.cover.TypeRibbon
import com.ninonime.app.ui.cover.CoverTitle
import com.ninonime.app.ui.cover.CoverShape
import com.ninonime.app.ui.cover.CoverBadge
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.komik.DoujinItem
import com.ninonime.app.data.komik.DoujinPageToken
import com.ninonime.app.data.komik.DoujindesuParser
import com.ninonime.app.data.komik.DoujindesuSource
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

internal val DoujinAccent = Nn.Red
internal val DoujinGlassBg = Color(0xCC141B27)
internal val DoujinGlassBorder = Color(0x26FFFFFF)

/** Jumlah kolom grid responsif seragam (HP: 3 kolom, tablet: 4–5 kolom) dipakai di Beranda 18+, Favorit 18+, See More, & Pencarian. */
@Composable
internal fun doujinGridCols(): Int {
    val w = LocalConfiguration.current.screenWidthDp
    return when {
        w >= 840 -> 5
        w >= 600 -> 4
        else -> 3
    }
}

/** Kerangka shimmer grid selaras dengan base Ninokuu (`SkeletonCard` + `shimmerBrush`). */
@Composable
internal fun DoujinGridSkeleton(cols: Int, rows: Int = 3, modifier: Modifier = Modifier) {
    val brush = shimmerBrush()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(cols) { Box(Modifier.weight(1f)) { SkeletonCard(brush) } }
            }
        }
    }
}

/**
 * Penjaga `FLAG_SECURE` berbasis penghitung referensi agar perpindahan antar layar 18+
 * (mis. dari Folder 18+ → Detail 18+ → Reader 18+ lalu kembali) tidak pernah melepas proteksi layar di tengah jalan.
 */
internal object SecureScreenGuard {
    private var refs = 0

    fun acquire(activity: Activity?) {
        activity ?: return
        if (refs == 0) activity.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        refs++
    }

    fun release(activity: Activity?) {
        activity ?: return
        refs = (refs - 1).coerceAtLeast(0)
        if (refs == 0) activity.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Aktifkan `WindowManager.LayoutParams.FLAG_SECURE` selama composable berada di ruang 18+. */
@Composable
fun SecureScreenEffect(enabled: Boolean = true) {
    val ctx = LocalContext.current
    DisposableEffect(enabled, ctx) {
        val act = ctx.findActivity()
        if (enabled) SecureScreenGuard.acquire(act)
        onDispose {
            if (enabled) SecureScreenGuard.release(act)
        }
    }
}

/** Lencana kecil "18+" seragam dengan NinoNime. */
@Composable
internal fun DoujinTag(fs: Float = 10f, modifier: Modifier = Modifier) = Text(
    "18+",
    fontSize = fs.sp,
    lineHeight = (fs * 1.2f).sp,
    fontWeight = FontWeight.ExtraBold,
    color = Color.White,
    maxLines = 1,
    softWrap = false,
    modifier = modifier
        .clip(RoundedCornerShape(5.dp))
        .background(DoujinAccent)
        .padding(horizontal = 5.dp, vertical = 1.5.dp),
)

/**
 * Sampul komik 18+ dengan header anti-hotlink (`Referer: https://doujin.desu.xxx/` + `User-Agent` valid)
 * serta efek blur + penutup kunci otomatis bila usia belum dikonfirmasi pada sesi ini. [whole] = gambar utuh di kartu 2:3, tidak dipotong.
 */
@Composable
fun DoujinCover(url: String, title: String, modifier: Modifier = Modifier, smallVeil: Boolean = true, whole: Boolean = false) {
    val veiled = !MatureMode.confirmed
    val ctx = LocalContext.current
    Box(modifier.background(Nn.S2), contentAlignment = Alignment.Center) {
        if (url.isBlank()) {
            Text(
                title.trim().take(1).uppercase().ifEmpty { "?" },
                color = Nn.Mu,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        } else if (whole) {
            val headers = remember(DoujindesuSource.referer) { mapOf("Referer" to DoujindesuSource.referer, "User-Agent" to SourceHttp.UA) }
            WholeImage(url, Modifier.fillMaxSize().let { if (veiled) it.blur(18.dp) else it }, headers)
        } else {
            val req = remember(url, DoujindesuSource.referer) {
                ImageRequest.Builder(ctx)
                    .data(url)
                    .addHeader("Referer", DoujindesuSource.referer)
                    .addHeader("User-Agent", SourceHttp.UA)
                    .crossfade(true)
                    .build()
            }
            AsyncImage(
                model = req,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().let { if (veiled) it.blur(18.dp) else it },
                contentScale = ContentScale.Crop,
            )
        }
        if (veiled) {
            Box(Modifier.matchParentSize().background(Color(0xCC0B1018)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier.size(if (smallVeil) 28.dp else 36.dp)
                            .clip(CircleShape)
                            .background(DoujinAccent.copy(alpha = 0.22f))
                            .border(1.dp, DoujinAccent.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(NnIcons.get("lock", 2.2f), null, tint = Color.White, modifier = Modifier.size(if (smallVeil) 14.dp else 18.dp))
                    }
                    Text("18+", fontSize = if (smallVeil) 10.sp else 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                }
            }
        }
    }
}

/** Kartu grid sampul 18+ seragam dengan base Ninokuu (`KomikCard` + `LibCard`): sampul utuh 2:3, pita jenis, lencana Terbaru/Dibaca/Baru, & tombol hati opsional. */
@Composable
internal fun DoujinGridCard(
    item: DoujinItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleFav: (() -> Unit)? = null,
) {
    val isFav = com.ninonime.app.data.komik.DoujinLibrary.favs.any { it.slug == item.slug }
    val histItem = com.ninonime.app.data.komik.DoujinLibrary.history.firstOrNull { it.slug == item.slug }
    val track = com.ninonime.app.data.komik.DoujinLibrary.tracks[item.slug]
    val lastReadNum = histItem?.lastChapterNum?.takeIf { it.isNotBlank() }
        ?: track?.lastChapterLabel?.takeIf { it.isNotBlank() }
    val showNewUpdate = DoujindesuParser.hasNewUpdate(item.latestChapter, lastReadNum, item.latestChapterAtMs)

    Column(modifier.clip(CoverShape).clickable(onClick = onClick), Arrangement.spacedBy(7.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(COVER_RATIO).clip(CoverShape).background(Nn.S2)) {
            DoujinCover(item.cover, item.title, Modifier.fillMaxSize(), whole = true)
            TypeRibbon(item.type, Modifier.align(Alignment.TopStart))
            // ikon hati: judul ini favorit, atau bisa dihapus/ditambah langsung dari kartunya
            if (isFav || onToggleFav != null) Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(CircleShape).background(Color(0xDB0B1018))
                    .let { if (onToggleFav != null) it.clickable(onClick = onToggleFav) else it },
                contentAlignment = Alignment.Center,
            ) {
                Icon(NnIcons.get(if (isFav) "heartF" else "heart", 2f), if (onToggleFav != null) "Hapus dari Favorit 18+" else null, tint = if (isFav) Nn.Red else Nn.Soft, modifier = Modifier.size(12.dp))
            }
            Column(Modifier.align(Alignment.BottomStart).padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (showNewUpdate) CoverBadge("Baru", color = Color(0xFF2A1600), back = Nn.Gold, size = 9f)
                if (item.latestChapter.isNotBlank()) CoverBadge("Terbaru ${item.latestChapter}", color = Color.White, back = Nn.Red, size = 9f)
                CoverBadge(if (lastReadNum != null) "Dibaca $lastReadNum" else "Belum dibaca", color = Color.White, size = 9f)
            }
        }
        CoverTitle(item.title, Modifier.padding(bottom = 2.dp))
    }
}

/**
 * Navigasi internal 4 tab bergaya Liquid Glass (`Beranda`, `Favorit`, `Pencarian`, `Categories`)
 * dengan kapsul sorotan morph pegas serasi dengan `SourceSegmented` base Ninokuu.
 */
@Composable
internal fun DoujinTabBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, tabs: List<String> = listOf("Beranda", "Favorit", "Pencarian", "Categories")) {
    val shape = RoundedCornerShape(14.dp)
    val track = rememberMorphTrack()
    Box(
        modifier.fillMaxWidth()
            .clip(shape)
            .background(Nn.S1)
            .border(1.dp, Nn.Line, shape)
            .padding(4.dp),
    ) {
        MorphPill(track, selected, Nn.Red, 11.dp, Modifier.height(34.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            tabs.forEachIndexed { idx, label ->
                val active = idx == selected
                val textColor = lerp(Nn.Mu, Color.White, track.cover(idx))
                Box(
                    Modifier.weight(1f)
                        .track(track, idx)
                        .height(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .clickable(remember { MutableInteractionSource() }, null) { onSelect(idx) }
                        .padding(horizontal = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = textColor,
                        fontSize = 11.5.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        letterSpacing = (-0.1).sp,
                    )
                }
            }
        }
    }
}

/** Sub-tab morph pegas bergaya base Ninokuu (`Favorit` | `Riwayat`). */
@Composable
internal fun DoujinSubTabBar(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    val track = rememberMorphTrack()
    Box(
        modifier.fillMaxWidth()
            .clip(shape)
            .background(Nn.S1)
            .border(1.dp, Nn.Line, shape)
            .padding(4.dp),
    ) {
        MorphPill(track, selected, Nn.Red, 11.dp, Modifier.height(34.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            labels.forEachIndexed { idx, label ->
                val active = idx == selected
                val textColor = lerp(Nn.Mu, Color.White, track.cover(idx))
                Box(
                    Modifier.weight(1f)
                        .track(track, idx)
                        .height(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .clickable(remember { MutableInteractionSource() }, null) { onSelect(idx) }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = textColor,
                        fontSize = 12.5.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * Komponen paginasi numerik dinamis (`<< 1 ... 4 [5] 6 ... 422 >>`):
 * - Halaman aktif tampil dalam kotak aksen membulat disertai indikator garis horizontal kecil di bawah angka.
 * - Tombol `<<` dan `>>` otomatis nonaktif saat berada di halaman pertama / terakhir.
 */
@Composable
internal fun DoujinPaginationBar(
    current: Int,
    totalPages: Int,
    onPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = totalPages.coerceAtLeast(1)
    val cur = current.coerceIn(1, total)
    if (total <= 1) return
    val tokens = remember(cur, total) { DoujindesuParser.paginationTokens(cur, total) }
    val boxShape = RoundedCornerShape(10.dp)

    Row(
        modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Tombol << (halaman sebelumnya)
        val canPrev = cur > 1
        Box(
            Modifier
                .widthIn(min = 34.dp)
                .height(34.dp)
                .clip(boxShape)
                .background(if (canPrev) DoujinGlassBg else Nn.S1.copy(alpha = 0.4f))
                .border(1.dp, if (canPrev) DoujinGlassBorder else Nn.Line.copy(alpha = 0.4f), boxShape)
                .let { if (canPrev) it.clickable { onPage(cur - 1) } else it }
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "<<",
                color = if (canPrev) Nn.Tx else Nn.Mu.copy(alpha = 0.4f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }

        // Token angka halaman & ellipsis (...)
        tokens.forEach { tok ->
            when (tok) {
                is DoujinPageToken.Ellipsis -> {
                    Text(
                        "...",
                        color = Nn.Mu,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }
                is DoujinPageToken.Num -> {
                    val active = tok.page == cur
                    Box(
                        Modifier
                            .widthIn(min = 32.dp)
                            .height(34.dp)
                            .clip(boxShape)
                            .background(if (active) DoujinAccent.copy(alpha = 0.22f) else DoujinGlassBg)
                            .border(
                                width = if (active) 1.2.dp else 0.8.dp,
                                color = if (active) DoujinAccent else DoujinGlassBorder,
                                shape = boxShape,
                            )
                            .let { if (!active) it.clickable { onPage(tok.page) } else it }
                            .padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                tok.page.toString(),
                                color = if (active) Color.White else Nn.Soft,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                            )
                            if (active) {
                                Spacer(Modifier.height(2.dp))
                                Box(
                                    Modifier
                                        .width(14.dp)
                                        .height(2.dp)
                                        .clip(CircleShape)
                                        .background(DoujinAccent),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Tombol >> (halaman berikutnya)
        val canNext = cur < total
        Box(
            Modifier
                .widthIn(min = 34.dp)
                .height(34.dp)
                .clip(boxShape)
                .background(if (canNext) DoujinGlassBg else Nn.S1.copy(alpha = 0.4f))
                .border(1.dp, if (canNext) DoujinGlassBorder else Nn.Line.copy(alpha = 0.4f), boxShape)
                .let { if (canNext) it.clickable { onPage(cur + 1) } else it }
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                ">>",
                color = if (canNext) Nn.Tx else Nn.Mu.copy(alpha = 0.4f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Kartu "Folder 18+" di Beranda Ninokuu (muncul hanya bila sakelar `MatureMode.show == true`).
 * Meniru gaya & mekanisme gerbang konfirmasi usia (`MatureMode.gate`) milik Folder 18+ NinoNime.
 */
@Composable
internal fun KomikMatureFolderCard(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF161D2C), Color(0xFF1A1522)),
                ),
            )
            .border(1.dp, DoujinAccent.copy(alpha = 0.38f), shape)
            .clickable { MatureMode.gate { onOpen() } }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(DoujinAccent.copy(alpha = 0.16f))
                .border(1.dp, DoujinAccent.copy(alpha = 0.3f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(NnIcons.get("lock", 2f), null, tint = DoujinAccent, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Folder Ninokuu", style = MaterialTheme.typography.titleMedium)
                DoujinTag(10f)
            }
            Text(
                if (MatureMode.confirmed) "Doujinshi, Manga & Manhwa · favorit & unduhan privat"
                else "Konten dewasa · perlu konfirmasi usia",
                style = MaterialTheme.typography.bodySmall,
                color = Nn.Mu,
            )
        }
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}
