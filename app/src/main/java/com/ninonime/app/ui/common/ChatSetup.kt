package com.ninonime.app.ui.common

import com.ninonime.app.ui.screens.FxWhenVisible
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.BubbleFeat
import com.ninonime.app.data.Bubbles
import com.ninonime.app.data.ColorPick
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.Enters
import com.ninonime.app.data.OwnWall
import com.ninonime.app.data.Style
import com.ninonime.app.data.WallMotion
import com.ninonime.app.data.WallPattern
import kotlin.math.roundToInt

/* Isi pengaturan chat: tab, bubble gratis, nameplate untuk efek masuk, dan latar buatan sendiri. Dipakai juga oleh PC (bersama.txt), jadi tidak boleh memakai apa pun yang hanya ada di Android. */

private val Ink = Color(0xFF0F121C)
private val Edge = Color(0xFF2B3142)
private val Bright = Color(0xFFF2F4F8)
private val Faint = Color(0xFFA3ACBD)
private val Gold = Color(0xFFF2B33D)
private fun solid(c: Int) = Color(0xFF000000.toInt() or c)

internal enum class SetupTab(val title: String) { WALL("Latar"), BUBBLE("Bubble"), ENTER("Efek masuk") }

@Composable
internal fun SetupTabs(now: SetupTab, modifier: Modifier = Modifier, onPick: (SetupTab) -> Unit) = Row(modifier.fillMaxWidth().height(44.dp).background(Ink, CircleShape).padding(4.dp)) {
    SetupTab.entries.forEach { t ->
        val on = t == now
        Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(if (on) Color(0xFF2E3648) else Color.Transparent).semantics { selected = on }.clickable { onPick(t) }, Alignment.Center) { Text(t.title, color = if (on) Bright else Faint, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
    }
}

/** Kisi yang jumlah kolomnya mengikuti lebar tempatnya. */
@Composable
private fun <T> Grid(list: List<T>, least: Float, cell: @Composable (T, Modifier) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val cols = ((maxWidth.value + 10f) / (least + 10f)).toInt().coerceIn(1, 4)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { list.chunked(cols).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { cell(it, Modifier.weight(1f)) }; repeat(cols - row.size) { Spacer(Modifier.weight(1f)) } } } }
}

// ---------------------------------------------------------------- bubble
private val Green = Color(0xFF5DD39E)
private fun openWord(f: BubbleFeat) = if (Style.chat == f.index) "Sedang dipakai" else if (Bubbles.isOpen(f)) "Terbuka" else if (!Bubbles.ready) "Terkunci" else "${Bubbles.have(f)} dari ${f.goal}"
private fun openTint(f: BubbleFeat) = if (Style.chat == f.index) Gold else if (Bubbles.isOpen(f)) Green else Faint

@Composable
private fun Progress(f: BubbleFeat, modifier: Modifier = Modifier) {
    val open = Bubbles.isOpen(f); val k = if (open) 1f else Bubbles.have(f).toFloat() / f.goal
    Box(modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color(0xFF232A3B))) { if (k > 0f) Box(Modifier.fillMaxWidth(k).height(4.dp).clip(CircleShape).background(if (open) Green else Gold)) }
}

