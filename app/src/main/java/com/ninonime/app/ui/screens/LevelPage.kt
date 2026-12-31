package com.ninonime.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Level
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WIB = ZoneId.of("Asia/Jakarta")
internal val ID = Locale("id", "ID")
private val Orange = Color(0xFFFF8A3D)
private val Ok = Color(0xFF5DD39E)

/** Level & Rank: Ringkasan (streak, login, cara dapat EXP, jalan ke Rekap) · Riwayat EXP · Tangga rank. EXP dipakai bersama Ninokuu. */
@Composable
internal fun LevelPage() {
    LaunchedEffect(Unit) {
        runCatching { Account.refreshProfile() }; runCatching { Exp.refresh() }
        runCatching { Exp.history() }   // riwayat dimuat sejak halaman dibuka supaya tab Riwayat langsung tampil tanpa "Memuat"
    }
    var tab by remember { mutableStateOf(0) }
    val dir = remember { intArrayOf(0, 0) }       // [arah geser, tab sebelumnya]
    if (dir[1] != tab) { dir[0] = if (tab > dir[1]) 1 else -1; dir[1] = tab }
    LvTabs(listOf("Ringkasan", "Riwayat", "Tangga"), tab) { tab = it }
    Spacer(Modifier.height(14.dp))
    // isi baru hanya masuk (tanpa menumpuk isi lama): geser tipis dari arah tab + memudar masuk
    androidx.compose.runtime.key(tab) {
        val a = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(Unit) { a.animateTo(1f, tween(200)) }
        Column(
            Modifier.graphicsLayer { alpha = a.value; translationX = dir[0] * (1f - a.value) * 28.dp.toPx() },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (tab) { 0 -> Summary(); 1 -> History(); else -> Ladder() }
        }
    }
}

/**
 * Tab segmen dengan pil yang berubah bentuk (morph): saat pindah, sisi depan pil melaju lebih dulu dan sisi belakang menyusul,
 * jadi pil memanjang lalu mengerut ke tab tujuan (pegas teredam, bisa dibalik di tengah jalan). [subs] = keterangan kecil di bawah judul tab.
 */
