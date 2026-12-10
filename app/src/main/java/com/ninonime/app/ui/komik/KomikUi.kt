package com.ninonime.app.ui.komik

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ninonime.app.data.AppMode
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikDirect
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.ui.screens.ChatButton
import com.ninonime.app.ui.screens.NotifBell
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Sampul komik: dimuat langsung dari situs asal dengan Referer yang cocok (tidak lewat Supabase). */
@Composable
fun KomikCover(url: String, src: String, title: String, modifier: Modifier = Modifier) {
    val real = KomikImg.direct(url)
    if (real.isEmpty()) {
        Box(modifier.background(Nn.S2), contentAlignment = Alignment.Center) {
            Text(title.trim().take(1).uppercase().ifEmpty { "?" }, color = Nn.Mu, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        }
        return
    }
    val ctx = LocalContext.current
    val req = ImageRequest.Builder(ctx).data(real).apply { if (src == "shinigami") addHeader("Referer", KomikDirect.REFERER) }.crossfade(true).build()
    AsyncImage(req, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
}

/** Kartu komik di grid. */
@Composable
fun KomikCard(item: KomikItem, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(12.dp)).background(Nn.S2)) {
            KomikCover(item.cover, item.src, item.title, Modifier.fillMaxSize())
            if (item.score.isNotEmpty() || item.type.isNotEmpty()) Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))).padding(8.dp, 18.dp, 8.dp, 6.dp),
            ) {
                Text(listOf(item.type.replaceFirstChar { it.uppercase() }, if (item.score.isNotEmpty()) "★ ${item.score}" else "").filter { it.isNotEmpty() }.joinToString(" · "), color = Color.White, fontSize = 11.sp, maxLines = 1)
            }
        }
        Text(item.title, color = Nn.Tx, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp))
    }
}

/** Chip pilihan (sumber, tipe, status, urutan). */
@Composable
fun KomikChip(label: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        label, color = if (on) Nn.RedT else Nn.Mu, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier.clip(shape).background(if (on) Color(0x29E0242B) else Nn.S1).border(BorderStroke(1.dp, if (on) Color(0x66E0242B) else Nn.Line), shape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
        maxLines = 1,
    )
}

/** Kepala Mode Baca: judul halaman di kiri; di kanan tombol Beralih ke NinoNime, Chat Publik (layar chat NinoNime yang sama), lonceng. */
@Composable
fun KomikHeader(title: String = "Ninokuu") {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Nn.Tx, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SwitchModeButton(toRead = false); ChatButton(); NotifBell()
        }
    }
}

/**
 * Tombol beralih mode, di kiri tombol Chat (Beranda NinoNime & header Ninokuu). Dua baris supaya muat di layar sempit:
 * "Beralih ke" / tujuan. Gerbang Mode Baca tertutup → baris atas "Segera hadir" (emas).
 */
@Composable
fun SwitchModeButton(toRead: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    val soon = toRead && !com.ninonime.app.data.komik.KomikConfig.open
    Row(
        modifier.height(42.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable { AppMode.requestSwitch() }.padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(NnIcons.get("refresh", 2f), null, tint = Nn.Gold, modifier = Modifier.size(16.dp))
        Column(verticalArrangement = Arrangement.Center) {
            Text(if (soon) "Segera hadir" else "Beralih ke", color = if (soon) Nn.Gold else Nn.Mu, fontSize = 9.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(if (toRead) "Ninokuu" else "NinoNime", color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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

/** Pilihan tampilan & kategori yang dibagi antara Beranda dan Pencarian (bertahan selama aplikasi terbuka). */
object KomikBrowseState {
    var listLayout by androidx.compose.runtime.mutableStateOf(false)
    /** Dari "Jelajah kategori"/"Lihat semua" di Beranda: diterapkan Pencarian sekali lalu dikosongkan. */
    var pendingType by androidx.compose.runtime.mutableStateOf<String?>(null)
    var pendingSrc by androidx.compose.runtime.mutableStateOf<String?>(null)
    var pendingFocus by androidx.compose.runtime.mutableStateOf(false)
}

/** Kartu baris (tampilan daftar): sampul kecil + judul + tipe/skor. */
@Composable
fun KomikRowCard(item: KomikItem, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onClick).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        KomikCover(item.cover, item.src, item.title, Modifier.size(width = 56.dp, height = 78.dp).clip(RoundedCornerShape(10.dp)).background(Nn.S2))
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOf(item.type.replaceFirstChar { it.uppercase() }, if (item.score.isNotEmpty()) "★ ${item.score}" else "").filter { it.isNotEmpty() }.joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}

/** Tombol ikon persegi membulat (filter, tata letak). */
@Composable
fun KomikIconBtn(icon: String, desc: String, on: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.size(36.dp).clip(shape).background(if (on) Color(0x29E0242B) else Nn.S1).border(1.dp, if (on) Color(0x66E0242B) else Nn.Line, shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(NnIcons.get(icon, 2f), desc, tint = if (on) Nn.RedT else Nn.Tx, modifier = Modifier.size(17.dp)) }
}

/** Pill sumber; sumber yang belum siap (WestManga) hanya memunculkan toast. */
@Composable
fun SourcePills(cur: String, onPick: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(KOMIK_SOURCES, key = { it.id }) { s ->
            KomikChip(s.name, s.id == cur) { if (s.ready) onPick(s.id) else com.ninonime.app.ui.common.NnToast.show("${s.name} menyusul di tahap berikutnya.") }
        }
    }
}