/** Bubble gratis yang dibuka dengan pencapaian. Diketuk = contoh percakapannya, dan dari situ dipakai. */
@Composable
internal fun BubblePicker(moving: Boolean, modifier: Modifier = Modifier) {
    var look by remember { mutableStateOf<BubbleFeat?>(null) }
    LaunchedEffect(Unit) { Style.sync(); Bubbles.load().firstOrNull()?.let { NnToast.show("Bubble ${it.title} terbuka") } }
    val f = look; if (f != null) { BubbleSample(f, moving, modifier) { look = null }; return }
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Text("Terlihat oleh semua orang di chat. Semuanya gratis, terbuka sendiri begitu syaratnya tercapai. Ketuk untuk melihat contohnya.", color = Faint, fontSize = 12.5.sp, lineHeight = 18.sp)
        val auto = Style.chat < 0; val wide = RoundedCornerShape(16.dp)
        Row(Modifier.fillMaxWidth().clip(wide).background(Ink).border(if (auto) 2.dp else 1.dp, if (auto) Gold else Edge, wide).semantics { selected = auto }.clickable { Style.set("chat", -1) }.padding(horizontal = 14.dp, vertical = 11.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Ikut rank", color = Bright, fontSize = 13.5.sp, fontWeight = FontWeight.Bold); Text("Bubble berubah sendiri saat rank-mu naik", color = Faint, fontSize = 11.5.sp, lineHeight = 15.sp) }
            if (auto) Text("Sedang dipakai", color = Gold, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
        }
        if (Bubbles.ready) Text("${BubbleFeat.entries.count(Bubbles::isOpen)} dari ${BubbleFeat.entries.size} sudah terbuka", color = Bright, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Grid(BubbleFeat.entries, 150f) { b, m ->
            val on = Style.chat == b.index; val shape = RoundedCornerShape(18.dp)
            Column(m.clip(shape).background(Ink).border(if (on) 2.dp else 1.dp, if (on) Gold else Edge, shape).semantics { selected = on }.clickable { look = b }.padding(12.dp)) {
                FxWhenVisible(Modifier.fillMaxWidth()) { Box(Modifier.fillMaxWidth().height(74.dp).padding(top = 8.dp), Alignment.Center) { Box(Modifier.featBubble(b, moving = moving).padding(horizontal = 14.dp, vertical = 9.dp)) { Text("Halo semua!", color = if (b.paper) Paper.INK else Bright, fontSize = 13.5.sp, lineHeight = 19.sp, maxLines = 1) } } }
                Text(b.title, color = Bright, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(b.need, color = Faint, fontSize = 11.5.sp, lineHeight = 15.sp, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Progress(b, Modifier.padding(top = 7.dp)); Text(openWord(b), color = openTint(b), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

/** Contoh percakapan dengan bubble [f]: pesan pendek, panjang, balasan, dan gambar. */
@Composable
private fun BubbleSample(f: BubbleFeat, moving: Boolean, modifier: Modifier, onBack: () -> Unit) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    val ink = if (f.paper) Paper.INK else Bright; val mute = if (f.paper) Paper.MUTE else Color(0xFFB4BCCB)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Small("Kembali", false, onBack)
        Column(Modifier.weight(1f)) { Text(f.title, color = Bright, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1); Text(openWord(f), color = openTint(f), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
    }
    @Composable
    fun talk(mine: Boolean, text: String, at: String, quote: String? = null, pic: Boolean = false) = Box(Modifier.fillMaxWidth(), if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(Modifier.padding(vertical = 8.dp).widthIn(max = 262.dp).featBubble(f, moving = moving).padding(horizontal = 13.dp, vertical = 9.dp), Arrangement.spacedBy(5.dp)) {
            if (quote != null) Row(Modifier.clip(RoundedCornerShape(10.dp)).background(if (f.paper) Paper.QUOTE else Color(0x1AFFFFFF)), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(3.dp, 38.dp).background(Gold)); Column(Modifier.padding(horizontal = 9.dp, vertical = 5.dp)) { Text("Rara", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold); Text(quote, color = Color(0xFFC3CAD8), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
            if (pic) Box(Modifier.size(236.dp, 128.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(Color(0xFF4B3F72), Color(0xFF1F2A44)))), Alignment.Center) { Text("Gambar", color = Color(0x99FFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Text(text, color = ink, fontSize = 14.sp, lineHeight = 20.sp)
            Text(at, color = mute, fontSize = 10.sp, modifier = Modifier.align(Alignment.End))
        }
    }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))) {
        ChatBackdrop(false, Modifier.matchParentSize())
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            talk(false, "Halo semua, lagi nonton apa nih?", "20:14"); talk(true, "Baru tamat satu judul, endingnya bikin aku bengong lama banget", "20:15")
            talk(false, "Setuju! Aku sampai nonton ulang", "20:16", "Endingnya bikin aku bengong lama banget"); talk(true, "Adegan ini favoritku", "20:17", pic = true); talk(false, "Gas", "20:18")
        }
    }
    if (!Bubbles.isOpen(f)) { Progress(f); Text("${f.need} untuk membukanya.", color = Faint, fontSize = 12.5.sp, lineHeight = 18.sp) }
    else Big(if (Style.chat == f.index) "Sedang dipakai" else "Pakai bubble ini", if (Style.chat == f.index) Color(0xFF232A3B) else Color(0xFFE0242B), Modifier.fillMaxWidth()) { Style.set("chat", f.index) }
}

// ---------------------------------------------------------------- nameplate
/** Nameplate untuk kartu masuk. [art] menggambar satu nameplate, [onShop] membuka Store. */
@Composable
internal fun PlatePicker(modifier: Modifier = Modifier, onShop: (() -> Unit)?, art: @Composable (CosmeticItem) -> Unit) {
    LaunchedEffect(Unit) { Enters.loadPlates() }
    val l = Enters.plates.sortedByDescending { Enters.owns(it) }; if (l.isEmpty()) return
    Column(modifier.fillMaxWidth()) {
        Text("Nameplate", color = Bright, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("Pakai nameplate milikmu sebagai kartu masuk. Yang terkunci ada di Store.", color = Faint, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 1.dp, bottom = 10.dp))
        Grid(l, 150f) { c, m ->
            val own = Enters.owns(c); val on = Enters.plate == c.id; val shape = RoundedCornerShape(14.dp)
            Column(m.semantics { selected = on }.clip(shape).clickable { if (own) Enters.pick(c) else if (onShop != null) onShop() else NnToast.show("Nameplate ini ada di Store") }) {
                Box(Modifier.fillMaxWidth().aspectRatio(3.4f).clip(shape).background(Ink).border(if (on) 2.dp else 1.dp, if (on) Gold else Edge, shape)) {
                    art(c)
                    if (!own) { Box(Modifier.fillMaxSize().background(Color(0x8C0B1018))); Text("Store", color = Bright, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center).background(Color(0xCC0B1018), CircleShape).padding(horizontal = 10.dp, vertical = 3.dp)) }
                }
                Text(c.name, color = if (on) Gold else if (own) Bright else Faint, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 3.dp, vertical = 5.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- latar
/** Ubin "Buat sendiri" dan "Foto" di daftar latar. */
@Composable
internal fun WallMakeTile(title: String, on: Boolean, modifier: Modifier, mark: String, onClick: () -> Unit, back: @Composable () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(shape).semantics { selected = on }.clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(.66f).clip(shape).background(Brush.linearGradient(listOf(Color(0xFF2B2F6B), Color(0xFF6B2450)))).border(if (on) 2.5.dp else 1.dp, if (on) Color(0xFFE0242B) else Edge, shape), Alignment.Center) {
            back()
            Text(mark, color = Color.White, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(6.dp).background(Color(0xB30B1018), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
        }
        Text(title, color = if (on) Bright else Color(0xFFC9D0DC), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 3.dp, end = 3.dp, top = 7.dp, bottom = 3.dp))
    }
}

/** Seberapa redup foto latarnya, dengan tombol ganti dan hapus. */
@Composable
internal fun PhotoDim(modifier: Modifier = Modifier, onChange: () -> Unit, onDrop: () -> Unit) = Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ink).padding(horizontal = 16.dp, vertical = 12.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Text("Redupkan foto", color = Bright, fontSize = 13.5.sp, fontWeight = FontWeight.Bold); Text("${ChatWalls.dim}%", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
    Slider(ChatWalls.dim.toFloat(), { ChatWalls.shade(it.roundToInt(), false) }, Modifier.fillMaxWidth().semantics { contentDescription = "Redupkan foto" }, valueRange = 0f..90f, onValueChangeFinished = { ChatWalls.shade(ChatWalls.dim, true) }, colors = SliderDefaults.colors(thumbColor = Gold, activeTrackColor = Gold, inactiveTrackColor = Color(0xFF232A3B)))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Small("Ganti foto", false, onChange); Small("Hapus foto", false, onDrop) }
    Text("Fotonya hanya tersimpan di perangkat ini, tidak dikirim ke siapa pun.", color = Faint, fontSize = 11.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 9.dp))
}

@Composable
private fun Small(text: String, on: Boolean, onClick: () -> Unit) = Box(Modifier.heightIn(min = 38.dp).semantics { selected = on }.clip(CircleShape).background(if (on) Gold else Color(0xFF232A3B)).clickable(onClick = onClick).padding(horizontal = 15.dp, vertical = 8.dp), Alignment.Center) { Text(text, color = if (on) Color(0xFF14100A) else Bright, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }

/** Membuat latar sendiri: dua warna, pola, dan yang bergerak. [start] = rancangan awalnya, [foot] = tombol di bawah. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WallEditor(start: OwnWall, moving: Boolean, modifier: Modifier = Modifier, awake: suspend () -> Unit = {}, onSave: (OwnWall) -> Unit) {
    var o by remember { mutableStateOf(start) }; var part by remember { mutableIntStateOf(0) }
    val color = if (part == 0) o.a else o.b
    var hsv by remember(part) { mutableStateOf(ColorPick.hsv(color)) }; val now = ColorPick.follow(hsv, color)
    fun move(c: ColorPick.Hsv) { hsv = c; val rgb = ColorPick.rgb(c); o = if (part == 0) o.copy(a = rgb) else o.copy(b = rgb) }
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
        Box(Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, Edge, RoundedCornerShape(20.dp))) {
            OwnWallpaper(o, moving, Modifier.fillMaxSize(), awake = awake)
            Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(10.dp, Alignment.Bottom)) {
                Text("Begini latarnya di chat", color = Bright, fontSize = 13.5.sp, modifier = Modifier.background(Color(0xF0232A3B), RoundedCornerShape(4.dp, 14.dp, 14.dp, 14.dp)).padding(horizontal = 12.dp, vertical = 8.dp))
                Text("Bagus!", color = Bright, fontSize = 13.5.sp, modifier = Modifier.align(Alignment.End).background(Color(0xF0E0242B), RoundedCornerShape(14.dp, 4.dp, 14.dp, 14.dp)).padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
        Block("Warna") {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                OwnWall.PAIRS.forEach { (a, b) ->
                    val on = o.a == a && o.b == b
                    Box(Modifier.weight(1f, fill = false).widthIn(max = 42.dp).aspectRatio(1f).semantics { selected = on; contentDescription = "Warna siap pakai" }.clip(CircleShape).clickable { o = o.copy(a = a, b = b); hsv = ColorPick.hsv(if (part == 0) a else b) }.border(2.dp, if (on) Bright else Color.Transparent, CircleShape).padding(4.dp).background(Brush.linearGradient(listOf(solid(a), solid(b))), CircleShape).fillMaxWidth())
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                listOf("Atas" to o.a, "Bawah" to o.b).forEachIndexed { i, (t, c) ->
                    val on = i == part; val shape = RoundedCornerShape(14.dp)
                    Row(Modifier.weight(1f).semantics { selected = on }.clip(shape).background(Ink).border(if (on) 2.dp else 1.dp, if (on) Gold else Edge, shape).clickable { part = i }.padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Box(Modifier.size(22.dp).background(solid(c), CircleShape).border(1.dp, Color(0x33FFFFFF), CircleShape)); Text(t, color = if (on) Bright else Faint, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
                Small("Miring", o.slant) { o = o.copy(slant = !o.slant) }
            }
            ColorField(now, 130.dp) { move(it) }
            HueBar(now) { move(it) }
            Text("Warna yang terlalu terang digelapkan sedikit supaya chatnya tetap terbaca.", color = Faint, fontSize = 11.5.sp, lineHeight = 16.sp)
        }
        Block("Pola") { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { WallPattern.entries.forEach { p -> Small(p.title, o.pattern == p) { o = o.copy(pattern = p) } } } }
        Block("Gerakan") { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { WallMotion.entries.forEach { m -> Small(m.title, o.motion == m) { o = o.copy(motion = m) } } } }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Big("Acak", Color(0xFF232A3B), Modifier.weight(.45f)) { val (a, b) = OwnWall.PAIRS.random(); o = OwnWall(a, b, listOf(true, false).random(), WallPattern.entries.random(), WallMotion.entries.random()); hsv = ColorPick.hsv(if (part == 0) a else b) }
            Big("Pakai latar ini", Color(0xFFE0242B), Modifier.weight(1f)) { onSave(o) }
        }
    }
}

@Composable
private fun Big(text: String, back: Color, modifier: Modifier, onClick: () -> Unit) = Box(modifier.height(48.dp).clip(CircleShape).background(back).clickable(onClick = onClick), Alignment.Center) { Text(text, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }

@Composable
private fun Block(title: String, body: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Text(title, color = Bright, fontSize = 14.5.sp, fontWeight = FontWeight.Bold); body() }
