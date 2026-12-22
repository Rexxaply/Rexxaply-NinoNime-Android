package com.ninonime.app.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.app.data.Level
import com.ninonime.app.ui.common.AvatarImage
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.theme.Nn

private val GOLD = Color(0xFFF2B33D)
private val SILVER = Color(0xFFC9D2E3)
private val BRONZE = Color(0xFFCD7F32)
private fun medal(rank: Int) = when (rank) { 1 -> GOLD; 2 -> SILVER; else -> BRONZE }
/** Ringkas untuk kartu Beranda (halaman Peringkat memakai [fmtExp] lengkap): di bawah 1 juta tetap utuh (285.000), mulai 1 juta per jutaan satu desimal (1,1jt, 12,3jt; 100jt+ tanpa desimal). Dipotong, bukan dibulatkan. */
internal fun fmtExpShort(v: Long): String {
    if (v < 1_000_000L) return fmtExp(v)
    val tenths = v / 100_000L                     // 1.150.000 → 11 → "1,1"
    return if (tenths >= 1000) "${tenths / 10}jt" else if (tenths % 10 == 0L) "${tenths / 10}jt" else "${tenths / 10},${tenths % 10}jt"
}

internal fun fmtExp(v: Long): String = java.text.NumberFormat.getIntegerInstance(java.util.Locale("id", "ID")).format(v)

/** Avatar + bingkai pengguna mana pun (bingkai & level dari data server), tanpa bergantung pada Wallet milik sendiri. */
@Composable
internal fun FrameAvatar(name: String, url: String, frame: String, exp: Long, role: String, size: Dp, modifier: Modifier = Modifier) {
    val lvi = remember(exp, role) { Level.of(exp, role) }
    val tier = Frames.tierOf(lvi.lv)
    // Kotak luar menyisakan ruang untuk sayap/api bingkai; kotak dalam PERSEGI TETAP (requiredSize) supaya sempitnya induk (mis. kolom podium)
    // tidak memencet salah satu sisinya → bingkai & foto tetap bulat dan sepusat, bukan lonjong.
    val box = size + 6.dp
    Box(modifier.size(box + frameMargin(frame, tier, size) * 2), contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(box).frameRing(frame, lvi.color, tier)) {
            Box(Modifier.requiredSize(size).align(Alignment.Center).clip(CircleShape).background(Nn.S2), contentAlignment = Alignment.Center) {
                Text(name.take(1).uppercase().ifEmpty { "?" }, color = Nn.Gold, fontSize = (size.value * .4f).sp, fontWeight = FontWeight.ExtraBold)
                if (url.isNotEmpty()) AvatarImage(url, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
internal fun ExpPill(exp: Long, modifier: Modifier = Modifier, small: Boolean = false, fitW: Dp? = null) {
    // jutaan diringkas (1,1jt); [fitW] = lebar kolom yang tersedia: huruf mengecil bertahap (min 8sp), lalu kata "EXP" dibuang, supaya angka tidak pernah terpotong
    val num = if (fitW != null) fmtExpShort(exp) else fmtExp(exp)      // ringkas hanya di kartu Beranda; halaman Peringkat selalu lengkap
    val padH = if (small) 7f else 10f
    var fs = if (small) 10f else 12f
    var label = "$num EXP"
    if (fitW != null) {
        val avail = fitW.value - 2 * padH
        fun w(l: String, f: Float) = l.length * f * 0.62f
        while (fs > 8f && w(label, fs) > avail) fs -= .5f
        if (w(label, fs) > avail) label = num
        while (fs > 7f && w(label, fs) > avail) fs -= .5f
    }
    Text(
        label, color = Nn.Gold, fontSize = fs.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
        modifier = modifier.clip(CircleShape).background(Nn.Gold.copy(alpha = .14f)).padding(horizontal = padH.dp, vertical = if (small) 2.dp else 3.dp),
    )
}

/** Mahkota emas gambar sendiri: lima ujung dengan permata di tiap ujung, dasar bergaris, gradasi emas. */
@Composable
internal fun CrownIcon(width: Dp, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier.size(width, width * 0.78f)) {
        val w = size.width; val h = size.height
        val body = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * .06f, h * .88f)
            lineTo(w * .02f, h * .30f)
            lineTo(w * .26f, h * .56f)
            lineTo(w * .38f, h * .10f)
            lineTo(w * .50f, h * .50f)
            lineTo(w * .62f, h * .10f)
            lineTo(w * .74f, h * .56f)
            lineTo(w * .98f, h * .30f)
            lineTo(w * .94f, h * .88f)
            close()
        }
        drawPath(body, Brush.verticalGradient(listOf(Color(0xFFFFE08A), Color(0xFFF2B33D), Color(0xFFB9791B))))
        drawPath(body, Color(0xFF7A4B0C), style = androidx.compose.ui.graphics.drawscope.Stroke(w * .03f))
        // dasar
        drawRoundRect(Color(0xFF8A560F), Offset(w * .06f, h * .80f), androidx.compose.ui.geometry.Size(w * .88f, h * .16f), androidx.compose.ui.geometry.CornerRadius(w * .04f))
        // permata di ujung
        for ((x, y, c) in listOf(Triple(.02f, .30f, Color(0xFFFF6B70)), Triple(.38f, .10f, Color(0xFF6FD0FF)), Triple(.62f, .10f, Color(0xFF6FD0FF)), Triple(.98f, .30f, Color(0xFFFF6B70)))) {
            drawCircle(c, w * .055f, Offset(w * x, h * y)); drawCircle(Color.White.copy(alpha = .6f), w * .02f, Offset(w * x - w * .015f, h * y - h * .02f))
        }
        drawCircle(Color(0xFF5DD39E), w * .06f, Offset(w * .5f, h * .66f))
    }
}

@Composable
internal fun RankBadge(rank: Int, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    // angka di tengah lingkaran: tanpa padding font bawaan supaya tidak turun
    Box(modifier.size(size).clip(CircleShape).background(medal(rank)).border(1.5.dp, Nn.S1, CircleShape), contentAlignment = Alignment.Center) {
        Text(
            "$rank", color = Color(0xFF0B1018), fontSize = (size.value * .55f).sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
            style = androidx.compose.ui.text.TextStyle(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both),
            ),
        )
    }
}