@Composable
internal fun LvTabs(items: List<String>, sel: Int, subs: List<String> = emptyList(), onSel: (Int) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val l = remember { androidx.compose.animation.core.Animatable(sel.toFloat()) }
    val r = remember { androidx.compose.animation.core.Animatable(sel + 1f) }
    LaunchedEffect(sel) {
        val right = sel + 1f > r.value
        launch { l.animateTo(sel.toFloat(), androidx.compose.animation.core.spring(.8f, if (right) 520f else 300f)) }
        launch { r.animateTo(sel + 1f, androidx.compose.animation.core.spring(.8f, if (right) 300f else 520f)) }
    }
    val n = items.size
    Box(Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(4.dp)) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width / n
            drawRoundRect(
                Nn.Red, topLeft = Offset(w * l.value, 0f), size = Size((w * (r.value - l.value)).coerceAtLeast(1f), size.height),
                cornerRadius = CornerRadius(12.dp.toPx()),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            items.forEachIndexed { i, label ->
                val on = sel == i
                val fg = androidx.compose.ui.graphics.lerp(Nn.Mu, Color.White, (minOf(r.value, i + 1f) - maxOf(l.value, i.toFloat())).coerceIn(0f, 1f))
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(
                        remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null,
                    ) { onSel(i) }.padding(vertical = if (subs.isEmpty()) 9.dp else 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = fg, textAlign = TextAlign.Center, maxLines = 1)
                    subs.getOrNull(i)?.let { Text(it, fontSize = 10.5.sp, color = fg.copy(alpha = .8f), maxLines = 1) }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ Ringkasan
@Composable
private fun Summary() {
    val p = Account.profile
    val role = p?.role.orEmpty()
    val lv = Level.of(p?.exp ?: 0, role)
    val prog = Level.progress(p?.exp ?: 0, role)
    val frac = if (prog == null) 1f else (prog.first.toFloat() / prog.second).coerceIn(0f, 1f)
    val anim by animateFloatAsState(frac, tween(900), label = "lvRing")
    val d = Exp.daily

    // kartu utama
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(lv.color.copy(alpha = .16f), Nn.S1, Nn.S1)))
            .border(1.dp, lv.color.copy(alpha = .25f), RoundedCornerShape(22.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(96.dp)) {
                    val sw = 9.dp.toPx()
                    drawArc(Nn.S2, 0f, 360f, false, style = Stroke(sw))
                    drawArc(Brush.sweepGradient(listOf(Nn.Gold, Orange, Nn.Gold)), -90f, 360f * anim, false, style = Stroke(sw, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("LEVEL", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Nn.Mu, letterSpacing = 1.2.sp)
                    Text("${lv.lv}", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, lineHeight = 30.sp)
                    Text("${(frac * 100).toInt()}%", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Nn.Gold)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RankPill(lv.rank, lv.color, animate = true, lv = lv.lv, height = 40.dp)
                Text("%,d EXP".format(ID, p?.exp ?: 0), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                Text(
                    when {
                        prog == null && role == "developer" -> "Developer · Lv 99"
                        prog == null -> "Level maksimal tercapai"
                        else -> "%,d EXP lagi ke Lv %d".format(ID, prog.second - prog.first, lv.lv + 1)
                    }, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                )
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Nn.S2)) {
                    Box(Modifier.fillMaxWidth(anim.coerceAtLeast(.02f)).height(6.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(Nn.Gold, Nn.Red))))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniStat("${d?.streak ?: 0} Hari", "Streak", Modifier.weight(1f), flame = true)
            MiniStat("${d?.best ?: 0} hari", "Streak terbaik", Modifier.weight(1f))
            MiniStat(if (prog == null) "Lv.${lv.lv}" else "Lv.${minOf(99, lv.lv + 1)}", "Level berikutnya", Modifier.weight(1f))
        }
    }

    // kartu login harian → popup
    val claimed = d?.claimed == true
    val day = d?.day ?: 1
    val inWeek = ((day - 1) % 7) + 1
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(18.dp))
            .clickable { Exp.loginPopup = true }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background((if (claimed) Ok else Nn.Gold).copy(alpha = .16f)), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get(if (claimed) "check" else "cal", 2.2f), null, tint = if (claimed) Ok else Nn.Gold, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(if (claimed) "Login harian diklaim · Day $day" else "Klaim login harian · Day $day", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(
                if (claimed) "Minggu ke-${(day - 1) / 7 + 1} · kembali besok setelah 00.00 WIB supaya streak tidak putus"
                else "+${Exp.loginExp(day)} EXP · berlaku untuk NinoNime & Ninokuu", fontSize = 11.5.sp, color = Nn.Mu, lineHeight = 15.sp,
            )
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 1..7) Box(Modifier.width(18.dp).height(4.dp).clip(CircleShape).background(if (i < inWeek || (i == inWeek && claimed)) Nn.Gold else Nn.S2))
            }
        }
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }

    // rekap tontonan (halaman sendiri, seperti rekap bacaan di Ninokuu)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(18.dp))
            .clickable { AkunStore.recapBack = "level"; AkunStore.page = "recap" }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(Color(0xFF4F8CFF), Color(0xFF2F6BE0)))), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("send", 2.2f), null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Rekap tontonan", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Mingguan, bulanan, tahunan · bagikan sebagai gambar", fontSize = 11.5.sp, color = Nn.Mu)
        }
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }

    // cara dapat EXP
    SectionLabel("CARA DAPAT EXP")
    val t = Exp.today
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
        Way("cal", Nn.Gold, "Login harian", "+10–70 EXP", "Minggu 1: 10–40 EXP · tiap minggu +10 per hari (maks minggu ke-4: 40–70). Satu klaim untuk NinoNime & Ninokuu.",
            if (claimed) 1f else 0f, if (claimed) "Sudah diklaim hari ini" else "Belum diklaim", done = claimed)
        WayDiv()
        Way("flame", Orange, "7 hari beruntun", "+50 EXP", "Bonus tiap akhir minggu (Day 7, 14, 21, …)",
            (if (claimed) inWeek else inWeek - 1) / 7f, "${if (claimed) inWeek else inWeek - 1}/7 hari minggu ini")
        WayDiv()
        Way("tv", Nn.Red, "Menonton video", "+5 EXP", "Tiap 1 menit menonton · maks 90 menit/hari",
            (t?.watch ?: 0) / (t?.watchCap ?: 90).toFloat(), "${t?.watch ?: 0}/${t?.watchCap ?: 90} menit hari ini")
        WayDiv()
        Way("check", Ok, "Selesai menonton", "+10–50 EXP", "Sekali per episode/film · bonus +5 sampai +25 koin sesuai durasi.",
            (t?.episode ?: 0) / (t?.episodeCap ?: 200).toFloat(), "${t?.episode ?: 0}/${t?.episodeCap ?: 200} EXP · ${t?.coin ?: 0}/${t?.coinCap ?: 100} koin hari ini")
        WayDiv()
        Way("heart", Color(0xFFFF6B9A), "Like episode", "+3 EXP", "Sekali per episode",
            (t?.like ?: 0) / (t?.likeCap ?: 30).toFloat(), "${t?.like ?: 0}/${t?.likeCap ?: 30} hari ini")
        WayDiv()
        Text(
            "BACAAN · NINOKUU",
            style = MaterialTheme.typography.labelSmall,
            color = Nn.Mu,
            letterSpacing = 1.2.sp,
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 2.dp),
        )
        val readNow = t?.read ?: 0; val readCap = t?.readCap ?: 100
        Way(com.ninonime.app.ui.komik.KomikIcons.READ, Color(0xFF6FC3F2), "Baca chapter sampai habis", "+5 EXP", "Sekali per chapter",
            readNow / readCap.toFloat(), "$readNow/$readCap hari ini", done = readNow >= readCap)
        WayDiv()
        val likeComicNow = t?.likeComic ?: 0; val likeComicCap = t?.likeComicCap ?: 20
        Way("heart", Color(0xFFFF6B9A), "Like seri komik", "+5 EXP", "Sekali per komik",
            likeComicNow / likeComicCap.toFloat(), "$likeComicNow/$likeComicCap hari ini", done = likeComicNow >= likeComicCap)
        WayDiv()
        val likeChNow = t?.likeChapter ?: 0; val likeChCap = t?.likeChapterCap ?: 30
        Way("heart", Color(0xFFFF8A65), "Like chapter", "+3 EXP", "Sekali per chapter",
            likeChNow / likeChCap.toFloat(), "$likeChNow/$likeChCap hari ini", done = likeChNow >= likeChCap)
        WayDiv()
        val libNow = t?.library ?: 0; val libCap = t?.libraryCap ?: 20
        Way("tag", Nn.Gold, "Simpan komik ke koleksi", "+3 EXP", "Sekali per komik",
            libNow / libCap.toFloat(), "$libNow/$libCap hari ini", done = libNow >= libCap)
    }
    Text(
        "Levelnya satu dengan Ninokuu, jadi membaca manga juga menambah EXP. Progres harian dihitung sejak 00.00 WIB, dan " +
            "EXP per hari ada batasnya.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun MiniStat(big: String, small: String, modifier: Modifier, flame: Boolean = false) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Nn.S2.copy(alpha = .7f)).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (flame) Icon(NnIcons.get("flame", 2.2f), null, tint = Orange, modifier = Modifier.size(14.dp))
            Text(big, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (flame) Orange else Nn.Tx, maxLines = 1)
        }
        Text(small, fontSize = 10.5.sp, color = Nn.Mu, maxLines = 1)
    }
}

