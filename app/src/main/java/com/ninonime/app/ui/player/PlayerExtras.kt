package com.ninonime.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.screens.MorphChips
import com.ninonime.app.ui.theme.Nn

private enum class Page { ROOT, SLEEP, SUBTITLE, REPORT }

/** Lencana sisa waktu timer tidur di bilah atas pemutar; ketuk = buka pengaturan. */
@Composable
internal fun SleepBadge(onClick: () -> Unit) {
    val left = PlayerHost.sleepLeftMs
    val text = if (left > 0) SleepLogic.label(left) else if (PlayerHost.sleepAtEnd && !PlayerHost.isEmbed) "Akhir ep" else return
    Text(
        text, color = Nn.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
        style = TextStyle(fontFeatureSettings = "tnum"),
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xB3000000)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** Lembar "Pengaturan pemutar": timer tidur, tampilan subtitle, hemat data, lapor rusak. */
@Composable
internal fun PlayerSettingsSheet(reportFirst: Boolean, onDismiss: () -> Unit) = NnSheet(onDismiss) {
    var page by remember { mutableStateOf(if (reportFirst && PlayerHost.canReport) Page.REPORT else Page.ROOT) }
    // bisa digulir: di layar penuh (landscape) tinggi lembar terbatas
    Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
        when (page) {
            Page.ROOT -> RootPage { page = it }
            Page.SLEEP -> SleepPage(onDismiss) { page = Page.ROOT }
            Page.SUBTITLE -> SubtitlePage { page = Page.ROOT }
            Page.REPORT -> ReportPage(onDismiss) { page = Page.ROOT }
        }
    }
}

@Composable
private fun RootPage(go: (Page) -> Unit) {
    SheetTitle("Pengaturan pemutar", "Tersimpan di perangkat ini")
    val left = PlayerHost.sleepLeftMs
    Option("Timer tidur", if (left > 0) "Berhenti dalam ${SleepLogic.label(left)}" else if (PlayerHost.sleepAtEnd) (if (PlayerHost.isEmbed) "Akhir episode tidak berlaku di server WEB" else "Berhenti di akhir episode") else "Mati", false) { go(Page.SLEEP) }
    val s = PlayerHost.subStyle
    Option("Tampilan subtitle", "${SubStyle.SIZE_NAMES[s.size]} · ${SubStyle.COLOR_NAMES[s.color]} · ${SubStyle.POSITION_NAMES[s.position]}", false) { go(Page.SUBTITLE) }
    if (!PlayerHost.isLocal) Option(
        "Hemat data",
        "Data seluler dibatasi ${DataSaver.CAP_HEIGHT}p. WiFi dan pilihan resolusi manual tidak dibatasi; server WEB tidak bisa dibatasi.",
        PlayerHost.dataSaver, if (PlayerHost.dataSaver) "Aktif" else "Mati",
    ) { PlayerHost.chooseDataSaver(!PlayerHost.dataSaver) }
    if (PlayerHost.canReport) Option("Lapor rusak", "Beri tahu developer kalau episode ini bermasalah", false) { go(Page.REPORT) }
}

@Composable
private fun Back(onBack: () -> Unit) = Text(
    "Kembali", color = Nn.RedT, fontSize = 13.sp, fontWeight = FontWeight.Bold,
    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack).padding(vertical = 6.dp),
)

@Composable
private fun SleepPage(onDismiss: () -> Unit, onBack: () -> Unit) {
    Back(onBack)
    val left = PlayerHost.sleepLeftMs
    SheetTitle("Timer tidur", if (left > 0) "Sisa ${SleepLogic.label(left)}" else "Pemutaran dijeda saat waktunya habis")
    val off = left <= 0 && !PlayerHost.sleepAtEnd
    Option("Mati", null, off) { PlayerHost.clearSleep(); onDismiss() }
    SleepLogic.MINUTES.forEach { m -> Option("$m menit", null, false) { PlayerHost.setSleepMinutes(m); onDismiss() } }
    // halaman web tidak memberi tahu kapan videonya selesai
    if (!PlayerHost.isEmbed) Option("Akhir episode ini", "Episode berikutnya tidak diputar otomatis", PlayerHost.sleepAtEnd) { PlayerHost.setSleepEndOfEpisode(); onDismiss() }
    else Text((if (PlayerHost.sleepAtEnd) "Timer akhir episode tidak berlaku di server WEB, pilih menit. " else "") + "Di server WEB, saat waktu habis pemutar ditutup.", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun SubtitlePage(onBack: () -> Unit) {
    Back(onBack)
    SheetTitle("Tampilan subtitle", "Teks yang sudah menyatu dengan video tidak bisa diubah")
    val s = PlayerHost.subStyle
    Preview(s)
    Choice("Ukuran", SubStyle.SIZE_NAMES, s.size) { PlayerHost.chooseSubStyle(s.copy(size = it)) }
    Choice("Warna", SubStyle.COLOR_NAMES, s.color) { PlayerHost.chooseSubStyle(s.copy(color = it)) }
    Choice("Latar", SubStyle.BACKGROUND_NAMES, s.background) { PlayerHost.chooseSubStyle(s.copy(background = it)) }
    Choice("Posisi", SubStyle.POSITION_NAMES, s.position) { PlayerHost.chooseSubStyle(s.copy(position = it)) }
}

@Composable
private fun Preview(s: SubStyle) {
    Box(
        Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF8FA6C4), Color(0xFF1C2533)))).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val text = "Contoh teks subtitle"
        val style = TextStyle(fontSize = (13f * s.scale).sp, fontWeight = FontWeight.Bold)
        Box(Modifier.padding(bottom = (120f * s.bottomFraction).dp).background(Color(s.backgroundArgb)).padding(horizontal = 4.dp)) {
            Text(text, style = style.copy(color = Color.Black, drawStyle = Stroke(width = 6f)))      // garis tepi
            Text(text, style = style.copy(color = Color(s.textArgb)))
        }
    }
}

@Composable
private fun Choice(title: String, names: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Text(title, color = Nn.Mu, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        MorphChips(names.mapIndexed { i, n -> "$i" to n }, "$selected") { onSelect(it.toInt()) }
    }
}

@Composable
private fun ReportPage(onDismiss: () -> Unit, onBack: () -> Unit) {
    Back(onBack)
    SheetTitle("Lapor rusak", "Judul, episode, dan server yang sedang dipakai ikut terkirim")
    ReportLogic.REASONS.forEach { (code, label) -> Option(label, null, false) { PlayerHost.report(code); onDismiss() } }
}
