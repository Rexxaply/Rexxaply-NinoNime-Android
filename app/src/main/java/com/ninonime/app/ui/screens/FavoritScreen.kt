package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.AirState
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Library
import com.ninonime.app.data.SavedItem
import com.ninonime.app.data.Social
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/** Pilihan layar Favorit yang diingat selama aplikasi terbuka: tab (Koleksi/Riwayat) dan filter Koleksi. */
internal object FavStore {
    var tab by mutableStateOf(0)
    var filter by mutableStateOf(0)       // 0 Semua, 1 Ongoing, 2 Tamat
}

private val FILTERS = listOf("Semua", "Ongoing", "Tamat")

/** Sesuai filter: Ongoing = sedang tayang (termasuk ditunda), Tamat = sudah tamat. Yang keadaan tayangnya belum diketahui hanya muncul di Semua. */
private fun matches(s: SavedItem, f: Int): Boolean {
    if (f == 0) return true
    val a = Library.airOf(s) ?: return false
    return if (f == 1) a == AirState.ONGOING || a == AirState.DITUNDA else a == AirState.TAMAT
}

/**
 * Favorit: dua bagian. Koleksi = anime yang disimpan lewat tombol Simpan di Info (filter Ongoing/Tamat, lonceng "Beri tahu saya" yang
 * sinkron dengan Info). Riwayat = episode terakhir yang ditonton per anime (lihat [RiwayatPane]).
 */
@Composable
fun FavoritScreen() {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp)) {
            Text("Favorit", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp, lineHeight = 32.sp))
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf("Koleksi", "Riwayat").forEachIndexed { i, label ->
                    val on = FavStore.tab == i
                    Text(
                        label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Nn.Mu, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Nn.Red else Color.Transparent)
                            .clickable { FavStore.tab = i }.padding(vertical = 9.dp),
                    )
                }
            }
        }
        if (FavStore.tab == 0) KoleksiPane() else RiwayatPane()
    }
}

@Composable
private fun KoleksiPane() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val open = LocalOpenAnime.current
    // selalu segarkan saat dibuka (Simpan/lepas di Info ikut tercermin); daftar lama tetap tampil selagi memuat
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) { Library.load() }
    val all = Library.items
    val f = FavStore.filter
    val list = all?.filter { matches(it, f) }

    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FILTERS.forEachIndexed { i, label ->
            val on = f == i
            val n = all?.count { matches(it, i) }
            Text(
                if (n != null) "$label · $n" else label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else Nn.Mu,
                modifier = Modifier.clip(CircleShape).background(if (on) Nn.Red else Nn.S1).border(1.dp, if (on) Nn.Red else Nn.Line, CircleShape)
                    .clickable { FavStore.filter = i }.padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
    when {
        all == null && Library.failed -> Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Koleksi belum bisa dimuat. Pastikan SQL supabase/nn-social.sql sudah dijalankan dan sinyalmu aktif.", color = Nn.RedT, fontSize = 13.sp, textAlign = TextAlign.Center)
            NnButton("Coba lagi", { reload++ }, primary = false)
        }
        all == null -> Box(Modifier.fillMaxWidth().padding(top = 50.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
        }
        list.isNullOrEmpty() -> Column(Modifier.fillMaxWidth().padding(top = 50.dp, start = 28.dp, end = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(NnIcons.get("heart", 1.8f), null, tint = Nn.Mu, modifier = Modifier.size(34.dp))
            Text(
                if (all.isEmpty()) "Belum ada anime yang disimpan." else "Tidak ada anime ${FILTERS[f].lowercase()} di koleksimu.",
                color = Nn.Soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            )
            if (all.isEmpty()) Text("Ketuk Simpan di halaman Info anime untuk menambahkannya ke sini.", color = Nn.Mu, fontSize = 12.5.sp, textAlign = TextAlign.Center)
        }
        else -> LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp), modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 130.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            gridItems(list, key = { it.id }) { s ->
                SavedCell(s, onOpen = { open(s.anime, "fav") }, onBell = {
                    val on = !s.notify
                    Library.setNotify(s.id, on)                       // langsung berubah; dikembalikan bila server menolak
                    scope.launch {
                        try { Social.save(s.anime, notify = on); Toast.makeText(ctx, if (on) "Kamu akan diberi tahu episode baru" else "Pemberitahuan dimatikan", Toast.LENGTH_SHORT).show() }
                        catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Exception) { Library.setNotify(s.id, !on); Toast.makeText(ctx, e.message ?: "Gagal mengubah pemberitahuan.", Toast.LENGTH_SHORT).show() }
                    }
                })
            }
            item(key = "foot", span = { GridItemSpan(maxLineSpan) }) {
                Text("${list.size} anime", color = Nn.Mu, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
            }
        }
    }
}

/** Sampul koleksi + judul; lonceng di pojok kanan atas (emas = "Beri tahu saya" aktif, sama dengan lonceng di Info). */
@Composable
private fun SavedCell(s: SavedItem, onOpen: () -> Unit, onBell: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.fillMaxWidth().sharedCover(coverKey(s.id, "fav")).aspectRatio(2f / 2.85f).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onOpen)) {
            CoverImage(s.cover, s.title, Modifier.fillMaxSize())
            Box(
                Modifier.align(Alignment.TopEnd).padding(5.dp).size(30.dp).clip(CircleShape).background(Color(0xCC0B1018)).clickable(onClick = onBell),
                contentAlignment = Alignment.Center,
            ) { Icon(NnIcons.get("bell", 2f), if (s.notify) "Matikan pemberitahuan" else "Beri tahu saya", tint = if (s.notify) Nn.Gold else Nn.Soft, modifier = Modifier.size(16.dp)) }
            if (s.category == ContentCategory.DONGHUA) Text(
                "Donghua", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold, maxLines = 1,
                modifier = Modifier.align(Alignment.BottomStart).padding(5.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xCC0B1018)).padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
        Text(
            s.title, fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            minLines = 2, modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}
