package com.ninonime.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import com.ninonime.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Level
import com.ninonime.app.ui.common.AvatarImage
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle as DateStyle
import kotlin.random.Random

private val WIB = ZoneId.of("Asia/Jakarta")
/** Palet merek NinoNime: merah dan emas sebagai aksen, abu redup untuk teks pendukung. */
private val Violet = Color(0xFFA3ACBD)
private val Pink = Color(0xFFFF6B70)
private val Teal = Color(0xFFF6C85C)

private fun monthName(d: LocalDate) = d.month.getDisplayName(DateStyle.FULL, ID)

/** Judul rekap menurut kalender WIB: Minggu Ini / nama bulan / tahun. */
internal fun recapTitle(period: String): String {
    val t = LocalDate.now(WIB)
    return when (period) { "year" -> "Rekap ${t.year}"; "month" -> "Rekap ${monthName(t)}"; else -> "Rekap Minggu Ini" }
}

private fun recapRange(period: String): String {
    val t = LocalDate.now(WIB)
    return when (period) {
        "year" -> "${t.year} · Januari sampai ${monthName(t)}"
        "month" -> "${monthName(t)} ${t.year}"
        else -> { val s = t.minusDays((t.dayOfWeek.value - 1).toLong()); "${s.dayOfMonth} ${s.month.getDisplayName(DateStyle.SHORT, ID)} - ${t.dayOfMonth} ${t.month.getDisplayName(DateStyle.SHORT, ID)} ${t.year}" }
    }
}

private fun watch(min: Int) = if (min >= 60) "${min / 60}j ${min % 60}m" else "${min}m"

/** Kartu rekap bergaya cerita: latar ungu berbintang, angka besar, 3 anime teratas, genre favorit, dan baris statistik. */
@Composable
internal fun RecapCard(r: Exp.Recap) {
    val shape = RoundedCornerShape(34.dp)
    val stars = remember { val rnd = Random(11); List(46) { Triple(Offset(rnd.nextFloat(), rnd.nextFloat()), .6f + rnd.nextFloat() * 1.6f, .12f + rnd.nextFloat() * .5f) } }
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Nn.Bg)
            .drawBehind {
                drawRect(Brush.radialGradient(listOf(Nn.Red.copy(alpha = .40f), Color.Transparent), Offset(0f, 0f), size.width * 1.1f))
                drawRect(Brush.radialGradient(listOf(Nn.Gold.copy(alpha = .22f), Color.Transparent), Offset(size.width, size.height), size.width * 1.0f))
                stars.forEach { (o, rad, a) -> drawCircle(Color.White.copy(alpha = a), rad.dp.toPx(), Offset(o.x * size.width, o.y * size.height)) } }
            .border(1.dp, Color.White.copy(alpha = .08f), shape).padding(horizontal = 18.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RecapHeader()
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "NINONIME  ·  ${r.period.let { when (it) { "year" -> "TAHUN KALENDER"; "month" -> "BULAN KALENDER"; else -> "MINGGU KALENDER" } }}",
                fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Violet.copy(alpha = .7f), letterSpacing = 2.sp,
            )
            Text(
                recapTitle(r.period), fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 38.sp,
                style = TextStyle(brush = Brush.horizontalGradient(listOf(Color.White, Color(0xFFF6C85C)))),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.width(30.dp).height(4.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(Nn.Red, Nn.Gold))))
                Text(recapRange(r.period), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold)
            }
        }
        BigStats(r)
        if (r.top.isNotEmpty()) {
            Label("PALING SERING DITONTON")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { r.top.take(3).forEachIndexed { i, a -> TopRow(i, a) } }
        } else Text("Belum ada tontonan di periode ini. Tonton anime untuk mengisi rekapmu!", fontSize = 13.sp, color = Violet.copy(alpha = .8f))
        if (r.genres.isNotEmpty()) {
            Label("GENRE FAVORIT")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { r.genres.take(3).forEachIndexed { i, g -> GenreChip(g.first, g.second, listOf(Nn.RedT, Nn.Gold, Color(0xFFF2F4F8))[i]) } }
        }
        StatsBar(r)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painterResource(R.drawable.logo), "NinoNime", Modifier.height(40.dp))
            Spacer(Modifier.weight(1f))
            Text("Rekap tontonan", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu, letterSpacing = 1.4.sp)
        }
    }
}

