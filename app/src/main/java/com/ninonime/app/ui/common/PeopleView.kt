package com.ninonime.app.ui.common

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.PeopleLogic
import com.ninonime.app.data.PersonPage
import com.ninonime.app.data.PersonShow
import com.ninonime.app.data.VoiceActor
import com.ninonime.app.ui.theme.NnIcons

/* Halaman karakter dan pengisi suara. Berkas ini juga dipakai PC (bersama.txt), jadi tidak boleh memakai apa pun yang hanya ada di Android. */

private val Bg = Color(0xFF0B1018)
private val S1 = Color(0xFF141B27)
private val S2 = Color(0xFF1C2533)
private val Line = Color(0xFF273244)
private val Tx = Color(0xFFF2F4F8)
private val Mu = Color(0xFFA3ACBD)
private val Soft = Color(0xFFC9D0DC)
private val Pink = Color(0xFFFF9CC2)
private val Gold = Color(0xFFF2B33D)

/** Menggambar gambar dari alamatnya: alamat, nama (untuk hurufnya bila tanpa foto), dan lebar tampilnya dalam dp. */
internal typealias Photo = @Composable (url: String, name: String, width: Float, modifier: Modifier) -> Unit

/** Yang bisa diketuk di [PersonView]. */
internal class PersonTaps(val voice: (Int) -> Unit, val character: (Int) -> Unit, val show: (PersonShow) -> Unit, val more: () -> Unit)

/**
 * Satu karakter, atau satu pengisi suara bila [voice]. Jendela lebar: biodata di samping foto dan animenya berkolom-kolom.
 * [top] = ruang untuk bilah atas, [opening] = id anime yang sedang dicari, [failed] = anime berikutnya gagal dimuat.
 */
@Composable
internal fun PersonView(p: PersonPage, voice: Boolean, list: LazyListState, side: Dp, top: Dp, today: Boolean, opening: Int, failed: Boolean, taps: PersonTaps, photo: Photo) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth >= 760.dp
    val cols = ((maxWidth - side * 2 + GAP) / (WANT + GAP)).toInt().coerceIn(1, 4)
    val rows = remember(p.shows, cols) { p.shows.chunked(cols) }
    val near by remember(list) { derivedStateOf { list.layoutInfo.let { i -> (i.visibleItemsInfo.lastOrNull()?.index ?: 0) >= i.totalItemsCount - 5 } } }
    LaunchedEffect(near, p.shows.size, failed) { if (near && p.next && !failed) taps.more() }
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 48.dp)) {
        item("atas") { Head(p, voice, wide, side, top, today, photo) }
        if (!wide && p.facts.isNotEmpty()) item("biodata") { Facts(p.facts, 2, Modifier.padding(horizontal = side).padding(top = 22.dp)) }
        if (p.about.isNotEmpty()) item("tentang") { About(p.about, Modifier.padding(horizontal = side).padding(top = 26.dp).widthIn(max = 860.dp)) }
        if (!voice) item("suara") { Voices(p.voices, cols, Modifier.padding(horizontal = side).padding(top = 26.dp), taps.voice, photo) }
        item("judul") {
            Column(Modifier.padding(horizontal = side).padding(top = 28.dp, bottom = 6.dp)) {
                Title(if (voice) "Anime yang diisi suaranya" else "Muncul di anime")
                if (p.shows.isEmpty()) Text("Belum ada anime yang tercatat di AniList.", color = Mu, fontSize = 13.5.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        items(rows.size, key = { "$cols-${rows[it].first().show.id}" }) { i ->
            Row(Modifier.padding(horizontal = side - 8.dp), Arrangement.spacedBy(GAP)) {
                rows[i].forEach { s -> ShowRow(s, voice, opening == s.show.id, taps, Modifier.weight(1f), photo) }
                repeat(cols - rows[i].size) { Box(Modifier.weight(1f)) }
            }
        }
        if (p.next) item("lagi") {
            Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), Alignment.Center) {
                if (failed) Text("Coba lagi", color = Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).background(S2).clickable(onClick = taps.more).padding(horizontal = 22.dp, vertical = 12.dp))
                else CircularProgressIndicator(Modifier.size(24.dp), color = Pink, strokeWidth = 2.5.dp)
            }
        }
    }
}

private val GAP = 12.dp
private val WANT = 350.dp

@Composable
private fun Title(t: String) = Text(t, color = Tx, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)

