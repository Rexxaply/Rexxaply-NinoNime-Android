package com.ninonime.app.ui.komik

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.R
import com.ninonime.app.data.Supa
import com.ninonime.app.data.komik.ChapterReact
import com.ninonime.app.data.komik.ChapterRoom
import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.shortCount
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

private val CardShape = RoundedCornerShape(18.dp)

private fun art(r: ChapterReact): Int = when (r) {
    ChapterReact.LIKE -> R.drawable.ic_react_like
    ChapterReact.LOVE -> R.drawable.ic_react_love
    ChapterReact.LAUGH -> R.drawable.ic_react_laugh
    ChapterReact.SAD -> R.drawable.ic_react_sad
    ChapterReact.ANGRY -> R.drawable.ic_react_angry
}

/**
 * Kartu pembatas di antara dua chapter (mode Scroll): chapter yang baru selesai, reaksi, chapter berikutnya, lalu Komentar dan Bagikan.
 * [sharing] = tautannya sedang diminta. [room] null = chapter tanpa reaksi dan komentar (berkas di HP). [next] null = tidak ada chapter sesudahnya; [onNext] menggulir ke halaman pertamanya.
 */
@Composable
internal fun ChapterDivider(label: String, room: ChapterRoom?, next: KomikChapter?, nextLabel: String, cover: String, src: String, title: String, onNext: () -> Unit, onComments: () -> Unit, sharing: Boolean, onShare: () -> Unit) {
    if (room != null) LaunchedEffect(room, Supa.session?.userId) { room.load() }
    Box(Modifier.fillMaxWidth().background(Nn.Bg), Alignment.Center) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 30.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(1.dp).background(Nn.Line))
                Icon(NnIcons.get("check", 2.4f), null, tint = Nn.Gold, modifier = Modifier.size(15.dp))
                Text("Chapter $label selesai", color = Nn.Mu, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
                Box(Modifier.weight(1f).height(1.dp).background(Nn.Line))
            }
            if (room != null) ReactionCard(label, room)
            if (next != null) NextCard(next, nextLabel, cover, src, title, onNext)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                if (room != null) DividerBtn("msg", "Komentar" + if (room.comments > 0) " · ${shortCount(room.comments)}" else "", Modifier.weight(1f), onComments)
                DividerBtn("send", if (sharing) "Menyiapkan…" else "Bagikan", Modifier.weight(1f), onShare)
            }
        }
    }
}

@Composable
private fun ReactionCard(label: String, room: ChapterRoom) {
    val openTab = LocalOpenTab.current
    Column(
        Modifier.fillMaxWidth().clip(CardShape).background(Nn.S1).border(1.dp, Nn.Line, CardShape).padding(horizontal = 10.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Gimana Ch. $label?", color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            ChapterReact.entries.forEach { r ->
                Emote(r, room.react.count(r), room.react.mine == r, Modifier.weight(1f)) {
                    if (Supa.session == null) { NnToast.show("Masuk dulu untuk memberi reaksi."); openTab("akun") }
                    else room.tap(r) { NnToast.show(it) }
                }
            }
        }
    }
}

@Composable
private fun Emote(r: ChapterReact, count: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val back by animateColorAsState(if (on) Nn.Red.copy(alpha = .18f) else Nn.S2, tween(180), label = "reactBg")
    val edge by animateColorAsState(if (on) Nn.RedT else Color.Transparent, tween(180), label = "reactEdge")
    val pop by animateFloatAsState(if (on) 1.12f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "reactPop")
    Column(
        modifier.clip(shape).background(back).border(1.5.dp, edge, shape).clickable(onClick = onClick)
            .semantics { contentDescription = "${r.label}, $count" + if (on) ", pilihanmu" else "" }.padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Image(painterResource(art(r)), null, Modifier.size(42.dp).graphicsLayer { scaleX = pop; scaleY = pop })
        Text(shortCount(count), color = if (on) Nn.RedT else Nn.Tx, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        Text(r.label, color = if (on) Nn.Tx else Nn.Mu, fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun NextCard(next: KomikChapter, label: String, cover: String, src: String, title: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(Nn.S1).border(1.dp, Nn.Line, CardShape).clickable(onClick = onClick).padding(10.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        val pic = Modifier.size(width = 46.dp, height = 62.dp).clip(RoundedCornerShape(10.dp))
        if (src == com.ninonime.app.data.komik.KomikDownloads.LOCAL_SRC) CoverImage(cover, title, pic) else KomikCover(cover, src, title, pic, w = 160)
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text("CHAPTER BERIKUTNYA", color = Nn.Mu, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = .6.sp, maxLines = 1, softWrap = false)
            Text("Ch. $label", color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = next.title.trim().takeIf { src != com.ninonime.app.data.komik.KomikDownloads.LOCAL_SRC && it.isNotEmpty() && it != next.ch && !it.equals("chapter ${next.ch}", true) }
            if (sub != null) Text(sub, color = Nn.Mu, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(NnIcons.get("down", 2.2f), "Ke chapter berikutnya", tint = Nn.Tx, modifier = Modifier.padding(end = 4.dp).size(20.dp))
    }
}

@Composable
private fun DividerBtn(icon: String, text: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.heightIn(min = 46.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onClick).padding(horizontal = 10.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        Icon(NnIcons.get(icon, 2f), null, tint = Nn.RedT, modifier = Modifier.size(17.dp))
        Text(text, color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Di bawah kartu pembatas terakhir: chapter berikutnya sedang disiapkan, atau gagal dan bisa dicoba lagi ([error]). */
@Composable
internal fun NextChapterLoading(label: String, error: String?, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Nn.Bg).heightIn(min = 190.dp).navigationBarsPadding().padding(horizontal = 32.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        if (error == null) {
            LoadingDots()
            Text("Menyiapkan Ch. $label…", color = Nn.Mu, fontSize = 13.sp)
        } else {
            Text("Ch. $label belum bisa dibuka", color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(error, color = Nn.Mu, fontSize = 12.5.sp, textAlign = TextAlign.Center)
            Text("Coba Lagi", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).background(Nn.Red).clickable(onClick = onRetry).padding(horizontal = 24.dp, vertical = 11.dp))
        }
    }
}

/** Ujung gulungan. [last] = memang chapter terakhir; false = daftar chapternya tidak diketahui. */
@Composable
internal fun EndOfComic(last: Boolean, sub: String, backLabel: String, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Nn.Bg).navigationBarsPadding().padding(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (last) {
            Text("Chapter terakhir", color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = Nn.Mu, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        val shape = RoundedCornerShape(14.dp)
        Text(backLabel, color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(shape).border(1.dp, Nn.Line, shape).clickable(onClick = onBack).padding(horizontal = 20.dp, vertical = 11.dp))
    }
}
