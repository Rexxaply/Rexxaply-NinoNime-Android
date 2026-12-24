package com.ninonime.app.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.AnimeExtras
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.Level
import com.ninonime.app.data.LikedAnime
import com.ninonime.app.data.PublicProfile
import com.ninonime.app.data.ReadItem
import com.ninonime.app.data.SRC_JIKAN
import com.ninonime.app.data.UserComment
import com.ninonime.app.data.WatchItem
import com.ninonime.app.data.source.SourceRanges
import com.ninonime.app.ui.screens.fmtExp
import java.time.Instant

private fun dmy(iso: String): String = iso.split("-").takeIf { it.size == 3 }?.let { "${it[2]}/${it[1]}/${it[0]}" } ?: "—"

/** Satu daftar profil; datanya dimuat saat pertama ditampilkan. */
@Composable
internal fun ListBody(d: ProfileData, me: PublicProfile, list: ProfileList, onList: (ProfileList) -> Unit) {
    LaunchedEffect(d, list) { d.need(list) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        when (list) {
            ProfileList.WATCH -> if (d.hidden) Quiet("Riwayat tontonannya disembunyikan.") else Rows(d.watched, "Belum ada tontonan.") { Panel { WatchLine(it) } }
            ProfileList.READ -> if (d.hidden) Quiet("Riwayat bacaannya disembunyikan.") else Rows(d.reads, "Belum ada bacaan.") { Panel { ReadLine(it) } }
            ProfileList.COMMENTS -> Rows(d.comments, "Belum ada komentar.") { Panel { CommentLine(it) } }
            ProfileList.LIKED -> {
                val a = d.activity
                Rows(a?.likedList?.take(5), "Belum ada anime yang disukai.", d.activityFailed) { Panel { LikedLine(it) } }
                if (a != null && a.liked > 5) Quiet("5 terbaru dari ${a.liked} anime.")
            }
            ProfileList.SUMMARY -> Summary(d, me, onList)
        }
    }
}

@Composable
private fun <T> Rows(items: List<T>?, empty: String, failed: Boolean = false, row: @Composable (T) -> Unit) {
    when { failed -> Quiet("Belum bisa dimuat. Coba buka lagi sebentar."); items == null -> Quiet("Memuat…"); items.isEmpty() -> Quiet(empty); else -> for (x in items) row(x) }
}

/** Sampul kecil di kiri, keterangan di kanan. */
@Composable
internal fun CoverLine(cover: String, title: String, content: @Composable () -> Unit) {
    val k = LocalProfileSkin.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        Box(Modifier.size(52.dp, 72.dp).clip(RoundedCornerShape(10.dp)).background(k.panel), Alignment.Center) {
            Ic("image", k.mute, 18.dp)
            if (cover.isNotBlank()) AsyncImage(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(title.ifBlank { "Tanpa judul" }, color = k.text, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            content()
        }
    }
}

/** Tontonan terakhir dengan bilah sejauh mana ditonton. */
@Composable
internal fun WatchLine(w: WatchItem) = CoverLine(w.cover, w.title) {
    val k = LocalProfileSkin.current
    Text(if (w.episode > 0) EpCode.label(w.category, w.episode) else "Film", color = k.soft, fontSize = 13.sp, maxLines = 1)
    if (w.durMs > 0) Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(k.line)) {
        Box(Modifier.fillMaxWidth((w.posMs.toFloat() / w.durMs).coerceIn(.02f, 1f)).height(4.dp).clip(CircleShape).background(k.tint))
    }
}

@Composable
private fun ReadLine(x: ReadItem) = CoverLine(x.cover, x.title) {
    val k = LocalProfileSkin.current
    val chapter = x.chapter.replace(Regex("^chapter ", RegexOption.IGNORE_CASE), "")
    Text(listOfNotNull(chapter.takeIf { it.isNotBlank() }?.let { "Chapter $it" }, x.page.takeIf { it > 1 }?.let { "hal. $it" }).joinToString(" · ").ifBlank { "Ninokuu" }, color = k.soft, fontSize = 13.sp, maxLines = 1)
    if (x.atMs > 0) Text(dmy(Instant.ofEpochMilli(x.atMs).toString().take(10)), color = k.mute, fontSize = 12.sp)
}

