package com.ninonime.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.R
import com.ninonime.app.data.Account
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Level
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle as DateStyle
import kotlin.random.Random

private val WIB = ZoneId.of("Asia/Jakarta")
private val Soft = Color(0xFFA3ACBD)
private val GoldL = Color(0xFFF6C85C)

private fun monthName(d: LocalDate) = d.month.getDisplayName(DateStyle.FULL, ID)

/** Judul rekap menurut kalender WIB: Minggu Ini / nama bulan / tahun. */
internal fun recapTitle(period: String, month: java.time.YearMonth? = null): String {
    if (month != null) return "Rekap ${monthName(month.atDay(1))}"
    val t = LocalDate.now(WIB)
    return when (period) { "year" -> "Rekap ${t.year}"; "month" -> "Rekap ${monthName(t)}"; else -> "Rekap Minggu Ini" }
}

private fun recapRange(period: String, month: java.time.YearMonth? = null): String {
    if (month != null) return "1 - ${month.lengthOfMonth()} ${monthName(month.atDay(1))} ${month.year}"
    val t = LocalDate.now(WIB)
    return when (period) {
        "year" -> "Januari - ${monthName(t)} ${t.year}"
        "month" -> "1 - ${t.dayOfMonth} ${monthName(t)} ${t.year}"
        else -> { val s = t.minusDays((t.dayOfWeek.value - 1).toLong()); "${s.dayOfMonth} ${s.month.getDisplayName(DateStyle.SHORT, ID)} - ${t.dayOfMonth} ${t.month.getDisplayName(DateStyle.SHORT, ID)} ${t.year}" }
    }
}

/** Format ringkas tanpa spasi agar muat di 12 kolom grafik tahunan. */
private fun watchShort(min: Int) = if (min >= 60) "${min / 60}j${min % 60}m" else "${min}m"

private fun watch(min: Int) = if (min >= 60) "${min / 60}j ${min % 60}m" else "${min}m"

/** Kartu rekap bergaya Ninokuu dalam palet NinoNime: profil + streak, judul, dua angka besar, grafik, 3 anime teratas, genre, statistik, logo. */
@Composable
internal fun RecapCard(r: Exp.Recap) =
    androidx.compose.material3.ProvideTextStyle(androidx.compose.material3.LocalTextStyle.current.copy(fontFamily = RecapSerif)) { RecapCardBody(r) }

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RecapCardBody(r: Exp.Recap) {
    val shape = RoundedCornerShape(30.dp)
    val stars = remember { val rnd = Random(11); List(40) { Triple(Offset(rnd.nextFloat(), rnd.nextFloat()), .6f + rnd.nextFloat() * 1.4f, .10f + rnd.nextFloat() * .4f) } }
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Nn.Bg)
            .drawBehind {
                drawRect(Brush.radialGradient(listOf(Nn.Red.copy(alpha = .38f), Color.Transparent), Offset(0f, 0f), size.width * 1.1f))
                drawRect(Brush.radialGradient(listOf(Nn.Gold.copy(alpha = .20f), Color.Transparent), Offset(size.width, size.height), size.width * 1.0f))
                stars.forEach { (o, rad, a) -> drawCircle(Color.White.copy(alpha = a), rad.dp.toPx(), Offset(o.x * size.width, o.y * size.height)) }
            }
            .border(1.dp, Color.White.copy(alpha = .08f), shape).padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RecapHeader()
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "NINONIME  ·  ${when (r.period) { "year" -> "TAHUN INI"; "month" -> if (r.month != null) "REKAP BULANAN" else "BULAN INI"; else -> "MINGGU INI" }}",
                fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Soft, letterSpacing = 2.sp,
            )
            Text(
                recapTitle(r.period, r.month), fontFamily = RecapDisplay, fontSize = 33.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 40.sp,
                style = TextStyle(brush = Brush.horizontalGradient(listOf(Color.White, GoldL))),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.width(30.dp).height(4.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(Nn.Red, Nn.Gold))))
                Text(recapRange(r.period, r.month), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold)
            }
        }
        BigStats(r)
        RecapChart(r)
        if (r.top.isNotEmpty()) {
            Text("Paling sering ditonton", fontFamily = RecapDisplay, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx)
            TopGrid(r.top.take(3))
        } else Text("Belum ada tontonan di periode ini.", fontSize = 13.sp, color = Soft)
        if (r.genres.isNotEmpty()) {
            Text("Genre favorit", fontFamily = RecapDisplay, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx)
            // chip ramping selebar isinya; bila tidak muat satu baris, chip turun ke baris berikutnya (nama genre tidak pernah dipotong)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                r.genres.take(3).forEachIndexed { i, g -> GenreChip(g.first, g.second, listOf(Nn.RedT, Nn.Gold, Color(0xFFF2F4F8))[i]) }
            }
        }
        StatsBar(r)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.logo), "NinoNime", Modifier.height(38.dp))
        }
    }
}

