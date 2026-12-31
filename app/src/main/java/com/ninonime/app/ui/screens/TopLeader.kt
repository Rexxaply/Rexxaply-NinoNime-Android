package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.ninonime.app.data.Level
import com.ninonime.app.ui.common.AvatarImage
import com.ninonime.app.ui.screens.leader.LevelText
import com.ninonime.app.ui.screens.leader.MeTag
import com.ninonime.app.ui.screens.leader.onPlate
import com.ninonime.app.ui.screens.leader.PLATE_ASPECT
import com.ninonime.app.ui.screens.leader.RankChip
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

/**
 * Baris anggota gaya Discord: nameplate membentang selebar baris (sudut membulat) dengan ilustrasi di kanan, isi baris di kiri.
 * Susunan: [nomor] [avatar] nama dengan label rank di bawahnya, lalu EXP dan level di kanan. Dipakai papan peringkat dan pratinjau Dekorasi supaya identik.
 * [rank] null = tanpa kolom nomor (pratinjau). [exp] null = tanpa EXP, hanya level. [mine] = baris milik sendiri (garis emas + tanda "Kamu");
 * [tile] = nomornya di kotak emas (baris yang menempel di bawah), jadi tanda "Kamu" tidak perlu lagi.
 */
@Composable
internal fun MemberRow(
    rank: String?, name: String, verified: Boolean, lvi: com.ninonime.app.data.LevelInfo, exp: Long?,
    plate: com.ninonime.app.data.CosmeticItem?, modifier: Modifier = Modifier, mine: Boolean = false, tile: Boolean = false, avatar: @Composable () -> Unit,
) {
    val reserve = plate?.let { rememberNameplateInfo(it.staticUrl).reserve } ?: 0f
    val shape = RoundedCornerShape(18.dp)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // hanya latarnya yang dipotong sudut membulat; sayap dan api bingkai boleh keluar sedikit dari baris
        Box(Modifier.matchParentSize().clip(shape).background(Nn.S1)) { if (plate != null) NameplateBg(plate, Modifier.matchParentSize(), animated = false, cover = true) }
        Box(Modifier.matchParentSize().border(if (mine) 2.dp else 1.dp, if (mine) Nn.Gold else if (plate != null) Color.White.copy(alpha = .09f) else Nn.Line, shape))
        // gambar nameplate setinggi baris, ilustrasinya mengisi [reserve] dari lebar gambar di sisi kanan: nama dipotong sebelum ilustrasi, tapi tidak pernah lebih sempit dari 130 dp
        val left = 14.dp + (if (rank == null) 0.dp else if (tile) 52.dp else 38.dp) + 68.dp
        val free = (maxWidth - left - 14.dp).coerceAtLeast(0.dp)
        val nameMax = if (plate != null) (maxWidth - ROW_H * PLATE_ASPECT * reserve - left).coerceIn(minOf(130.dp, free), free) else free
        Row(
            Modifier.fillMaxWidth().height(ROW_H).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (rank != null && tile) Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Nn.Gold), Alignment.Center) {
                Text(rank, color = Color(0xFF1A1200), fontSize = (com.ninonime.app.data.LeaderRules.rankSize(rank.drop(1)) + 1f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
            } else if (rank != null) Text(rank, color = Nn.Soft, fontSize = com.ninonime.app.data.LeaderRules.rankSize(rank).sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.width(28.dp), maxLines = 1, softWrap = false)
            // slot avatar berukuran tetap: bingkai berbeda-beda ukuran layoutnya (sayap/api), tanpa ini nama bergeser antar baris
            Box(Modifier.size(if (tile) 50.dp else 58.dp, 58.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.wrapContentSize(Alignment.Center, unbounded = true)) { avatar() }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(Modifier.widthIn(max = nameMax), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(name, color = Nn.Tx, fontSize = 14.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = onPlate(), modifier = Modifier.weight(1f, fill = false))
                    if (verified) VerifiedBadge(14.dp)
                    if (mine && !tile) MeTag()
                }
                RankChip(lvi, emblem = true)
            }
            // di atas gambar nameplate angkanya diberi alas gelap kecil; nameplate-nya sendiri tidak digelapkan
            Column(
                if (plate != null) Modifier.clip(RoundedCornerShape(11.dp)).background(Color(0x8C06080E)).padding(horizontal = 8.dp, vertical = 5.dp) else Modifier,
                horizontalAlignment = Alignment.End,
            ) {
                if (exp != null) Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(fmtExp(exp), color = if (mine) Nn.Gold else Nn.Tx, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                    // angka jutaan butuh tempatnya; satuannya sudah tertulis di kepala daftar
                    if (exp < 1_000_000) Text("EXP", color = Nn.Soft, fontSize = 10.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                LevelText(lvi, 12f)
            }
        }
    }
}

private val ROW_H = 66.dp
