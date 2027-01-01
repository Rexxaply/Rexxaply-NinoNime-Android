package com.ninonime.desktop.ui.account

import com.ninonime.app.data.Bubbles
import com.ninonime.app.data.BubbleFeat
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.width
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Slider
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Chime
import com.ninonime.app.data.ChimeEvent
import com.ninonime.app.data.Chimes
import com.ninonime.app.data.Level
import com.ninonime.app.data.Style
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.player.SubStyle
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.komik.ReadMode
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.link.Link
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.PickMenu
import com.ninonime.desktop.ui.common.SettingGroup
import com.ninonime.desktop.ui.common.SettingRow
import com.ninonime.desktop.ui.common.SettingsPage
import com.ninonime.desktop.ui.common.SlideTabs
import com.ninonime.desktop.ui.common.ToggleRow
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Tampilan, pemutar, pembaca, dan gaya chat. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DisplayPage() = SettingsPage("Tampilan dan player", "Pilihan player, mode baca, dan chat sama di HP dan PC yang memakai akun ini.") {
    SettingGroup("Tampilan") {
        ToggleRow("sparkle", "Animasi dekorasi", "Bingkai, nameplate, efek profil, dan label rank bergerak. Matikan kalau PC terasa berat.", Looks.moving, onChange = Looks::chooseMoving)
        ToggleRow("bookmark", "Selalu di atas", "NinoNime selalu tampil di atas aplikasi lain.", WindowControl.pinned) { WindowControl.pinned = it }
        ToggleRow("full", "Fullscreen", "Sama dengan menekan F11.", WindowControl.full) { WindowControl.full = it }
    }
    SettingGroup("Suara") {
        SettingRow("bell", "Volume", if (Chimes.volume == 0) "Mati" else "${Chimes.volume}%") {
            Slider(Chimes.volume.toFloat(), { Chimes.slide(it.roundToInt()) }, Modifier.width(220.dp), valueRange = 0f..100f, onValueChangeFinished = { Chimes.settle() }, colors = SliderDefaults.colors(thumbColor = Nn.Gold, activeTrackColor = Nn.Gold, inactiveTrackColor = Nn.Line))
        }
        ChimeEvent.entries.forEach { e ->
            SettingRow("bell", e.label, if (e == ChimeEvent.entries.first()) "Diam selama video diputar." else "") {
                PickMenu("note", Chimes.of(e).id, Chime.entries.map { it.id to it.label }, end = true) { id -> Chimes.choose(e, Chime.entries.first { it.id == id }) }
            }
        }
    }
    SettingGroup("Player") {
        ToggleRow("play", "Lanjut otomatis", "Episode berikutnya diputar begitu yang ini selesai.", Player.autoNext, onChange = Player::chooseAuto)
        Subtitles()
        ToggleRow("tv", "Fullscreen saat menerima video dari HP", "Video yang dikirim HP langsung memenuhi layar.", Link.full, onChange = Link::chooseFull)
    }
    SettingGroup("Membaca komik") {
        Column(Modifier.padding(14.dp), Arrangement.spacedBy(12.dp)) {
            Text("Cara baca", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            SlideTabs(ReadMode.entries.map { it.label }, Reader.mode.ordinal, Modifier.fillMaxWidth()) { Reader.chooseMode(ReadMode.entries[it]) }
            SlideTabs(listOf("Kiri ke kanan", "Kanan ke kiri"), if (Reader.rtl) 1 else 0, Modifier.fillMaxWidth()) { Reader.chooseRtl(it == 1) }
        }
        ToggleRow("eye", "Sembunyikan bilah otomatis", "Bilah pembaca hilang sendiri setelah chapter terbuka.", Reader.autoHide, onChange = Reader::chooseAutoHide)
        SettingRow("book", "Lanjut otomatis ke chapter berikutnya", "Terbuka sendiri setelah sampai di akhir chapter.") { PickMenu("clock", "${Reader.autoNext}", listOf(0, 1, 2, 3, 5).map { "$it" to if (it == 0) "Mati" else "$it detik" }, end = true) { Reader.chooseAutoNext(it.toInt()) } }
    }
    LaunchedEffect(Unit) { Reader.loadPrefs(); Style.load(); Style.sync(); Bubbles.load(); runCatching { Wallet.refresh() } }
    ChatStyle()
}

/** Gaya subtitle; pilihannya sama dengan di HP. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Subtitles() = Column(Modifier.fillMaxWidth().padding(14.dp), Arrangement.spacedBy(10.dp)) {
    val s = Player.subs
    Text("Subtitle", fontSize = 15.sp, fontWeight = FontWeight.Bold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SubPick("Ukuran", s.size, SubStyle.SIZE_NAMES) { Player.chooseSubs(s.copy(size = it)) }
        SubPick("Warna", s.color, SubStyle.COLOR_NAMES) { Player.chooseSubs(s.copy(color = it)) }
        SubPick("Latar", s.background, SubStyle.BACKGROUND_NAMES) { Player.chooseSubs(s.copy(background = it)) }
        SubPick("Letak", s.position, SubStyle.POSITION_NAMES) { Player.chooseSubs(s.copy(position = it)) }
    }
}

@Composable
private fun SubPick(title: String, now: Int, names: List<String>, onPick: (Int) -> Unit) =
    PickMenu("text", "$now", names.mapIndexed { i, t -> "$i" to t }, label = "$title: ${names[now].lowercase()}") { onPick(it.toInt()) }

/** Bubble chat dipakai di aplikasi HP; pilihannya tersimpan di akun. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatStyle() = SettingGroup("Gaya bubble chat") {
    val tier = tierNow()
    Column(Modifier.padding(14.dp), Arrangement.spacedBy(14.dp)) {
        Text("Tampil di pesanmu di aplikasi HP. Gaya rank terbuka saat rank-mu naik, gaya lain terbuka kalau kamu punya bingkainya atau lewat pencapaian. Syaratnya ada di pengaturan chat.", fontSize = 13.5.sp, lineHeight = 20.sp, color = Nn.Mu)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StyleChip("Otomatis", Nn.Gold, Style.chat < 0, true) { Style.set("chat", -1) }
            Level.ladder.forEachIndexed { i, s -> StyleChip(s.name, s.color, Style.chat == i, i <= tier) { Style.set("chat", i) } }
            Wallet.shop.forEach { f -> val i = 7 + (f.id.removePrefix("sov_").toIntOrNull() ?: return@forEach); StyleChip(f.name, Nn.RedT, Style.chat == i, f.id in Wallet.owned) { Style.set("chat", i) } }
            BubbleFeat.entries.forEach { f -> StyleChip(f.title, Color(0xFF000000.toInt() or f.edge), Style.chat == f.index, Bubbles.isOpen(f)) { Style.set("chat", f.index) } }
        }
    }
}

@Composable
private fun StyleChip(text: String, dot: Color, on: Boolean, open: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(
        Modifier.height(38.dp).semantics { selected = on }.press(src, CircleShape, open, onClick = onClick).background(if (on) Nn.Red else if (src.hovered()) Nn.Line else Nn.S2).padding(horizontal = 14.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        if (open) Box(Modifier.size(9.dp).background(if (on) Color.White else dot, CircleShape)) else Ic("lock", "Terkunci", 13.dp, Nn.Mu)
        Text(text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else if (open) Nn.Soft else Nn.Mu, maxLines = 1)
    }
}