@Composable
private fun RecapHeader() {
    val p = Account.profile
    val lv = Level.of(p?.exp ?: 0, p?.role.orEmpty())
    val name = p?.name?.takeIf { it.isNotBlank() } ?: Account.username ?: "Pengguna"
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LevelAvatar(p, lv.color, lv.lv, 58.dp, name)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, Modifier.weight(1f), fontFamily = RecapDisplay, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val streak = Exp.daily?.streak ?: 0
                Row(
                    Modifier.clip(CircleShape).background(Color(0x33F2B33D)).border(1.dp, Color(0x66F2B33D), CircleShape).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(NnIcons.get("flame", 2.2f), null, tint = Nn.Gold, modifier = Modifier.size(14.dp))
                    Text("$streak hari", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = GoldL, maxLines = 1)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Lv. ${lv.lv}", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1,
                    modifier = Modifier.clip(CircleShape).background(Nn.Gold.copy(alpha = .3f)).border(1.dp, Nn.Gold.copy(alpha = .5f), CircleShape).padding(horizontal = 11.dp, vertical = 4.dp))
                RankPill(lv.rank, lv.color, Modifier.weight(1f, fill = false), lv = lv.lv)
            }
        }
    }
}

@Composable
private fun BigStats(r: Exp.Recap) {
    val shape = RoundedCornerShape(24.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = .07f)).border(1.dp, Color.White.copy(alpha = .1f), shape).padding(vertical = 14.dp)) {
        BigStat("${r.episodes}", "EPISODE", "ditonton sampai habis", Brush.verticalGradient(listOf(GoldL, Nn.Gold)), Modifier.weight(1f))
        Box(Modifier.width(1.dp).height(70.dp).background(Color.White.copy(alpha = .12f)).align(Alignment.CenterVertically))
        BigStat("${r.anime}", "SERIES", "judul berbeda", Brush.verticalGradient(listOf(Color(0xFFFF6B70), Nn.Red)), Modifier.weight(1f))
    }
}

@Composable
private fun BigStat(n: String, a: String, b: String, brush: Brush, modifier: Modifier) =
    Column(modifier.padding(horizontal = 16.dp)) {
        Text(n, fontFamily = RecapDisplay, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 48.sp, style = TextStyle(brush = brush), maxLines = 1)
        Text(a, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, letterSpacing = 1.5.sp)
        Text(b, fontSize = 11.5.sp, color = Soft, maxLines = 1)
    }

private class Slot(val v: Int, val top: String?, val name: String, val sub: String?)

/** Grafik menit menonton: minggu = Sen..Min bernilai di atas batang, bulan = tiap tanggal, tahun = tiap bulan. */
@Composable
private fun RecapChart(r: Exp.Recap) {
    val today = LocalDate.now(WIB)
    val days = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
    val months = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
    val slots: List<Slot> = when (r.period) {
        "week" -> { val mon = today.minusDays((today.dayOfWeek.value - 1).toLong()); List(7) { i ->
            val v = r.series.getOrNull(i)?.v ?: 0; Slot(v, if (v > 0) watch(v) else null, days[i], "${mon.plusDays(i.toLong()).dayOfMonth}") } }
        "year" -> List(12) { i -> val v = r.series.getOrNull(i)?.v ?: 0; Slot(v, if (v > 0) watchShort(v) else null, months[i], null) }
        // bulanan: tanpa label jam di atas bar (31 bar terlalu rapat, teksnya saling tindih)
        else -> r.series.mapIndexed { i, b -> Slot(b.v, null, if (i == 0 || i == r.series.lastIndex) "${i + 1}" else "", null) }
    }
    SlotChart(slots, r.period)
}

