package com.ninonime.app.ui.common

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Flashback
import com.ninonime.app.data.FlashbackLogic
import com.ninonime.app.data.MonthStats
import com.ninonime.app.data.QrCode
import com.ninonime.app.data.RecapDuel
import com.ninonime.app.data.RoadItem
import com.ninonime.app.data.RoadState
import com.ninonime.app.data.Testers
import java.time.YearMonth

/* Lencana tester, kartu QR, kilas balik, banding rekap, dan peta jalan. Berkas ini juga dipakai PC (bersama.txt), jadi tidak boleh memakai apa pun yang hanya ada di Android. */

private val S1 = Color(0xFF141B27)
private val S2 = Color(0xFF1C2533)
private val Line = Color(0xFF273244)
private val Tx = Color(0xFFF2F4F8)
private val Soft = Color(0xFFC9D0DC)
private val Mu = Color(0xFFA3ACBD)
private val Gold = Color(0xFFF2B33D)
private val Sky = Color(0xFF4FB3E8)
private val Ok = Color(0xFF5DD39E)
private val Ink = Color(0xFF14100A)

@Composable
private fun Pill(text: String, back: Color, ink: Color, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 40.dp).clip(CircleShape).background(back).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp), Alignment.Center) { Text(text, color = ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }

// ---------------------------------------------------------------- lencana tester awal
/** Pil TESTER di samping nama. [big] = di halaman profil. */
@Composable
internal fun TesterPill(modifier: Modifier = Modifier, big: Boolean = false) = Text(
    "TESTER", modifier.clip(RoundedCornerShape(if (big) 9.dp else 7.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF5DE0C2), Color(0xFF3BA7FF)))).padding(horizontal = if (big) 10.dp else 6.dp, vertical = if (big) 4.dp else 1.dp),
    color = Color(0xFF06222B), fontSize = if (big) 11.5.sp else 8.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .5.sp, maxLines = 1, softWrap = false,
)

/** Keterangan lencananya, di bawah nama pada profil. */
@Composable
internal fun TesterCard(modifier: Modifier = Modifier, mascot: @Composable () -> Unit) =
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF123F45), Color(0xFF14294A)))).padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(58.dp)) { mascot() }
        Column(Modifier.weight(1f)) {
            Text("Tester awal", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
            Text(Testers.NOTE, color = Color(0xFFC5DDE4), fontSize = 12.5.sp, lineHeight = 18.sp)
        }
    }

// ---------------------------------------------------------------- kartu QR
/** Kode QR di atas putih. Titiknya membulat, ketiga kotak sudutnya digambar sendiri, dan [center] duduk di tengah (20% lebarnya; koreksinya masih sanggup). */
@Composable
internal fun QrView(text: String, modifier: Modifier = Modifier, ink: Color = Color(0xFF1B1430), center: (@Composable () -> Unit)? = null) {
    val q = remember(text) { QrCode.of(text) } ?: return
    Box(modifier.aspectRatio(1f).semantics { contentDescription = "Kode QR profil" }, Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val n = q.size; val u = size.width / n
            fun box(x: Int, y: Int, inset: Float, side: Float, r: Float, c: Color) = drawRoundRect(c, Offset((x + inset) * u, (y + inset) * u), Size(side * u, side * u), CornerRadius(r * u))
            for (y in 0 until n) for (x in 0 until n) if (q.dark(x, y) && !(x < 7 && y < 7 || x >= n - 7 && y < 7 || x < 7 && y >= n - 7)) box(x, y, .03f, .94f, .28f, ink)
            for ((x, y) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) { box(x, y, 0f, 7f, 1.9f, ink); box(x, y, 1f, 5f, 1.2f, Color.White); box(x, y, 2f, 3f, .9f, ink) }
        }
        if (center != null) BoxShare(.20f) { center() }
    }
}

/** Kotak putih selebar bagian [part] dari tempatnya. */
@Composable
private fun BoxShare(part: Float, content: @Composable () -> Unit) = Box(Modifier.fillMaxWidth(part).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.White), Alignment.Center) { content() }