@Composable
private fun shimmerBrush(): Brush {
    val inf = rememberInfiniteTransition(label = "lbShimmer")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "lbT")
    val x = -400f + t * 1800f
    return Brush.linearGradient(listOf(Nn.S1, Nn.S2, Nn.S1), start = Offset(x, 0f), end = Offset(x + 400f, 160f))
}

/** Satu kolom podium: [e] bisa null (belum ada peserta). [big] = juara 1 (lebih tinggi, mahkota). */
@Composable
private fun PodiumSlot(e: LeaderEntry?, rank: Int, avatar: Dp, mini: Boolean, onOpen: (String) -> Unit, modifier: Modifier = Modifier, eq: com.ninonime.app.data.Equipped? = null, hold: Boolean = false, nameW: Dp = if (mini) 64.dp else 96.dp) {
    Column(
        modifier.then(if (e != null) Modifier.clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { onOpen(e.uid) } else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(if (mini) 18.dp else 28.dp), contentAlignment = Alignment.BottomCenter) { if (rank == 1) CrownIcon(if (mini) 22.dp else 34.dp) }
        Box(contentAlignment = Alignment.BottomCenter) {
            if (e != null) CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, eq?.frame, avatar, animated = true, hold = hold)
            else Box(Modifier.padding(4.dp).size(avatar + 6.dp).clip(CircleShape).background(Nn.S2))
            RankBadge(rank, Modifier.align(Alignment.BottomCenter), if (mini) 18.dp else 24.dp)
        }
        Spacer(Modifier.height(if (mini) 4.dp else 8.dp))
        Text(
            e?.name ?: "—", fontSize = if (mini) 11.sp else 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, modifier = Modifier.width(nameW),
        )
        Spacer(Modifier.height(3.dp))
        if (e != null) ExpPill(e.exp, small = mini, fitW = if (mini) nameW else null)
    }
}

