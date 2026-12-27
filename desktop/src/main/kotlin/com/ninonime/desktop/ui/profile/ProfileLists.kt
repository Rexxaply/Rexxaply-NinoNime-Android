package com.ninonime.desktop.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.WatchEntry
import com.ninonime.app.data.agoText
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.desktop.account.FeedTab
import com.ninonime.desktop.account.ProfileFeed
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.komik.ComicCover

private const val MOST = 20

/** Yang bisa diklik di jendela profil: menutup jendelanya lalu membuka halamannya. */
@Composable
internal fun FeedList(tab: FeedTab, feed: ProfileFeed, watched: List<WatchEntry>?, read: List<KomikHistItem>?, hidden: Boolean, nav: Navigator) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    fun go(open: () -> Unit) { nav.profile = null; open() }
    when (tab) {
        FeedTab.WATCH -> if (hidden) Quiet("Riwayat tontonannya disembunyikan.") else Loaded(watched?.take(MOST), feed.failed, "Belum ada tontonan.") { w ->
            RowPanel({ go { nav.open(w.anime) } }) { CoverLine(coverOf(w), w.title, listOf(EpCode.label(w.category, w.episode) + ", " + ago(w.at)), w.progress.takeIf { w.durMs > 0 }) }
        }
        FeedTab.READ -> if (hidden) Quiet("Riwayat bacaannya disembunyikan.") else Loaded(read?.take(MOST), feed.failed, "Belum ada bacaan.") { r ->
            RowPanel({ go { nav.comic(r.src, r.id, r.title, r.cover) } }) {
                CoverLine(r.title, listOf(if (r.chapter.startsWith("chapter", true)) r.chapter else "Chapter ${r.chapter}")) { ComicCover(r.src, r.id, r.cover, null, 52f, it) }
            }
        }
        FeedTab.LIKED -> Loaded(feed.liked, feed.failed, "Belum ada anime yang disukai.") { x ->
            RowPanel(AnimeCache.get(x.animeId)?.let { a -> { go { nav.open(a) } } }) { CoverLine(x.cover, x.title.ifBlank { "Anime #${x.animeId}" }, listOf("${x.eps.coerceAtLeast(1)} episode disukai")) }
        }
        FeedTab.COMMENTS -> Loaded(feed.said, feed.failed, "Belum ada komentar.") { x ->
            RowPanel {
                Column(Modifier.padding(3.dp), Arrangement.spacedBy(5.dp)) {
                    Text(x.text, fontSize = 14.sp, lineHeight = 21.sp, color = LocalSkin.current.text, maxLines = 6, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(since(x.date), x.episode.takeIf { it in 1..9_999 }?.let { "Episode $it" }).joinToString(", "), fontSize = 12.5.sp, color = LocalSkin.current.mute)
                }
            }
        }
    }
}

@Composable
private fun <T> Loaded(items: List<T>?, failed: Boolean, empty: String, row: @Composable (T) -> Unit) {
    when { items != null -> if (items.isEmpty()) Quiet(empty) else items.forEach { row(it) }; failed -> Quiet("Belum bisa dimuat. Cek internetmu."); else -> Quiet("Memuat…") }
}

private fun ago(at: Long): String { val h = ((System.currentTimeMillis() - at) / 3_600_000L).coerceAtLeast(0); return if (h < 1) "baru saja" else agoText(h) + " lalu" }

@Composable
internal fun CoverLine(cover: String, title: String, notes: List<String>, progress: Float? = null) = CoverLine(title, notes, progress) { Cover(cover, null, 52f, it) }

/** Sampul di kiri, judul dan keterangannya di kanan. */
@Composable
private fun CoverLine(title: String, notes: List<String>, progress: Float? = null, cover: @Composable (Modifier) -> Unit) {
    val k = LocalSkin.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        cover(Modifier.size(52.dp, 74.dp).clip(RoundedCornerShape(10.dp)))
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = k.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            notes.forEach { Text(it, fontSize = 13.sp, color = k.soft, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (progress != null) Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(k.line)) { Box(Modifier.fillMaxWidth(progress.coerceAtLeast(.02f)).height(4.dp).background(k.tint)) }
        }
    }
}