/** Kartu nama yang bisa dipindai. [link] null = kodenya sedang dibuat. */
@Composable
internal fun QrCard(link: String?, username: String, tester: Boolean, colors: List<Color>, modifier: Modifier = Modifier, qr: Dp = 224.dp, face: @Composable () -> Unit, name: @Composable () -> Unit, mascot: @Composable () -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Brush.linearGradient(colors)).padding(horizontal = 18.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        face()
        Box(Modifier.padding(top = 10.dp)) { name() }
        Row(Modifier.padding(top = 3.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (username.isNotBlank()) Text("@$username", color = Color.White.copy(alpha = .86f), fontSize = 13.5.sp, maxLines = 1); if (tester) TesterPill() }
        Box(Modifier.padding(top = 18.dp).size(qr + 36.dp).clip(RoundedCornerShape(26.dp)).background(Color.White).padding(18.dp), Alignment.Center) { if (link != null) QrView(link, Modifier.size(qr), center = mascot) else Text("Menyiapkan kode…", color = Color(0xFF4A4F5C), fontSize = 13.sp) }
        Text("Pindai untuk membuka profil ini di NinoNime", color = Color.White.copy(alpha = .92f), fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
    }

/** Warna kartu QR: warna pilihan pemiliknya, atau ungu NinoNime. Selalu cukup gelap untuk tulisan putih. */
internal fun qrColors(primary: Color?, accent: Color?): List<Color> {
    fun deep(c: Color) = Color(c.red * .62f, c.green * .62f, c.blue * .62f)
    val a = primary?.let(::deep); val b = accent?.let(::deep)
    return if (a == null && b == null) listOf(Color(0xFF4A59C4), Color(0xFF7C40A6), Color(0xFFB53F73)) else listOf(a ?: b!!, b ?: a!!)
}

// ---------------------------------------------------------------- kilas balik
@Composable
internal fun FlashCard(f: Flashback, onOpen: () -> Unit, modifier: Modifier = Modifier, mascot: @Composable () -> Unit, cover: @Composable () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(listOf(Color(0xFF2B3566), Color(0xFF1A2036)))).border(1.dp, Color.White.copy(alpha = .09f), shape).clickable(onClick = onOpen).padding(18.dp)) {
        Box(Modifier.align(Alignment.TopEnd).size(88.dp)) { mascot() }
        Column {
            Text(f.whenLine, color = Color(0xFF9FB4FF), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            Text(f.line, color = Tx, fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp, end = 98.dp).heightIn(min = 50.dp))
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
                Box(Modifier.size(62.dp, 88.dp).clip(RoundedCornerShape(12.dp)).background(S2)) { cover() }
                Column(Modifier.weight(1f)) {
                    Text(f.title, color = Tx, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(f.detail, color = Mu, fontSize = 12.5.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Pill("Tonton lagi", Gold, Ink, Modifier.padding(top = 8.dp), onOpen)
                }
            }
        }
    }
}

/** Tawaran rekap bulan lalu, selama lima hari pertama tiap bulan. */
@Composable
internal fun RecapReadyCard(month: YearMonth, onOpen: () -> Unit, modifier: Modifier = Modifier, mascot: @Composable () -> Unit) =
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFF6B1B22), Color(0xFF2A1B3A)))).clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(70.dp)) { mascot() }
        Column(Modifier.weight(1f)) {
            Text("Rekap ${FlashbackLogic.monthName(month).substringBefore(' ')} sudah jadi", color = Color.White, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
            Text("Lihat tontonanmu sebulan penuh, lalu bagikan atau bandingkan dengan teman.", color = Color(0xFFE6CBD2), fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }

// ---------------------------------------------------------------- rekap bulanan dan banding
/** Pilih bulan; berhenti di [first] dan bulan ini. */
@Composable
internal fun MonthBar(now: YearMonth, first: YearMonth, modifier: Modifier = Modifier, last: YearMonth = YearMonth.now(), onPick: (YearMonth) -> Unit) = Row(modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
    @Composable fun Step(mark: String, label: String, on: Boolean, go: () -> Unit) = Box(Modifier.size(44.dp).semantics { contentDescription = label }.clip(CircleShape).background(S2.copy(alpha = if (on) 1f else .4f)).clickable(enabled = on, onClick = go), Alignment.Center) { Text(mark, color = if (on) Tx else Mu.copy(alpha = .4f), fontSize = 20.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold) }
    Step("‹", "Bulan sebelumnya", now > first) { onPick(now.minusMonths(1)) }
    Text(FlashbackLogic.monthName(now), color = Tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.width(168.dp))
    Step("›", "Bulan berikutnya", now < last) { onPick(now.plusMonths(1)) }
}

/** Rekap dua orang berdampingan. */
@Composable
internal fun DuelCard(d: RecapDuel, modifier: Modifier = Modifier, me: @Composable () -> Unit, them: @Composable () -> Unit, cover: @Composable (String, String) -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(listOf(Color(0xFF2B2418), Color(0xFF0F1623), Color(0xFF12283A)))).border(1.dp, Color.White.copy(alpha = .09f), shape).padding(18.dp)) {
        Text("Rekap ${FlashbackLogic.monthName(d.month)}", color = Mu, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Side("Kamu", d.lead > 0, Gold, Modifier.weight(1f), me); Text("VS", color = Mu, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold); Side(d.name, d.lead < 0, Sky, Modifier.weight(1f), them)
        }
        Text(d.verdict, color = Tx, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Race("Waktu menonton", d.me.minutes, d.them.minutes) { short(it) }
            Race("Episode selesai", d.me.episodes, d.them.episodes); Race("Judul", d.me.anime, d.them.anime); Race("Hari aktif", d.me.active, d.them.active)
        }
        if (d.common > 0) {
            Text(if (d.common == 1) "1 judul sama-sama kalian tonton" else "${d.common} judul sama-sama kalian tonton", color = Tx, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 9.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                d.titles.take(5).forEach { (t, c) -> Box(Modifier.weight(1f).aspectRatio(2f / 3f).clip(RoundedCornerShape(11.dp)).background(S2)) { cover(c, t) } }
                repeat((5 - d.titles.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private fun short(min: Int) = if (min >= 60) "${min / 60}j ${min % 60}m" else "${min}m"

@Composable
private fun Side(name: String, win: Boolean, tone: Color, modifier: Modifier, face: @Composable () -> Unit) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(82.dp).border(3.dp, if (win) tone else Color.White.copy(alpha = .12f), CircleShape).padding(6.dp), Alignment.Center) { face() }
    Text(name, color = if (win) tone else Tx, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp))
}

/** Dua angka dan batang yang terbagi menurut keduanya. */
@Composable
private fun Race(label: String, a: Int, b: Int, text: (Int) -> String = { "$it" }) = Column {
    var on by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { on = true }
    val want = if (a + b == 0) .5f else (a.toFloat() / (a + b)).coerceIn(.04f, .96f)
    val part by animateFloatAsState(if (on) want else .5f, tween(900, 120, FastOutSlowInEasing), label = "banding")
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(text(a), color = if (a > b) Gold else Soft, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(label, color = Mu, fontSize = 12.5.sp, maxLines = 1)
        Text(text(b), color = if (b > a) Color(0xFF7FD4FF) else Soft, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
    Row(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp), Arrangement.spacedBy(4.dp)) {
        Box(Modifier.weight(part).height(8.dp).clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 2.dp, bottomEnd = 2.dp)).background(Gold)); Box(Modifier.weight(1f - part).height(8.dp).clip(RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 8.dp, bottomEnd = 8.dp)).background(Sky))
    }
}

/** Angka sebulan milik sendiri, empat kotak. */
@Composable
internal fun MonthTiles(s: MonthStats, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    for ((n, l) in listOf(short(s.minutes) to "waktu menonton", "${s.episodes}" to "episode selesai", "${s.anime}" to "judul", "${s.active}" to "hari aktif")) Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(S1).padding(horizontal = 14.dp, vertical = 14.dp)) {
        Text(n, color = Gold, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1); Text(l, color = Mu, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------- peta jalan
/** Isi peta jalan. [onEdit] bukan null = developer; null di dalamnya berarti menambah. */
@Composable
internal fun RoadmapView(items: List<RoadItem>, onVote: (RoadItem) -> Unit, onEdit: ((RoadItem?) -> Unit)?, modifier: Modifier = Modifier, mascot: @Composable () -> Unit) = Column(modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(84.dp)) { mascot() }
        Text("Yang sedang dan akan dibuat. Dukung yang paling kamu mau, boleh lebih dari satu.", color = Soft, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
    }
    if (onEdit != null) Pill("Tambah rencana", S2, Tx, Modifier.padding(top = 12.dp)) { onEdit(null) }
    for (st in RoadState.entries) {
        val l = items.filter { it.state == st }; if (l.isEmpty()) continue
        Row(Modifier.padding(top = 20.dp, bottom = 9.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Box(Modifier.size(9.dp).background(when (st) { RoadState.DOING -> Gold; RoadState.PLAN -> Sky; RoadState.DONE -> Ok }, CircleShape)); Text(st.title, color = Tx, fontSize = 14.5.sp, fontWeight = FontWeight.Bold) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { l.forEach { RoadRow(it, onVote, onEdit) } }
    }
}

@Composable
private fun RoadRow(x: RoadItem, onVote: (RoadItem) -> Unit, onEdit: ((RoadItem?) -> Unit)?) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(S1).then(if (onEdit != null) Modifier.clickable { onEdit(x) } else Modifier).padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 3.dp)) {
            Text(x.title, color = Tx, fontSize = 14.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
            if (x.note.isNotBlank()) Text(x.note, color = Mu, fontSize = 12.5.sp, lineHeight = 17.5.sp)
            if (x.state == RoadState.DONE && x.doneOn.length >= 10) Text("Terbit ${date(x.doneOn)}", color = Ok, fontSize = 12.sp, lineHeight = 17.sp)
        }
        if (x.state != RoadState.DONE) {
            val shape = RoundedCornerShape(14.dp)
            Column(Modifier.widthIn(min = 52.dp).heightIn(min = 52.dp).semantics { contentDescription = if (x.mine) "Batal mendukung, ${x.votes} dukungan" else "Dukung, ${x.votes} dukungan" }.clip(shape).background(if (x.mine) Gold else S2).border(1.dp, if (x.mine) Gold else Line, shape).clickable { onVote(x) }.padding(horizontal = 10.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                val ink = if (x.mine) Ink else Soft
                Canvas(Modifier.size(13.dp, 9.dp)) { drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(size.width / 2, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }, ink) }
                Text("${x.votes}", color = ink, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }

private fun date(iso: String) = runCatching { java.time.LocalDate.parse(iso.take(10)).let { "${it.dayOfMonth} ${FlashbackLogic.monthName(YearMonth.from(it))}" } }.getOrDefault("")