/** Podium Top 3: #2 kiri, #1 tengah (lebih tinggi), #3 kanan. */
@Composable
private fun Podium(items: List<LeaderEntry>, mini: Boolean, onOpen: (String) -> Unit, modifier: Modifier = Modifier, eqs0: Map<String, com.ninonime.app.data.Equipped>? = null, slotW: Dp? = null) {
    // slotW (kartu tablet): lebar tiap kolom diukur dari kartu; kolom lebar → avatar sedikit lebih besar dan nama tidak terpotong
    val roomy = slotW != null && slotW >= 92.dp
    val a1 = if (mini) (if (roomy) 58.dp else 50.dp) else 84.dp; val a23 = if (mini) (if (roomy) 44.dp else 38.dp) else 64.dp
    val nameW = slotW ?: if (mini) 64.dp else 96.dp
    // kosmetik terpasang dimuat di sini juga (widget Beranda), supaya bingkainya sama dengan Big 3 di halaman Peringkat
    val uids = items.map { it.uid }
    val loaded by produceState(eqs0 ?: uids.mapNotNull { u -> com.ninonime.app.data.Cosmetics.peek(u)?.let { u to it } }.toMap().takeIf { it.size == uids.size }, uids, eqs0) {
        if (eqs0 == null) value = com.ninonime.app.data.Cosmetics.equippedMany(uids)
    }
    val eqs = loaded ?: emptyMap(); val ready = loaded != null
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(if (mini) 2.dp else 10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.Bottom) {
        PodiumSlot(items.getOrNull(1), 2, a23, mini, onOpen, Modifier.padding(bottom = if (mini) 0.dp else 8.dp), eq = items.getOrNull(1)?.uid?.let { eqs[it] }, hold = !ready, nameW = nameW)
        PodiumSlot(items.getOrNull(0), 1, a1, mini, onOpen, Modifier.padding(bottom = if (mini) 8.dp else 26.dp), eq = items.getOrNull(0)?.uid?.let { eqs[it] }, hold = !ready, nameW = nameW)
        PodiumSlot(items.getOrNull(2), 3, a23, mini, onOpen, Modifier.padding(bottom = if (mini) 0.dp else 8.dp), eq = items.getOrNull(2)?.uid?.let { eqs[it] }, hold = !ready, nameW = nameW)
    }
}