@Composable
private fun RecapHeader() {
    val p = Account.profile
    val lv = Level.of(p?.exp ?: 0, p?.role.orEmpty())
    val name = p?.name?.takeIf { it.isNotBlank() } ?: Account.username ?: "Pengguna"
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(62.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Nn.Red, Nn.Gold))).padding(2.5.dp).clip(CircleShape).background(Nn.S2), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), color = Nn.Gold, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            p?.avatar?.let { AvatarImage(it, Modifier.fillMaxSize()) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(name, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill("Lv. ${lv.lv}", Nn.Gold)
                Pill(lv.rank, lv.color)
            }
        }
        val streak = Exp.daily?.streak ?: 0
        Row(
            Modifier.clip(CircleShape).background(Color(0x33F2B33D)).border(1.dp, Color(0x66F2B33D), CircleShape).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(NnIcons.get("flame", 2.2f), null, tint = Nn.Gold, modifier = Modifier.size(16.dp))
            Text("$streak hari", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFF6C85C))
        }
    }
}

@Composable
private fun Pill(t: String, c: Color) =
    Text(t, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.clip(CircleShape).background(c.copy(alpha = .35f)).border(1.dp, c.copy(alpha = .5f), CircleShape).padding(horizontal = 11.dp, vertical = 4.dp))

@Composable
private fun Label(t: String) = Text(t, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Violet.copy(alpha = .75f), letterSpacing = 1.8.sp, modifier = Modifier.padding(top = 4.dp))

@Composable
private fun BigStats(r: Exp.Recap) {
    val shape = RoundedCornerShape(24.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = .07f)).border(1.dp, Color.White.copy(alpha = .1f), shape).padding(vertical = 16.dp)) {
        BigStat("${r.episodes}", "EPISODE", "ditonton", Brush.verticalGradient(listOf(Color(0xFFF6C85C), Nn.Gold)), Modifier.weight(1f))
        Box(Modifier.width(1.dp).height(70.dp).background(Color.White.copy(alpha = .12f)).align(Alignment.CenterVertically))
        BigStat("${r.anime}", "SERIES", "berbeda", Brush.verticalGradient(listOf(Color(0xFFFF6B70), Nn.Red)), Modifier.weight(1f))
    }
}

@Composable
private fun BigStat(n: String, a: String, b: String, brush: Brush, modifier: Modifier) =
    Column(modifier.padding(horizontal = 18.dp)) {
        Text(n, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 46.sp, style = TextStyle(brush = brush), maxLines = 1)
        Text(a, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, letterSpacing = 1.5.sp)
        Text(b, fontSize = 12.sp, color = Violet.copy(alpha = .7f))
    }

@Composable
private fun TopRow(i: Int, a: Exp.TopAnime) {
    val medal = listOf(Color(0xFFF2B33D), Color(0xFFC9D0DC), Color(0xFFD08A57))[i]
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = .07f)).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(medal), contentAlignment = Alignment.Center) { Text("${i + 1}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF1A1200)) }
        CoverImage(a.cover, a.title, Modifier.size(38.dp, 52.dp).clip(RoundedCornerShape(7.dp)))
        Text(a.title.ifBlank { "Anime #${a.id}" }, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
        Text("${a.eps} eps", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Nn.RedT, modifier = Modifier.clip(CircleShape).background(Color(0x33E0242B)).padding(horizontal = 11.dp, vertical = 6.dp))
    }
}

@Composable
private fun GenreChip(name: String, n: Int, c: Color) =
    Row(
        Modifier.clip(CircleShape).background(c.copy(alpha = .16f)).border(1.dp, c.copy(alpha = .5f), CircleShape).padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1)
        Text("$n", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = c)
    }

@Composable
private fun StatsBar(r: Exp.Recap) {
    val shape = RoundedCornerShape(22.dp)
    val exp = if (r.exp >= 1000) "%.1f rb".format(ID, r.exp / 1000.0) else "${r.exp}"
    val cells = listOf(
        Triple("sparkle", exp, "EXP") to Nn.Gold, Triple("msg", "${r.comments}", "Komentar") to Nn.RedT,
        Triple("heart", "${r.likes}", "Like") to Pink, Triple("reply", "${r.chats}", "Chat") to Nn.Gold,
        Triple("clock", watch(r.minutes), "Waktu") to Color(0xFFF6C85C),
    )
    Row(Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = .07f)).border(1.dp, Color.White.copy(alpha = .1f), shape).padding(vertical = 12.dp)) {
        cells.forEachIndexed { i, (t, c) ->
            if (i > 0) Box(Modifier.width(1.dp).height(52.dp).background(Color.White.copy(alpha = .1f)).align(Alignment.CenterVertically))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(NnIcons.get(t.first, 2.2f), null, tint = c, modifier = Modifier.size(18.dp))
                Text(t.second, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 1)
                Text(t.third, fontSize = 10.5.sp, color = Violet.copy(alpha = .75f), maxLines = 1)
            }
        }
    }
}