@Composable
internal fun SectionLabel(t: String) = Row(Modifier.padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Icon(NnIcons.get("star", 2f), null, tint = Nn.Gold, modifier = Modifier.size(14.dp))
    Text(t, style = MaterialTheme.typography.labelSmall, color = Nn.Mu, letterSpacing = 1.2.sp)
}

@Composable
internal fun WayDiv() = Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))

@Composable
private fun Way(icon: String, tint: Color, title: String, gain: String, sub: String, frac: Float, foot: String, done: Boolean = false) {
    val f by animateFloatAsState(frac.coerceIn(0f, 1f), tween(700), label = "way")
    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(tint.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            Icon(com.ninonime.app.ui.komik.KomikIcons.get(icon, 2.2f), null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(gain, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold)
            }
            Text(sub, fontSize = 11.5.sp, color = Nn.Mu, lineHeight = 15.sp)
            Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(5.dp).clip(CircleShape).background(Nn.S2)) {
                Box(Modifier.fillMaxWidth(f).height(5.dp).clip(CircleShape).background(Brush.horizontalGradient(if (done) listOf(Ok, Ok) else listOf(Orange, Nn.Red))))
            }
            Text(foot, fontSize = 11.sp, color = if (done) Ok else Nn.Mu)
        }
    }
}