/** Sampul dari AniList untuk judul yang disukai tanpa sampul tersimpan. Hanya Anime & Donghua: judul 18+ dan Drama tidak dicari di sana. */
private suspend fun aniListCover(x: LikedAnime): String {
    if (x.animeId !in 1..Int.MAX_VALUE) return ""
    val id = x.animeId.toInt(); val hit = SourceRanges.of(id)
    if (hit != null && hit.category != ContentCategory.ANIME && hit.category != ContentCategory.DONGHUA) return ""
    val m = AnimeExtras.matchOf(Anime(id = id, title = x.title, sourceId = hit?.sourceId ?: SRC_JIKAN)) ?: return ""
    return AnimeExtras.covers(m.anilistId, "").firstOrNull { !it.wide }?.url.orEmpty()
}

@Composable
private fun LikedLine(x: LikedAnime) {
    var cover by remember(x.animeId) { mutableStateOf(x.cover) }
    LaunchedEffect(x.animeId) { if (cover.isBlank()) cover = runCatching { aniListCover(x) }.getOrDefault("") }
    CoverLine(cover, x.title.ifBlank { "Anime #${x.animeId}" }) { Text("${x.eps.coerceAtLeast(1)} episode disukai", color = LocalProfileSkin.current.soft, fontSize = 13.sp) }
}

@Composable
private fun CommentLine(x: UserComment) {
    val k = LocalProfileSkin.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(x.body, color = k.text, fontSize = 14.5.sp, lineHeight = 21.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
        Text(dmy(x.createdAt) + if (x.episode > 0) " · " + EpCode.labelAuto(AnimeCache.get(x.animeId.toInt())?.category?.name, x.episode) else "", color = k.mute, fontSize = 12.sp)
    }
}

/** Jalan ke level berikutnya dan jumlah aktivitas. */
@Composable
private fun Summary(d: ProfileData, me: PublicProfile, onList: (ProfileList) -> Unit) {
    val k = LocalProfileSkin.current
    val way = Level.progress(me.exp, me.role)
    Panel(if (way != null) "Level ${d.level.lv + 1}" else "Level tertinggi") {
        Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(k.line)) { Box(Modifier.fillMaxWidth(if (way == null) 1f else (way.first.toFloat() / way.second).coerceIn(.02f, 1f)).height(7.dp).clip(CircleShape).background(k.tint)) }
        if (way != null) Text("${fmtExp(way.second - way.first)} EXP lagi", color = k.soft, fontSize = 13.sp)
    }
    val a = d.activity
    if (a == null) { Quiet(if (d.activityFailed) "Aktivitas belum bisa dimuat." else "Memuat…"); return }
    Column(Modifier.fillMaxWidth().clip(PanelShape).background(k.panel)) {
        CountRow("heart", "Anime disukai", a.liked) { if (a.liked > 0) onList(ProfileList.LIKED) }
        Line(); CountRow("msg", "Komentar", a.comments) { if (a.comments > 0) onList(ProfileList.COMMENTS) }
        Line(); CountRow("reply", "Balasan chat, 30 hari", a.replies)
        Line(); CountRow("smile", "Obrolan publik, 30 hari", a.chats)
    }
}

@Composable
private fun Line() = Box(Modifier.padding(start = 48.dp).fillMaxWidth().height(1.dp).background(LocalProfileSkin.current.line))

@Composable
private fun CountRow(icon: String, label: String, n: Int, onClick: (() -> Unit)? = null) {
    val k = LocalProfileSkin.current
    Row(Modifier.fillMaxWidth().then(if (onClick != null && n > 0) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 15.dp, vertical = 14.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        Ic(icon, k.soft, 19.dp)
        Text(label, Modifier.weight(1f), color = k.text, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(fmtExp(n.toLong()), color = k.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (onClick != null) Ic("chev", if (n > 0) k.mute else k.line, 16.dp)
    }
}