/** Widget Beranda. HP: satu kartu (Semua waktu). Tablet: tiga kartu berdampingan (Hari ini, Mingguan, Semua waktu). */
@Composable
fun TopLeaderSection() {
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    // HP dan tablet POTRET: satu panel (kartu biru ala Ninokuu, dengan ornamen & cahaya di juara 1). Tablet LANDSCAPE: tiga kartu berdampingan.
    val wide = cfg.screenWidthDp >= 600 && cfg.screenWidthDp > cfg.screenHeightDp
    if (!wide) { TopLeaderCard(glowFirst = true); return }
    val open = LocalOpenTab.current
    val periods = listOf(LeaderPeriod.Day to "Hari Ini", LeaderPeriod.Week to "Mingguan", LeaderPeriod.All to "Semua Waktu")
    for ((p, _) in periods) LaunchedEffect(p, Account.profile != null) { Leader.load(p, limit = 3) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((p, title) in periods) {
            val board = Leader.boards[p]
            val shape = RoundedCornerShape(22.dp)
            Column(
                Modifier.weight(1f).height(228.dp).clip(shape)
                    // ketuk di mana pun pada kartu = buka papan peringkat periode ini (tombol "Lihat semua" dan juara juga ke sana)
                    .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { Leader.openPeriod = p; open("leader") }
                    .background(Nn.S1).border(1.dp, Nn.Line, shape).padding(start = 14.dp, end = 12.dp, top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // tag di baris sendiri (satu baris, tidak pernah terpotong "LEADERBOAR/D"); judul periode + tombol berbagi baris di bawahnya
                Text("TOP LEADERBOARD ›", color = Nn.Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(
                        "Lihat semua", color = Color(0xFF0B1018), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                        modifier = Modifier.clip(CircleShape).background(Nn.Gold).clickable { Leader.openPeriod = p; open("leader") }.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.BottomCenter) {
                    val slotW = ((maxWidth - 4.dp) / 3).coerceIn(64.dp, 120.dp)
                    when {
                        board != null && board.items.isNotEmpty() -> Podium(board.items.take(3), mini = true, onOpen = { Leader.openPeriod = p; open("leader") }, modifier = Modifier.padding(bottom = 10.dp), slotW = slotW)
                        board != null || Leader.failed -> Text("Belum ada peringkat", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center))
                        else -> Box(Modifier.fillMaxSize().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(shimmerBrush()))
                    }
                }
            }
        }
    }
}

/** Widget Beranda (HP): tag periode + judul + "Lihat semua" di kiri, mini podium di kanan. Tinggi tetap supaya tidak bergeser saat data tiba. */
@Composable
private fun TopLeaderPhone() {
    val open = LocalOpenTab.current
    val period = LeaderPeriod.All
    LaunchedEffect(Account.profile != null) { Leader.load(period, limit = 3) }
    val board = Leader.boards[period]
    val shape = RoundedCornerShape(22.dp)
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
    Row(
        Modifier.fillMaxWidth().height(164.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(start = 16.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (wide) Arrangement.spacedBy(56.dp, Alignment.CenterHorizontally) else Arrangement.Start,
    ) {
        Column(if (wide) Modifier else Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                period.tag, color = Nn.Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(CircleShape).background(Nn.Gold.copy(alpha = .14f)).padding(horizontal = 9.dp, vertical = 3.dp),
            )
            Text("Top Leaderboard", style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text(
                "Lihat semua", color = Color(0xFF0B1018), fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(CircleShape).background(Nn.Gold).clickable { Leader.openPeriod = period; open("leader") }.padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
        Box(Modifier.width(220.dp).fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            when {
                board != null && board.items.isNotEmpty() -> Podium(board.items.take(3), mini = true, onOpen = { open("profile/$it") }, modifier = Modifier.padding(bottom = 10.dp))
                board != null || Leader.failed -> Text("Belum ada peringkat", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.align(Alignment.Center))
                else -> {
                    val sh = shimmerBrush()
                    Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                        for (h in listOf(76.dp, 96.dp, 70.dp)) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(h * .5f).clip(CircleShape).background(sh))
                            Box(Modifier.width(52.dp).height(9.dp).clip(RoundedCornerShape(5.dp)).background(sh))
                            Box(Modifier.width(44.dp).height(13.dp).clip(CircleShape).background(sh))
                        }
                    }
                }
            }
        }
    }
}

/** Halaman penuh "Level & Rank": ringkasan level sendiri, filter periode, podium Top 3, daftar #4 ke bawah. */
@Composable
fun LeaderScreen(onBack: () -> Unit) {
    val open = LocalOpenTab.current
    var period by remember { mutableStateOf(Leader.openPeriod) }
    LaunchedEffect(period) { Leader.load(period) }
    val board = Leader.boards[period]
    val p = Account.profile
    val lvi = Level.of(p?.exp ?: 0, p?.role.orEmpty())
    val prog = Level.progress(p?.exp ?: 0, p?.role.orEmpty())
    PageFrameFixed("Level & Rank", onBack) {
        // layar lebar (tablet / landscape): isi dibatasi 640 dp dan diletakkan di tengah supaya podium dan daftar tidak melebar berlebihan
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
        // ringkasan akun sendiri
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nn.S1).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    RankPill(lvi.rank, lvi.color, animate = true, lv = lvi.lv, height = 44.dp)
                    Text("Level ${lvi.lv} · ${fmtExp(p?.exp ?: 0)} EXP", fontSize = 13.sp, color = Nn.Soft)
                }
                val me = board?.me
                Text(
                    if (me != null) "#${me.rank}" else "—", color = Nn.Gold, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold,
                )
            }
            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Nn.S2)) {
                Box(Modifier.fillMaxWidth(if (prog == null) 1f else (prog.first.toFloat() / prog.second).coerceIn(.02f, 1f)).height(5.dp).clip(CircleShape).background(lvi.color))
            }
            Text(
                when {
                    p?.role == "developer" -> "Akun developer tidak ikut peringkat."
                    board?.me == null && board != null -> "Belum ada EXP di periode ini."
                    prog != null -> "${prog.second - prog.first} EXP lagi ke level berikutnya"
                    else -> "Level maksimum"
                }, fontSize = 12.sp, color = Nn.Mu,
            )
        }
        Spacer(Modifier.height(14.dp))
        // filter periode
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (pp in LeaderPeriod.entries) {
                val on = pp == period
                Text(
                    pp.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color(0xFF0B1018) else Nn.Soft, maxLines = 1, softWrap = false,
                    modifier = Modifier.clip(CircleShape).background(if (on) Nn.Gold else Nn.S1).border(1.dp, if (on) Nn.Gold else Nn.Line, CircleShape)
                        .clickable { period = pp }.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        when {
            board == null && !Leader.failed -> {
                val sh = shimmerBrush()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(20.dp)).background(sh))
                    repeat(5) { Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(16.dp)).background(sh)) }
                }
            }
            board == null || board.items.isEmpty() ->
                Text(if (board == null) "Peringkat belum bisa dimuat. Tarik ke halaman lain lalu buka lagi." else "Belum ada peringkat di periode ini.", color = Nn.Mu, fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), textAlign = TextAlign.Center)
            else -> {
                val eqsN by produceState<Map<String, com.ninonime.app.data.Equipped>?>(null, board!!.items.map { it.uid }) {
                    value = com.ninonime.app.data.Cosmetics.equippedMany(board!!.items.map { it.uid })
                }
                val eqs = eqsN ?: emptyMap()
                BigThree(board!!.items.take(3), period.label, onOpen = { open("profile/$it") }, modifier = Modifier.fillMaxWidth(), eqs = eqs, eqsReady = eqsN != null)
                Spacer(Modifier.height(14.dp))
                val rest = board!!.items.drop(3)
                if (rest.isNotEmpty()) Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nn.S1),
                ) {
                    Text("Peringkat 4 ke bawah", color = Nn.Soft, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp))
                    rest.forEachIndexed { i, e ->
                        if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 52.dp).height(1.dp).background(Nn.Line))
                        LeaderRow(e, eqs[e.uid]) { open("profile/${e.uid}") }
                    }
                }
            }
        }
            }
        }
    }
}

