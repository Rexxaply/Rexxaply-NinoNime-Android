package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/** Halaman detail komik: sampul, info, sinopsis, daftar chapter. Membaca chapter (pembaca asli) menyusul di Tahap 2. */
@Composable
fun KomikDetailScreen(src: String, id: String, onBack: () -> Unit) {
    var d by remember { mutableStateOf<KomikDetail?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    var chapters by remember { mutableStateOf<List<KomikChapter>>(emptyList()) }
    var more by remember { mutableStateOf<Int?>(null) }
    var loadingMore by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(src, id, tick) {
        d = null; err = null
        try { KomikApi.detail(src, id).also { d = it; chapters = it.chapters; more = it.moreOffset } }
        catch (e: KomikError) { err = e.message } catch (e: Exception) { err = "Gagal memuat komik." }
    }
    fun loadMore() {
        val off = more ?: return
        if (loadingMore) return
        loadingMore = true
        scope.launch {
            try { val (c, next) = KomikApi.moreChapters(src, id, off); val seen = chapters.mapTo(HashSet()) { it.id }; chapters = chapters + c.filter { seen.add(it.id) }; more = next }
            catch (e: Exception) { NnToast.show("Gagal memuat chapter berikutnya.") }
            loadingMore = false
        }
    }

    Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("back", 2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(22.dp))
            }
            Text(KOMIK_SOURCES.firstOrNull { it.id == src }?.name.orEmpty(), color = Nn.Mu, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
        }
        val x = d
        when {
            err != null -> KomikMessage(err!!, retry = { tick++ })
            x == null -> KomikLoading()
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp)) {
                item(key = "top") {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        KomikCover(x.cover, x.src, x.title, Modifier.width(112.dp).height(156.dp).clip(RoundedCornerShape(12.dp)).background(Nn.S2))
                        Column(Modifier.weight(1f)) {
                            Text(x.title, color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 4, overflow = TextOverflow.Ellipsis)
                            val meta = listOf(
                                when (x.status) { "ongoing" -> "Berjalan"; "completed" -> "Tamat"; "hiatus" -> "Hiatus"; else -> x.status.replaceFirstChar { it.uppercase() } },
                                if (x.score.isNotEmpty()) "★ ${x.score}" else "", if (x.views.isNotEmpty()) "${x.views} dibaca" else "",
                            ).filter { it.isNotEmpty() }
                            if (meta.isNotEmpty()) Text(meta.joinToString(" · "), color = Nn.Mu, fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp))
                            if (x.author.isNotEmpty()) Text(x.author, color = Nn.Mu, fontSize = 12.5.sp, modifier = Modifier.padding(top = 3.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (x.tags.isNotEmpty()) Text(x.tags.joinToString(" • "), color = Nn.Gold, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
                    if (x.desc.isNotEmpty()) Text(
                        x.desc, color = Nn.Tx, fontSize = 13.5.sp, lineHeight = 19.sp, maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 12.dp).clickable { expanded = !expanded },
                    )
                    Text("${chapters.size} chapter", color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
                }
                items(chapters, key = { it.id }) { c ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(12.dp))
                            .clickable { NnToast.show("Pembaca chapter hadir di tahap berikutnya.") }.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            buildString { append(if (c.ch.isNotEmpty()) "Chapter ${c.ch}" else "Chapter"); if (c.title.isNotEmpty()) append(" · ").append(c.title) },
                            color = Nn.Tx, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        if (c.at.length >= 10) Text(c.at.take(10), color = Nn.Mu, fontSize = 11.5.sp, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                if (more != null) item(key = "more") {
                    Text(if (loadingMore) "Memuat…" else "Muat chapter lainnya", color = Nn.Gold, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().clickable(enabled = !loadingMore) { loadMore() }.padding(16.dp))
                }
            }
        }
    }
}