@Composable
private fun SlotChart(slots: List<Slot>, period: String) {
    val max = (slots.maxOfOrNull { it.v } ?: 0).coerceAtLeast(1)
    val chartH = 56
    val gap = if (slots.size > 14) 2.dp else 8.dp
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().height((chartH + if (slots.any { it.top != null }) 18 else 0).dp), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Bottom) {
            slots.forEach { s ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    if (s.top != null) Text(s.top, Modifier.wrapContentWidth(unbounded = true), fontSize = if (period == "week") 10.5.sp else 9.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold, maxLines = 1, softWrap = false)
                    if (s.top != null) Spacer(Modifier.height(3.dp))
                    val h = if (s.v > 0) (chartH * s.v / max.toFloat()).coerceAtLeast(8f) else 3f
                    Box(
                        Modifier.fillMaxWidth().height(h.dp).clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                            .background(if (s.v > 0) Brush.verticalGradient(listOf(Nn.Gold, Nn.Red)) else Brush.verticalGradient(listOf(Color.White.copy(alpha = .14f), Color.White.copy(alpha = .14f)))),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            slots.forEach { s ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(s.name, fontSize = if (period == "month") 10.sp else 11.sp, color = Soft, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
                    s.sub?.let { Text(it, fontSize = 11.sp, color = Soft, maxLines = 1) }
                }
            }
        }
    }
}

@Composable
private fun TopGrid(top: List<Exp.TopAnime>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (i in 0 until 3) {
            val a = top.getOrNull(i)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (a != null) {
                    Box {
                        CoverImage(a.cover, a.title, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(14.dp)))
                        Text(
                            "${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = if (i == 0) Color(0xFF1A1200) else Color.White, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(6.dp).size(26.dp).clip(CircleShape).background(if (i == 0) Nn.Gold else Color(0xCC0B1018)).padding(top = 3.dp),
                        )
                    }
                    Text(a.title.ifBlank { "Anime #${a.id}" }, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp)
                    Text("${a.eps} episode", fontSize = 12.sp, color = Soft)
                }
            }
        }
    }
}

@Composable
private fun GenreChip(name: String, n: Int, c: Color, modifier: Modifier = Modifier) =
    Row(
        modifier.clip(CircleShape).background(c.copy(alpha = .16f)).border(1.dp, c.copy(alpha = .5f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1, softWrap = false)
        Text("$n", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = c, maxLines = 1, softWrap = false)
    }

@Composable
private fun StatsBar(r: Exp.Recap) {
    val shape = RoundedCornerShape(22.dp)
    val exp = if (r.exp >= 1000) "%.1f rb".format(ID, r.exp / 1000.0) else "${r.exp}"
    val days = when (r.period) { "year" -> LocalDate.now(WIB).dayOfYear; "month" -> LocalDate.now(WIB).dayOfMonth; else -> LocalDate.now(WIB).dayOfWeek.value }
    val cells = listOf(
        Triple("sparkle", exp, "EXP") to Nn.Gold, Triple("heart", "${r.likes}", "Like") to Nn.RedT, Triple("msg", "${r.comments}", "Komentar") to Nn.RedT,
        Triple("clock", watch(r.minutes), "Waktu") to GoldL, Triple("cal", "${r.active}/$days", "Hari aktif") to Nn.Gold,
    )
    Row(Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = .07f)).border(1.dp, Color.White.copy(alpha = .1f), shape).padding(vertical = 12.dp)) {
        cells.forEach { (t, c) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(NnIcons.get(t.first, 2.2f), null, tint = c, modifier = Modifier.size(18.dp))
                Text(t.second, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 1, softWrap = false)
                Text(t.third, fontSize = 10.sp, color = Soft, maxLines = 1, softWrap = false)
            }
        }
    }
}


/** Data rekap bacaan Ninokuu: dihitung dari read_log (chapter dibaca sampai habis) per minggu / bulan kalender WIB. */
internal class KomikRecap(val period: String, val chapters: Int, val series: Int, val active: Int, val days: Int, val exp: Int, val perDay: List<Int>, val top: List<Triple<String, String, Int>>, val likes: Int = 0, val collection: Int = 0)

/** Kartu rekap bacaan: susunan dan gaya sama dengan [RecapCard] (profil + streak, judul, dua angka besar, grafik, 3 judul teratas, statistik, logo Ninokuu). */
@Composable
internal fun KomikRecapCard(r: KomikRecap) =
    androidx.compose.material3.ProvideTextStyle(androidx.compose.material3.LocalTextStyle.current.copy(fontFamily = RecapSerif)) { KomikRecapBody(r) }