// ------------------------------------------------------------------------------------------------ Riwayat EXP
@Composable
private fun History() {
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { Exp.history() }.onFailure { err = it.message ?: "Riwayat belum bisa dimuat."; if (Exp.historyCache == null) Exp.setHistoryEmpty() } }
    val l = Exp.historyCache
    when {
        l == null -> Text("Memuat riwayat…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(4.dp))
        l.isEmpty() -> Text(err ?: "Belum ada EXP. Tonton atau baca sesuatu dulu.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(4.dp))
        else -> {
            val today = LocalDate.now(WIB)
            val fmtDay = DateTimeFormatter.ofPattern("EEEE, d MMMM", ID)
            val fmtTime = DateTimeFormatter.ofPattern("HH.mm", ID)
            l.groupBy { Instant.ofEpochMilli(it.at).atZone(WIB).toLocalDate() }.forEach { (day, rows) ->
                val title = when (day) { today -> "HARI INI"; today.minusDays(1) -> "KEMARIN"; else -> day.format(fmtDay).uppercase(ID) }
                Row(Modifier.padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.labelSmall, color = Nn.Mu, letterSpacing = 1.2.sp, modifier = Modifier.weight(1f))
                    Text("+%,d EXP".format(ID, rows.sumOf { it.amount }), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Nn.Gold)
                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(18.dp))) {
                    rows.forEachIndexed { i, e ->
                        if (i > 0) WayDiv()
                        HistRow(e, Instant.ofEpochMilli(e.at).atZone(WIB).format(fmtTime))
                    }
                }
            }
            Text("Menampilkan 120 catatan terakhir dari NinoNime & Ninokuu.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(4.dp))
        }
    }
}

