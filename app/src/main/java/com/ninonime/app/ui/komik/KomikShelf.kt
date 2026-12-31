package com.ninonime.app.ui.komik

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.cover.ComicItem
import com.ninonime.app.ui.cover.phoneLayout
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.theme.Nn

/** Rak menurut jenis di Beranda Ninokuu, urutannya sama dengan di PC. */
internal val HOME_KINDS = listOf("manga" to "Manga", "manhwa" to "Manhwa", "manhua" to "Manhua")

/**
 * Satu rak Beranda Ninokuu: judul, "Lihat semua", lalu komik yang bisa digeser ke samping. Isinya baru diminta saat raknya hampir terlihat, dan
 * halaman berikutnya saat digeser mendekati ujung. [tools] = tombol tambahan di kanan judul.
 */
@Composable
internal fun KomikShelf(title: String, src: String, type: String, sort: String, onAll: () -> Unit, onOpen: (KomikItem) -> Unit, onRead: (KomikItem) -> Unit = onOpen, tools: @Composable () -> Unit = {}) {
    val st = KomikCache.homeList(src, type, sort)
    val row = KomikCache.homeRow(src, type, sort)
    fun load() = st.more(KomikCache.scope) { p -> KomikApi.browse(src, type = type, sort = sort, page = p, limit = 15) }
    LaunchedEffect(st) {
        if (KomikCache.stale(st) || (st.error != null && st.items.isEmpty())) st.reset()
        if (!st.warm) load()
    }
    // di HP tegak tiap jenis punya susunannya sendiri, dan rak Manga di semua layar; satu item daftarnya bisa memuat 2-3 komik, jadi halaman berikutnya diminta lebih dekat ke ujung
    val own = type == "manga" || (type.isNotEmpty() && phoneLayout())
    val nearEnd by remember(row, own) { derivedStateOf { val l = row.layoutInfo; l.totalItemsCount > 0 && (l.visibleItemsInfo.lastOrNull()?.index ?: 0) >= l.totalItemsCount - if (own) 2 else 4 } }
    LaunchedEffect(nearEnd, st.items.size) { if (nearEnd && st.items.isNotEmpty() && st.error == null) load() }
    // sumbernya tidak punya jenis ini: raknya tidak ditampilkan
    if (st.loadedAt > 0L && st.items.isEmpty() && !st.loading) return
    val w = if (LocalConfiguration.current.screenWidthDp >= 600) 136.dp else 112.dp
    Column(Modifier.padding(top = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            SectionTitle(title, Modifier.weight(1f))
            Text("Lihat semua", Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAll).padding(horizontal = 6.dp, vertical = 6.dp), color = Nn.RedT, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            tools()
        }
        val err = st.error
        if (st.items.isEmpty() && err != null) KomikMessage(err, retry = ::load)
        else if (own && (st.items.isEmpty() || st.items.size >= 3)) {
            if (st.items.isEmpty()) PhoneKomikSkeleton(type) else PhoneKomikShelf(type, st.items, row, onOpen, onRead)
            if (st.items.isNotEmpty() && err != null) KomikMessage(err, retry = ::load)
        }
        else LazyRow(Modifier.edgeToEdge(20.dp), row, PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (st.items.isEmpty()) items(10, key = { "sk$it" }) { Box(Modifier.width(w)) { SkeletonCard(shimmerBrush(), if (type.isEmpty()) .72f else COVER_RATIO) } }
            itemsIndexed(st.items, key = { i, c -> "${c.src}|${c.id}_$i" }) { _, c ->
                // New Update (tanpa jenis) tetap memakai kartunya sendiri
                if (type.isEmpty()) Box(Modifier.width(w)) { KomikCard(c) { onOpen(c) } } else ComicItem(c, Modifier.width(w)) { onOpen(c) }
            }
            // halaman lanjutan gagal: bisa diulang tanpa kehilangan yang sudah tampil
            if (st.items.isNotEmpty() && err != null) item("err") { KomikMessage(err, retry = ::load, modifier = Modifier.width(220.dp)) }
        }
    }
}