@Composable
private fun KomikRecapBody(r: KomikRecap) {
    val shape = RoundedCornerShape(30.dp)
    val stars = remember { val rnd = Random(11); List(40) { Triple(Offset(rnd.nextFloat(), rnd.nextFloat()), .6f + rnd.nextFloat() * 1.4f, .10f + rnd.nextFloat() * .4f) } }
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Nn.Bg)
            .drawBehind {
                drawRect(Brush.radialGradient(listOf(Nn.Red.copy(alpha = .38f), Color.Transparent), Offset(0f, 0f), size.width * 1.1f))
                drawRect(Brush.radialGradient(listOf(Nn.Gold.copy(alpha = .20f), Color.Transparent), Offset(size.width, size.height), size.width * 1.0f))
                stars.forEach { (o, rad, a) -> drawCircle(Color.White.copy(alpha = a), rad.dp.toPx(), Offset(o.x * size.width, o.y * size.height)) }
            }
            .border(1.dp, Color.White.copy(alpha = .08f), shape).padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RecapHeader()
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("NINOKUU  ·  ${if (r.period == "month") "BULAN INI" else "MINGGU INI"}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Soft, letterSpacing = 2.sp)
            Text(
                recapTitle(r.period), fontFamily = RecapDisplay, fontSize = 33.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 40.sp,
                style = TextStyle(brush = Brush.horizontalGradient(listOf(Color.White, GoldL))),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.width(30.dp).height(4.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(Nn.Red, Nn.Gold))))
                Text(recapRange(r.period), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold)
            }
        }
        val bs = RoundedCornerShape(24.dp)
        Row(Modifier.fillMaxWidth().clip(bs).background(Color.White.copy(alpha = .07f)).border(1.dp, Color.White.copy(alpha = .1f), bs).padding(vertical = 14.dp)) {
            BigStat("${r.chapters}", "CHAPTER", "dibaca sampai habis", Brush.verticalGradient(listOf(GoldL, Nn.Gold)), Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(70.dp).background(Color.White.copy(alpha = .12f)).align(Alignment.CenterVertically))
            BigStat("${r.series}", "SERIES", "judul berbeda", Brush.verticalGradient(listOf(Color(0xFFFF6B70), Nn.Red)), Modifier.weight(1f))
        }
        val dn = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
        val today = LocalDate.now(WIB)
        val mon = today.minusDays((today.dayOfWeek.value - 1).toLong())
        SlotChart(
            r.perDay.mapIndexed { i, v ->
                if (r.period == "week") Slot(v, if (v > 0) "$v" else null, dn[i], "${mon.plusDays(i.toLong()).dayOfMonth}")
                // bulanan: tanpa angka di atas batang (31 batang terlalu rapat), sama dengan rekap tontonan
                else Slot(v, null, if (i == 0 || i == r.perDay.lastIndex) "${i + 1}" else "", null)
            },
            r.period,
        )
        if (r.top.isNotEmpty()) {
            Text("Paling sering dibaca", fontFamily = RecapDisplay, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (i in 0 until 3) {
                    val a = r.top.getOrNull(i)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (a != null) {
                            Box {
                                CoverImage(a.second, a.first, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(14.dp)))
                                Text(
                                    "${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = if (i == 0) Color(0xFF1A1200) else Color.White, textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(6.dp).size(26.dp).clip(CircleShape).background(if (i == 0) Nn.Gold else Color(0xCC0B1018)).padding(top = 3.dp),
                                )
                            }
                            Text(a.first.ifBlank { "Komik" }, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp)
                            Text("${a.third} chapter", fontSize = 12.sp, color = Soft)
                        }
                    }
                }
            }
        } else Text("Belum ada chapter yang dibaca sampai habis di periode ini.", fontSize = 13.sp, color = Soft)
        val ss = RoundedCornerShape(22.dp)
        val exp = if (r.exp >= 1000) "%.1f rb".format(ID, r.exp / 1000.0) else "${r.exp}"
        val cells = listOf(
            Triple("sparkle", exp, "EXP") to Nn.Gold, Triple("heart", "${r.likes}", "Like") to Nn.RedT,
            Triple("bookmark", "${r.collection}", "Koleksi") to Nn.RedT, Triple("cal", "${r.active}/${r.days}", "Hari aktif") to Nn.Gold,
        )
        Row(Modifier.fillMaxWidth().clip(ss).background(Color.White.copy(alpha = .07f)).border(1.dp, Color.White.copy(alpha = .1f), ss).padding(vertical = 12.dp)) {
            cells.forEach { (t, c) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(NnIcons.get(t.first, 2.2f), null, tint = c, modifier = Modifier.size(18.dp))
                    Text(t.second, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 1, softWrap = false)
                    Text(t.third, fontSize = 10.sp, color = Soft, maxLines = 1, softWrap = false)
                }
            }
        }
        Image(painterResource(R.drawable.nk_wordmark), "Ninokuu", Modifier.height(30.dp))
    }
}
