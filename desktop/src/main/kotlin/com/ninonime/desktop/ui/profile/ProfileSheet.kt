package com.ninonime.desktop.ui.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.Exp
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.account.ProfileInfo
import com.ninonime.desktop.images.edged
import com.ninonime.desktop.images.rememberClip
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.account.EFFECT_TALL
import com.ninonime.desktop.ui.account.Effect
import com.ninonime.desktop.ui.account.Face
import com.ninonime.desktop.ui.account.Plate
import com.ninonime.desktop.ui.account.RankLabel
import com.ninonime.desktop.ui.account.number
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.MovingCover
import com.ninonime.desktop.ui.music.SongCard
import java.time.LocalDate

private const val BANNER = 150
private const val FACE = 92f
private const val RING = 106
/** Banner turun sampai di antara foto dan nama. */
private const val DROP = 8

/** Kartu profil yang berdiri sendiri, dipakai di Edit profil: isinya mengikuti yang sedang diketik. */
@Composable
internal fun ProfileSheet(name: String, username: String, p: ProfileInfo, modifier: Modifier = Modifier) {
    val who = Person.me().copy(name = name, username = username)
    val k = rememberSkin(p.primary, p.accent, p.art, who.avatar)
    val shape = RoundedCornerShape(26.dp)
    CompositionLocalProvider(LocalSkin provides k) {
        // efeknya setinggi kartu ponsel (450 × 880): kartunya ikut setinggi itu supaya tidak terpotong
        BoxWithConstraints(modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().heightIn(min = if (who.worn.effect != null) maxWidth * EFFECT_TALL else 0.dp).clip(shape).background(k.page).border(1.dp, k.line, shape)) {
                ProfileFront(who, p); WornEffect(who, Modifier.matchParentSize())
            }
        }
    }
}

/** Efek profil (dengan pembukanya). Dipasang di kartunya, bukan di [ProfileFront]: isinya lebih pendek dari efeknya, jadi bagian bawahnya terpotong. */
@Composable
internal fun WornEffect(who: Person, modifier: Modifier) { who.worn.effect?.let { Effect(it, modifier) } }

/** Isi kartu: banner yang memudar di balik foto, nama dengan rank di sebelahnya, bio, statistik, musik, lalu keterangan.
 * [last] = kartu yang berdiri sendiri (Edit Profile): ada tontonan terakhir, dan lagunya tidak berbunyi sendiri. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileFront(who: Person, p: ProfileInfo, last: Boolean = true) {
    val k = LocalSkin.current; val lv = who.level
    Box(Modifier.fillMaxWidth()) {
        Column {
            Box(Modifier.fillMaxWidth().height((BANNER + RING / 2 + DROP).dp)) {
                ProfileBanner(p, Modifier.fillMaxSize().softEnd())
                Box(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = DROP.dp).size(RING.dp), Alignment.Center) { Face(who, FACE, Modifier.requiredSize((FACE * 1.5f).dp)) }
            }
            Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 22.dp), Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        // nama panjang: ranknya turun ke baris berikutnya
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.height(38.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                                Text(who.name.ifBlank { who.username.ifBlank { "Tanpa nama" } }, Modifier.weight(1f, fill = false), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = k.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (p.verified) Box(Modifier.size(19.dp).background(Color(0xFF0A84FF), CircleShape), Alignment.Center) { Ic("check", "Terverifikasi", 12.dp, Color.White) }
                            }
                            Box(Modifier.height(38.dp), Alignment.CenterStart) { RankLabel(lv, 34f) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (who.username.isNotBlank()) Text("@${who.username}", Modifier.weight(1f, fill = false), fontSize = 14.sp, color = k.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            when (who.role) { "developer" -> Badge("DEV"); "moderator" -> Badge("MOD") }
                        }
                    }
                    if (p.bio.isNotBlank()) Text(p.bio.trim(), fontSize = 14.sp, lineHeight = 21.sp, color = k.text)
                }
                if (last) p.last?.takeIf { p.historyPublic }?.let { w -> RowPanel { CoverLine(w.cover, w.title, listOf("Terakhir ditonton", if (w.episode in 1..9_999) "Episode ${w.episode}" else "").filter { it.isNotEmpty() }) } }
                Stats(lv.lv, who.exp, p.streak ?: if (who.mine) Exp.daily?.streak ?: 0 else 0, who.worn.nameplate)
                p.song?.let { SongCard(it, auto = !last) }
                since(p.joined)?.let { Entry("Gabung sejak") { Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { Ic("cal", size = 16.dp, tint = k.soft); Text(it, fontSize = 14.sp, color = k.text) } } }
            }
        }
    }
}

/** Tepi bawah memudar bertahap sampai habis, jadi menyatu dengan warna kartu di belakangnya tanpa garis. */
private fun Modifier.softEnd() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(Brush.verticalGradient(.40f to Color.Black, .56f to Color.Black.copy(alpha = .86f), .70f to Color.Black.copy(alpha = .55f), .84f to Color.Black.copy(alpha = .20f), .94f to Color.Black.copy(alpha = .05f), 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

@Composable
private fun Badge(text: String) =
    Text(text, Modifier.background(LocalSkin.current.panel, RoundedCornerShape(9.dp)).padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LocalSkin.current.tint)

/** Level, EXP, dan streak. Nameplate berlatar gelap, jadi tulisannya terang di sana walau kartunya terang. */
@Composable
private fun Stats(level: Int, exp: Long, streak: Int, plate: CosmeticItem?) {
    val k = LocalSkin.current
    val big = if (plate != null) Nn.Tx else k.text; val small = if (plate != null) Nn.Soft else k.soft
    Box(Modifier.fillMaxWidth().height(68.dp).clip(PanelShape).background(if (plate != null) Nn.S1 else k.panel)) {
        plate?.let { Plate(it, Modifier.matchParentSize()) }
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            for ((v, t) in listOf("$level" to "Level", number(exp) to "EXP", "$streak" to "Streak")) Column { Text(v, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = big, maxLines = 1); Text(t, fontSize = 12.sp, color = small) }
        }
    }
}

/** Banner memenuhi tempatnya: video, GIF, atau gambar; tanpa ketiganya memakai warna NinoNime. Berhenti bergerak bila animasi dekorasi dimatikan. */
@Composable
internal fun ProfileBanner(p: ProfileInfo?, modifier: Modifier) = Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF6B1B22), Color(0xFF2A1B3A), Color(0xFF1B2438))))) {
    val art = p?.art.orEmpty()
    if (art.isNotEmpty()) MovingCover(art, 640f, Looks.moving, Modifier.fillMaxSize())
    val clip by rememberClip(p?.video.orEmpty(), Looks.moving)
    clip?.let { Image(edged(it, FilterQuality.Medium), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}

private val MONTHS = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
internal fun since(iso: String): String? = runCatching { LocalDate.parse(iso.take(10)) }.getOrNull()?.let { "${it.dayOfMonth} ${MONTHS[it.monthValue - 1]} ${it.year}" }