/** Foto dan namanya di atas gambar lebar dari animenya yang paling terkenal. */
@Composable
private fun Head(p: PersonPage, voice: Boolean, wide: Boolean, side: Dp, top: Dp, today: Boolean, photo: Photo) = Box(Modifier.fillMaxWidth()) {
    Box(Modifier.matchParentSize()) {
        if (p.banner.isNotEmpty()) photo(p.banner, "", 900f, Modifier.fillMaxWidth().height(if (wide) 320.dp else 236.dp).graphicsLayer { alpha = .55f })
        Box(Modifier.fillMaxWidth().height(if (wide) 322.dp else 238.dp).background(Brush.verticalGradient(0f to Bg.copy(alpha = .35f), .45f to Bg.copy(alpha = .45f), 1f to Bg)))
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = side).padding(top = top + if (wide) 84.dp else 62.dp), Arrangement.spacedBy(if (wide) 30.dp else 16.dp), Alignment.Bottom) {
        val shape = RoundedCornerShape(18.dp); val w = if (wide) 196.dp else 126.dp
        photo(p.image, p.name, w.value, Modifier.width(w).height(w * 1.42f).clip(shape).background(S2).border(1.dp, Color(0x24FFFFFF), shape))
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            if (today) Text("Berulang tahun hari ini", color = Color(0xFF2A0F1C), fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp).clip(CircleShape).background(Pink).padding(horizontal = 11.dp, vertical = 5.dp))
            Text(if (voice) "Pengisi suara" else "Karakter", color = Pink, fontSize = 12.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold)
            Text(p.name, color = Tx, fontSize = if (wide) 34.sp else 22.sp, lineHeight = if (wide) 41.sp else 28.sp, fontWeight = FontWeight.ExtraBold, maxLines = 4, overflow = TextOverflow.Ellipsis)
            if (p.native.isNotEmpty()) Text(p.native, color = Soft, fontSize = if (wide) 16.sp else 14.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (p.alias.isNotEmpty()) Text("Dikenal juga sebagai ${p.alias}", color = Mu, fontSize = 12.5.sp, lineHeight = 18.sp, maxLines = if (wide) 2 else 3, overflow = TextOverflow.Ellipsis)
            if (wide && p.facts.isNotEmpty()) Facts(p.facts, 4, Modifier.padding(top = 14.dp).widthIn(max = 860.dp))
        }
    }
}

/** Biodata dalam [cols] kolom. */
@Composable
private fun Facts(facts: List<Pair<String, String>>, cols: Int, modifier: Modifier) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
    facts.chunked(cols).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            row.forEach { (k, v) ->
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Text(k, color = Mu, fontSize = 12.5.sp, lineHeight = 17.sp)
                    Text(v, color = Tx, fontSize = 14.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            repeat(cols - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun About(text: String, modifier: Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    var long by remember(text) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().animateContentSize(), Arrangement.spacedBy(8.dp)) {
        Title("Tentang")
        Text(text, color = Soft, fontSize = 14.sp, lineHeight = 21.sp, maxLines = if (open) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis, onTextLayout = { if (it.hasVisualOverflow) long = true })
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Dari AniList, dalam bahasa Inggris", color = Mu, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f))
            if (long) Text(if (open) "Ringkas" else "Selengkapnya", color = Pink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).clickable { open = !open }.padding(horizontal = 12.dp, vertical = 10.dp))
        }
    }
}

/** Pengisi suara Jepang lebih dulu; bahasa lain dibuka lewat satu tombol. */
@Composable
private fun Voices(all: List<VoiceActor>, cols: Int, modifier: Modifier, onOpen: (Int) -> Unit, photo: Photo) {
    var every by rememberSaveable { mutableStateOf(false) }
    val main = remember(all) { all.filter { it.language == "Japanese" }.ifEmpty { all.take(1) } }
    Column(modifier.fillMaxWidth().animateContentSize(), Arrangement.spacedBy(10.dp)) {
        Title("Pengisi suara")
        if (all.isEmpty()) Text("Belum ada pengisi suara yang tercatat di AniList.", color = Mu, fontSize = 13.5.sp, lineHeight = 20.sp)
        val shown = if (every) main + (all - main.toSet()) else main
        shown.chunked(cols).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(GAP)) { row.forEach { VoiceRow(it, Modifier.weight(1f), onOpen, photo) }; repeat(cols - row.size) { Box(Modifier.weight(1f)) } }
        }
        val rest = all.size - main.size
        if (rest > 0) Text(if (every) "Tampilkan yang utama saja" else "Lihat $rest pengisi suara bahasa lain", color = Pink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).clickable { every = !every }.padding(horizontal = 4.dp, vertical = 10.dp))
    }
}

