package com.ninonime.desktop.ui.account

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Level
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.account.ProfileColors
import com.ninonime.desktop.account.ProfileInfo
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.rememberImage
import java.time.LocalDate

private const val BANNER = 136
private const val FACE = 92f

/** Kartu profil seperti yang dilihat orang lain: banner, foto yang menimpanya, lalu kotak keterangan. Isinya mengikuti yang sedang diketik. */
@Composable
internal fun ProfileSheet(name: String, username: String, p: ProfileInfo, modifier: Modifier = Modifier) {
    val me = Account.profile
    val lv = Level.of(me?.exp ?: 0, me?.role.orEmpty())
    val c = ProfileColors.of(p.primary, p.accent)
    val shape = RoundedCornerShape(26.dp)
    val face = c?.top ?: Nn.S1
    Box(modifier.fillMaxWidth().clip(shape).then(if (c != null) Modifier.background(c.brush) else Modifier.background(Nn.S1)).border(2.dp, Brush.verticalGradient(listOf(c?.accent ?: Nn.Line, (c?.accent ?: Nn.Line).copy(alpha = .35f))), shape)) {
        Column {
            Box(Modifier.fillMaxWidth().height((BANNER + 56).dp)) {
                ProfileBanner(p.banner, Modifier.fillMaxWidth().height(BANNER.dp))
                // tempat foto dilubangi dari bannernya dengan warna kartu
                Box(Modifier.align(Alignment.BottomStart).padding(start = 18.dp).size((FACE + 14).dp).background(face, CircleShape))
                Avatar(FACE, Modifier.align(Alignment.BottomStart).offset((18 + 7 - FACE * .25f).dp, (FACE * .25f - 7).dp))
                if (me != null) RankLabel(lv, 40f, Modifier.align(Alignment.BottomEnd).padding(end = 14.dp))
            }
            Column(Modifier.padding(14.dp).padding(top = 8.dp).fillMaxWidth().background(Nn.Bg.copy(alpha = .58f), RoundedCornerShape(18.dp)).padding(16.dp), Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name.ifBlank { username.ifBlank { "Tanpa nama" } }, Modifier.weight(1f, fill = false), fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (p.verified) Box(Modifier.size(19.dp).background(Color(0xFF0A84FF), CircleShape), Alignment.Center) { Ic("check", "Terverifikasi", 12.dp, Color.White) }
                        when (me?.role) { "developer" -> RoleTag("DEV", Nn.Gold); "moderator" -> RoleTag("MOD", Color(0xFF6FC3F2)) }
                    }
                    if (username.isNotBlank()) Text("@$username", fontSize = 14.sp, color = Nn.Soft, maxLines = 1)
                }
                if (p.bio.isNotBlank()) Part("Tentang saya") { Text(p.bio.trim(), fontSize = 14.sp, lineHeight = 21.sp) }
                Box(Modifier.fillMaxWidth().height(66.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .06f))) {
                    Looks.equipped.nameplate?.let { Plate(it, Modifier.matchParentSize()) }
                    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Number("${lv.lv}", "Level"); Number(number(me?.exp ?: 0), "EXP"); Number("${p.streak ?: Exp.daily?.streak ?: 0}", "Streak")
                    }
                }
                since(p.joined)?.let { Part("Gabung sejak") { Text(it, fontSize = 14.sp) } }
                p.last?.takeIf { p.historyPublic }?.let { w ->
                    Part("Terakhir ditonton") {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Cover(w.cover, null, 42f, Modifier.size(42.dp, 60.dp).clip(RoundedCornerShape(9.dp)))
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(w.title, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (w.episode in 1..9_999) Text("Episode ${w.episode}", fontSize = 12.5.sp, color = Nn.Mu)
                            }
                        }
                    }
                }
            }
        }
        Looks.equipped.effect?.let { Effect(it, Modifier.matchParentSize()) }
    }
}

/** Banner memenuhi tempatnya; tanpa gambar memakai warna NinoNime. */
@Composable
internal fun ProfileBanner(url: String, modifier: Modifier) = Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF6B1B22), Color(0xFF2A1B3A), Color(0xFF1B2438))))) {
    if (url.isNotEmpty()) { val img by rememberImage(url, 640f); img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High) } }
}

@Composable
private fun Part(title: String, body: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(title, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Nn.Soft); body() }

@Composable
private fun Number(value: String, label: String) = Column { Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1); Text(label, fontSize = 12.sp, color = Nn.Soft) }

private val MONTHS = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
internal fun since(iso: String): String? = runCatching { LocalDate.parse(iso.take(10)) }.getOrNull()?.let { "${it.dayOfMonth} ${MONTHS[it.monthValue - 1]} ${it.year}" }
