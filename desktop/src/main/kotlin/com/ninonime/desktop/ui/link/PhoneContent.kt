package com.ninonime.desktop.ui.link

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.link.Link
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.SettingGroup
import com.ninonime.desktop.ui.common.SettingRow
import com.ninonime.desktop.ui.common.SettingsPage
import com.ninonime.desktop.ui.common.ToggleRow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Hubungkan HP: HP yang sudah tersambung, kode untuk yang belum, dan cara aplikasinya menunggu di latar. */
@Composable
fun PhoneContent(v: PhoneView, on: PhoneEvents) = SettingsPage("Hubungkan HP", "Pindahkan tontonan antara HP dan PC ini dengan satu tombol, atau kendalikan PC dari HP. Keduanya harus di WiFi yang sama.") {
    ToggleRow("tv", "Terima HP di WiFi ini", status(v), v.state !is Link.State.Off, onChange = on::enable)
    if (v.state is Link.State.On) {
        if (v.phones.isNotEmpty()) LinkedCard(v, on)
        if (v.phones.isEmpty() || v.adding) CodeCard(v)
        SettingGroup("HP yang terhubung") {
            if (v.phones.isEmpty()) SettingRow("user", "Belum ada", "HP yang masuk dengan akunmu tersambung sendiri. Selain itu, pakai kode di atas.")
            v.phones.forEach { p ->
                SettingRow("check", p.name, if (p.account.isNotEmpty()) "Tersambung otomatis lewat akun NinoNime" else "Dipasangkan " + SimpleDateFormat("d MMMM yyyy", Locale("id")).format(Date(p.since)), tint = if (v.active) Nn.Ok else Nn.Gold) { LinkText("Lepaskan") { on.forget(p) } }
            }
        }
    }
    SettingGroup("Di latar belakang") {
        ToggleRow("clock", "Tetap berjalan saat jendela ditutup", "NinoNime tinggal di dekat jam, dan HP masih bisa memutar video di sini.", v.quiet, onChange = on::quiet)
        ToggleRow("refresh", "Nyala bersama Windows", if (v.canStartup) "Langsung siap di dekat jam, tanpa membuka jendela." else "Tersedia di versi yang dipasang lewat pemasang.", v.startup, v.canStartup, on::startup)
        ToggleRow("eye", "Fullscreen saat menerima video", "Video dari HP langsung memenuhi layar.", v.full, onChange = on::full)
    }
}

private fun status(v: PhoneView) = when (val s = v.state) { Link.State.Off -> "Sedang dimatikan"; is Link.State.Broken -> s.why; Link.State.On -> if (v.active) "HP sedang mengendalikan ${v.name}" else "Siap dengan nama ${v.name}" }

/** Sudah ada HP yang tersambung: statusnya di depan, kode untuk HP lain hanya bila diminta. */
@Composable
private fun LinkedCard(v: PhoneView, on: PhoneEvents) = Column(
    Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF16302A), Nn.S1)), RoundedCornerShape(24.dp)).padding(horizontal = 24.dp, vertical = 22.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.size(10.dp).background(Nn.Ok, CircleShape)) {}
        Text("Tersambung", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx)
    }
    val auto = v.phones.any { it.account.isNotEmpty() }
    Text(
        if (auto) "HP yang masuk dengan akun ${v.who.ifBlank { "yang sama" }} langsung mengenali ${v.name} di WiFi yang sama, tanpa kode." else "${v.phones.size} HP bisa memutar dan mengendalikan video di ${v.name}.",
        fontSize = 14.5.sp, lineHeight = 22.sp, color = Nn.Soft, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
    Text(if (v.active) "HP sedang mengendalikan PC ini" else if (v.seenAt > 0) "Terakhir dipakai dari HP " + SimpleDateFormat("d MMMM, HH.mm", Locale("id")).format(Date(v.seenAt)) else "Belum pernah dipakai dari HP", fontSize = 13.sp, color = if (v.active) Nn.Ok else Nn.Mu)
    LinkText(if (v.adding) "Tutup kode" else "Sambungkan HP lain dengan kode") { on.add(!v.adding) }
}

/** Kode enam angka besar; merah saat hampir berganti. */
@Composable
private fun CodeCard(v: PhoneView) {
    val m = LocalMetrics.current
    Column(
        Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF241A2B), Nn.S1)), RoundedCornerShape(24.dp)).padding(horizontal = 24.dp, vertical = 24.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally,
    ) {
        val hurry = v.leftSec in 1..20
        Row(horizontalArrangement = Arrangement.spacedBy(if (m.compact) 5.dp else 9.dp), verticalAlignment = Alignment.CenterVertically) {
            v.code.padEnd(6, ' ').forEachIndexed { i, c ->
                if (i == 3) Row(Modifier.size(if (m.compact) 4.dp else 14.dp)) {}
                Text("$c", Modifier.background(Nn.Bg.copy(alpha = .6f), RoundedCornerShape(14.dp)).padding(horizontal = if (m.compact) 9.dp else 17.dp, vertical = if (m.compact) 7.dp else 11.dp), fontSize = (if (m.compact) 27 else 40).sp, fontWeight = FontWeight.Bold, color = if (hurry) Nn.RedT else Nn.Gold)
            }
        }
        Text("Di HP, buka video lalu ketuk Putar di PC, pilih ${v.name}, dan masukkan kode ini.", fontSize = 14.5.sp, lineHeight = 22.sp, color = Nn.Soft, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.size(7.dp).background(if (hurry) Nn.RedT else Nn.Ok, CircleShape)) {}
            Text("Berganti dalam %d:%02d".format(v.leftSec / 60, v.leftSec % 60), fontSize = 13.sp, color = Nn.Mu)
        }
    }
}