/** Foto bulat. Foto AniList tegak dengan wajah di atas, jadi yang dipotong bagian bawahnya. */
@Composable
private fun Face(url: String, name: String, size: Dp, photo: Photo, modifier: Modifier = Modifier) = Box(Modifier.size(size).clip(CircleShape).background(S2).then(modifier)) {
    photo(url, name, size.value, if (url.isEmpty()) Modifier.fillMaxSize() else Modifier.wrapContentHeight(Alignment.Top, unbounded = true).fillMaxWidth().height(size * 1.42f))
}

@Composable
private fun VoiceRow(v: VoiceActor, modifier: Modifier, onOpen: (Int) -> Unit, photo: Photo) {
    val shape = RoundedCornerShape(18.dp)
    Row(modifier.clip(shape).background(S1).border(1.dp, Line, shape).clickable { onOpen(v.person.id) }.padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Face(v.person.image, v.person.name, 58.dp, photo)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(v.person.name, color = Tx, fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (v.language.isNotEmpty()) Text("Bahasa ${PeopleLogic.language(v.language)}", color = Pink, fontSize = 12.5.sp, lineHeight = 17.sp)
        }
        Icon(NnIcons.get("chev", 2f), null, tint = Mu, modifier = Modifier.size(18.dp))
    }
}

/** Satu anime. Di halaman pengisi suara, foto karakternya di kanan membuka halaman karakter itu. */
@Composable
private fun ShowRow(s: PersonShow, voice: Boolean, busy: Boolean, taps: PersonTaps, modifier: Modifier, photo: Photo) {
    Row(modifier.clip(RoundedCornerShape(16.dp)).clickable { taps.show(s) }.padding(8.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        Box(Modifier.width(60.dp).height(84.dp).clip(RoundedCornerShape(12.dp)).background(S2), Alignment.Center) {
            photo(s.cover, s.show.titles.first(), 60f, Modifier.fillMaxSize())
            if (busy) Box(Modifier.fillMaxSize().background(Color(0xA6000000)), Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.5.dp) }
        }
        Column(Modifier.weight(1f).heightIn(min = 60.dp), Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
            Text(s.show.titles.first(), color = Tx, fontSize = 14.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val role = s.roles.joinToString(", ") { it.name }
            if (voice && role.isNotEmpty()) Text("Sebagai $role", color = Pink, fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            else if (s.part.isNotEmpty()) Text(s.part, color = if (s.part == "Karakter utama") Gold else Soft, fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 1)
            val note = if (voice && role.isNotEmpty()) listOf(s.part, s.meta).filter { it.isNotEmpty() }.joinToString(" · ") else s.meta
            if (note.isNotEmpty()) Text(note, color = Mu, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (voice) s.roles.take(2).forEach { r -> Face(r.image, r.name, 48.dp, photo, Modifier.clickable(onClickLabel = "Buka ${r.name}") { taps.character(r.id) }) }
        else Icon(NnIcons.get("chev", 2f), null, tint = Mu, modifier = Modifier.size(18.dp))
    }
}

/** Kerangka selama datanya dimuat. */
@Composable
internal fun PersonSkeleton(side: Dp, top: Dp, still: Boolean) {
    val beat = if (still) null else rememberInfiniteTransition(label = "muat").animateFloat(.45f, 1f, infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "muat")
    @Composable fun Block(m: Modifier) = Box(m.clip(RoundedCornerShape(12.dp)).background(S1))
    Column(Modifier.fillMaxSize().padding(horizontal = side).padding(top = top + 62.dp).graphicsLayer { alpha = beat?.value ?: .7f }, Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
            Block(Modifier.width(126.dp).height(179.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Block(Modifier.width(80.dp).height(14.dp)); Block(Modifier.width(170.dp).height(28.dp)); Block(Modifier.width(110.dp).height(16.dp)) }
        }
        repeat(3) { Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Block(Modifier.width(140.dp).height(34.dp)); Block(Modifier.width(140.dp).height(34.dp)) } }
        repeat(3) { Block(Modifier.widthIn(max = 620.dp).fillMaxWidth().height(82.dp)) }
    }
}