@Composable
private fun LeaderRow(e: LeaderEntry, eq: com.ninonime.app.data.Equipped?, onClick: () -> Unit) {
    val lvi = remember(e.total, e.role) { Level.of(e.total, e.role) }
    MemberRow("${e.rank}", e.name, e.verified, lvi, e.exp, eq?.nameplate, Modifier.clickable(onClick = onClick)) {
        CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, eq?.frame, 38.dp, animated = false)
    }
}

/**
 * Baris anggota gaya Discord: nameplate membentang penuh selebar baris (tepi ke tepi, tanpa sudut), isi baris di atasnya, ilustrasi utuh di kanan.
 * Susunan: [nomor] [avatar] nama + pil level berdampingan, EXP di bawahnya. Dipakai papan peringkat dan pratinjau Dekorasi supaya identik.
 * [rank] null = tanpa kolom nomor (pratinjau).
 */
@Composable
internal fun MemberRow(
    rank: String?, name: String, verified: Boolean, lvi: com.ninonime.app.data.LevelInfo, exp: Long,
    plate: com.ninonime.app.data.CosmeticItem?, modifier: Modifier = Modifier, avatar: @Composable () -> Unit,
) {
    val reserve = plate?.let { rememberNameplateInfo(it.staticUrl).reserve } ?: 0f
    Box(modifier.fillMaxWidth()) {
        if (plate != null) NameplateBg(plate, Modifier.matchParentSize(), animated = false, cover = true)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            // kolom teks berhenti sebelum ilustrasi, tapi tidak pernah lebih sempit dari 200 dp: ilustrasi besar boleh tertimpa sedikit,
            // yang tidak boleh adalah nama, pil level, dan EXP ikut terjepit sampai hilang
            val left = 14.dp + (if (rank != null) 38.dp else 0.dp) + 66.dp   // padding + nomor + slot avatar + jarak
            val colFull = (maxWidth - left - 14.dp).coerceAtLeast(0.dp)
            // rank bernama panjang (Hero of Legend, Dragon Emperor) pilnya lebih lebar dari sisa ruang di samping nama: pil pindah ke baris sendiri
            // dan kolom memakai lebar penuh (pil boleh menimpa ilustrasi, tidak boleh terpotong)
            val longRank = lvi.rank.length > 10
            val colAvail = if (plate != null && !longRank) (maxWidth * (1f - reserve * 1.15f) - left).coerceIn(minOf(200.dp, colFull), colFull) else colFull
            // pil diukur sebesar isinya walau melebihi sisa ruang, supaya teks rank dan levelnya tidak pernah terpotong
            val pill: @Composable () -> Unit = {
                RankPill(lvi.rank, lvi.color, modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true), own = false, lv = lvi.lv, height = 30.dp)
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (rank != null) Text(rank, color = if (plate != null) Nn.Soft else Nn.Mu, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(28.dp), maxLines = 1)
                // slot avatar berukuran tetap: bingkai berbeda-beda ukuran layoutnya (sayap/api), tanpa ini nama bergeser antar baris
                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.wrapContentSize(Alignment.Center, unbounded = true)) { avatar() }
                }
                // nama + pil level berdampingan, EXP di bawahnya; kolom berhenti sebelum ilustrasi sehingga sisi kanan nameplate kosong
                Column(Modifier.weight(1f).padding(end = colFull - colAvail), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(name, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (verified) VerifiedBadge(14.dp)
                        if (!longRank) pill()
                    }
                    if (longRank) pill()
                    ExpPill(exp)
                }
            }
        }
    }
}