@Composable
private fun HistRow(e: Exp.Entry, time: String) {
    val tint = when (e.kind) {
        "login" -> Nn.Gold; "streak7" -> Orange; "nn_watch" -> Nn.Red; "nn_episode", "library" -> Ok
        "nn_like_ep", "like_comic", "like_chapter" -> Color(0xFFFF6B9A); else -> Color(0xFF6FC3F2)
    }
    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            Icon(com.ninonime.app.ui.komik.KomikIcons.get(if (e.kind == "read") com.ninonime.app.ui.komik.KomikIcons.READ else Exp.icon(e.kind), 2.2f), null, tint = tint, modifier = Modifier.size(19.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(Exp.label(e.kind), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                val anime = Exp.fromAnime(e.kind)
                if (e.kind != "login" && e.kind != "streak7") Text(
                    if (anime) "NinoNime" else "Ninokuu", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = if (anime) Nn.RedT else Color(0xFF6FC3F2),
                    modifier = Modifier.clip(RoundedCornerShape(5.dp)).background((if (anime) Nn.Red else Color(0xFF6FC3F2)).copy(alpha = .14f)).padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
            if (e.note.isNotBlank()) Text(e.note, fontSize = 12.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(time, fontSize = 11.sp, color = Nn.Mu.copy(alpha = .8f))
        }
        Text("+${e.amount} EXP", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold)
    }
}

// ------------------------------------------------------------------------------------------------ Tangga rank
private fun fmt(n: Long) = java.text.NumberFormat.getIntegerInstance(java.util.Locale("id", "ID")).format(n)

@Composable
private fun Ladder() {
    val p = Account.profile
    val lv = Level.of(p?.exp ?: 0, p?.role.orEmpty())
    val steps = Level.ladder
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // ikon grafik batang kecil (NnIcons tidak punya "chart"; ui/theme tidak diubah)
                Row(Modifier.size(18.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                    for (h in listOf(8, 13, 18)) Box(Modifier.width(4.dp).height(h.dp).clip(RoundedCornerShape(1.dp)).background(Nn.Gold))
                }
                Text("Tangga level", style = MaterialTheme.typography.titleSmall)
            }
            Text("Total EXP yang dibutuhkan untuk tiap level.", style = MaterialTheme.typography.bodySmall)
        }
        val state = rememberLazyListState()
        LaunchedEffect(lv.lv) { state.scrollToItem((lv.lv - 2).coerceAtLeast(0)) }
        LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
            items(99, key = { it }) { idx ->
                val n = idx + 1
                val st = steps.last { n >= it.from }
                val cur = n == lv.lv; val past = n < lv.lv
                Column(
                    Modifier.width(112.dp).clip(RoundedCornerShape(14.dp)).background(if (cur) st.color.copy(alpha = .14f) else Nn.S1)
                        .border(if (cur) 2.dp else 1.dp, if (cur) st.color else Nn.Line, RoundedCornerShape(14.dp)).padding(12.dp).alpha(if (past) .55f else 1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text("Lv. $n", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = if (cur) st.color else Nn.Tx)
                    Text(st.name.uppercase(), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = st.color, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(st.color.copy(alpha = .16f)).padding(horizontal = 6.dp, vertical = 2.dp))
                    Text("${fmt(Level.total(n))} EXP", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
                    Text(if (n < 99) "+${fmt(Level.need(n))} ke Lv. ${n + 1}" else "500.000+", fontSize = 11.sp, color = Nn.Mu, maxLines = 1)
                }
            }
        }
        SectionLabel("TANGGA RANK")
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
            steps.forEachIndexed { i, st ->
                val cur = lv.lv in st.from..st.to
                val passed = lv.lv > st.to
                if (i > 0) WayDiv()
                FxWhenVisible { Row(
                    Modifier.fillMaxWidth().background(if (cur) st.color.copy(alpha = .12f) else Color.Transparent).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val fid = "rank:${i + 1}"
                    Box(Modifier.padding(frameMargin(fid, i, 44.dp)).size(52.dp).frameRing(fid, st.color, i).padding(4.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(Nn.S2), contentAlignment = Alignment.Center) {
                            Text((p?.name?.takeIf { it.isNotBlank() } ?: Account.displayName).take(1).uppercase().ifEmpty { "?" }, color = Nn.Gold, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            p?.avatar?.let { com.ninonime.app.ui.common.AvatarImage(it, Modifier.fillMaxWidth().height(44.dp)) }
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        RankPlate(st.name, i, animate = cur, height = 44.dp)
                        Text("Lv ${st.from}–${st.to} · mulai ${fmt(Level.total(st.from))} EXP", style = MaterialTheme.typography.bodySmall)
                    }
                    when {
                        cur -> Text("Sekarang", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = st.color)
                        passed -> Text("Terlewati", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Ok)
                        else -> Text("${fmt((Level.total(st.from) - (p?.exp ?: 0)).coerceAtLeast(0))} EXP lagi", fontSize = 11.sp, color = Nn.Mu)
                    }
                } }
            }
        }
    }
}
