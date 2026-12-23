package com.ninonime.desktop.ui.account

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.BannerRules
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.account.ProfileEdit
import com.ninonime.desktop.account.ProfileInfo
import com.ninonime.desktop.account.Profiles
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.images.VideoTool
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.SettingPage
import com.ninonime.desktop.platform.FilePick
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.SettingGroup
import com.ninonime.desktop.ui.common.SettingRow
import com.ninonime.desktop.ui.common.SettingsPage
import com.ninonime.desktop.ui.common.TextArea
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.common.ToggleRow
import com.ninonime.desktop.ui.music.MusicPage
import com.ninonime.desktop.ui.profile.ProfileSheet
import com.ninonime.desktop.ui.trim.TrimPage
import java.io.File
import kotlinx.coroutines.launch

/** Yang sedang diketik di halaman Profil; belum berlaku sebelum disimpan. */
internal data class ProfileDraft(val name: String, val username: String, val bio: String, val primary: String?, val accent: String?, val history: Boolean) {
    companion object { fun of(name: String?, username: String?, p: ProfileInfo?) = ProfileDraft(name.orEmpty(), username.orEmpty(), p?.bio.orEmpty(), p?.primary, p?.accent, p?.historyPublic ?: true) }

    /** Data akunnya berubah dari [old] ke [new]: yang sedang diketik dipertahankan, sisanya mengikuti. */
    fun follow(old: ProfileDraft, new: ProfileDraft) = ProfileDraft(
        if (name == old.name) new.name else name, if (username == old.username) new.username else username, if (bio == old.bio) new.bio else bio,
        if (primary == old.primary) new.primary else primary, if (accent == old.accent) new.accent else accent, if (history == old.history) new.history else history,
    )
}

/** Edit profil: isian di kiri, dan kartu profilnya di kanan ikut berubah selagi diketik. */
@Composable
internal fun ProfilePage() {
    val info = Profiles.me
    LaunchedEffect(Unit) { runCatching { Profiles.load() }.onFailure { Toasts.show("Profil belum bisa dimuat. Periksa koneksi internetmu.") } }
    val saved = ProfileDraft.of(Account.nnName, Account.username, info)
    var base by remember { mutableStateOf(saved) }
    var draft by remember { mutableStateOf(saved) }
    LaunchedEffect(saved) { draft = draft.follow(base, saved); base = saved }
    var busy by remember { mutableStateOf(false) }
    fun run(done: String, work: suspend () -> Unit) {
        if (busy) return
        busy = true
        Boot.scope.launch { runCatching { work() }.onSuccess { Toasts.show(done) }.onFailure { Toasts.show(it.message ?: "Belum tersimpan. Coba lagi.") }; busy = false }
    }
    // yang sedang diketik tetap tersimpan selama videonya dipangkas
    var video by remember { mutableStateOf<File?>(null) }
    val source = video
    if (source != null) { TrimPage(source, { video = null }) { cut -> video = null; run("Banner video dipasang") { try { Profiles.video(cut) } finally { cut.delete() } } }; return }
    var music by remember { mutableStateOf(false) }
    if (music) { MusicPage(info?.song, busy, ::run) { music = false }; return }
    ProfileContent(draft, base, info, busy, { draft = it }, ::run, { video = it }, { music = true }) {
        val d = draft; val old = base
        run("Profil disimpan") {
            if (d.name.trim() != old.name) ProfileEdit.displayName(d.name.trim())
            if (d.username != old.username) ProfileEdit.username(d.username)
            if (d.bio.trim() != old.bio) Profiles.bio(d.bio)
            if (d.primary != old.primary || d.accent != old.accent) Profiles.colors(d.primary, d.accent)
            if (d.history != old.history) Profiles.history(d.history)
        }
    }
}

@Composable
internal fun ProfileContent(d: ProfileDraft, saved: ProfileDraft, info: ProfileInfo?, busy: Boolean, onChange: (ProfileDraft) -> Unit, run: (String, suspend () -> Unit) -> Unit, onVideo: (File) -> Unit, onMusic: () -> Unit = {}, onSave: () -> Unit) {
    val m = LocalMetrics.current
    val side = m.content >= 940
    val shown = (info ?: ProfileInfo()).copy(bio = d.bio, primary = d.primary, accent = d.accent, historyPublic = d.history)
    val name = d.name.trim().ifEmpty { Account.profile?.name.orEmpty() }
    val changed = d.copy(name = d.name.trim(), bio = d.bio.trim()) != saved
    val valid = d.username == saved.username || Account.USER_RE.matches(d.username)
    Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
        Row(Modifier.widthIn(max = 1180.dp).fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                SettingsPage("Edit Profile", "Begini profilmu dilihat orang lain di chat, komentar, dan papan peringkat.", 700) {
                    if (!side) ProfileSheet(name, d.username, shown, Modifier.widthIn(max = 420.dp))
                    Photos(info, busy, run, onVideo)
                    Block {
                        Field("Nama tampilan", d.name, { onChange(d.copy(name = it.replace('\n', ' ').replace("@", "").take(24))) }, placeholder = Account.username ?: "Nama tampilan", hint = "2 sampai 24 karakter. Kosongkan untuk memakai nama Ninokuu atau username.")
                        Field("Username", d.username, { onChange(d.copy(username = Account.cleanUsername(it))) }, placeholder = "username", hint = if (valid) "Dipakai untuk masuk. Hanya bisa diganti sekali tiap 7 hari." else "3 sampai 20 karakter: huruf kecil, angka, titik, atau garis bawah, diawali huruf.", hintColor = if (valid) Nn.Mu else Nn.RedT)
                        TextArea("Tentang saya", d.bio, Profiles.BIO_MAX, "Ceritakan sedikit tentang kamu", info != null) { onChange(d.copy(bio = it)) }
                    }
                    MusicRow(info, onMusic)
                    Block {
                        ThemeBlock(d.primary, d.accent, shown.art, Person.me().avatar) { a, b -> onChange(d.copy(primary = a, accent = b)) }
                    }
                    SettingGroup { ToggleRow("clock", "Tampilkan riwayat tontonan", "Tontonan terakhirmu terlihat di profil.", d.history, info != null) { onChange(d.copy(history = it)) } }
                    if (changed) Box(Modifier.padding(top = 60.dp))
                }
            }
            if (side) Column(Modifier.width(410.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 60.dp, end = m.pad.dp, bottom = 40.dp), Arrangement.spacedBy(12.dp)) { ProfileSheet(name, d.username, shown) }
        }
        AnimatedVisibility(changed, Modifier.align(Alignment.BottomCenter).padding(16.dp), enter = slideInVertically(spring(dampingRatio = .62f, stiffness = 340f)) { it * 2 } + fadeIn(), exit = slideOutVertically { it * 2 } + fadeOut()) {
            SaveBar(valid && d.name.trim().length != 1, busy, { onChange(saved) }, onSave)
        }
    }
}

/** Lagu yang terpasang, dan pintu ke halaman memilihnya. */
@Composable
private fun MusicRow(info: ProfileInfo?, onOpen: () -> Unit) = SettingGroup {
    val s = info?.song
    SettingRow("note", "Musik Profil", if (s == null) "Belum ada lagu. Cari di iTunes atau upload lagumu sendiri." else listOf(s.title.ifBlank { "Lagu tanpa judul" }, s.artist).filter { it.isNotBlank() }.joinToString(" · "), onClick = {
        if (info == null) Toasts.show("Profil belum selesai dimuat.") else if (Account.username.isNullOrBlank()) Toasts.show("Buat username dulu, lalu simpan. Setelah itu lagunya bisa dipilih.") else onOpen()
    })
}

/** Foto, banner, dan dekorasi langsung berlaku begitu dipilih. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Photos(info: ProfileInfo?, busy: Boolean, run: (String, suspend () -> Unit) -> Unit, onVideo: (File) -> Unit) {
    val nav = LocalNavigator.current
    Block {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Foto dan banner", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Soft)
            Text("JPG, PNG, WebP, atau GIF. GIF foto paling besar 3 MB, GIF banner 15 MB. Banner juga bisa video MP4 sampai 30 MB, dipangkas paling lama 8 detik.", fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Mu)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LinkText(if (busy) "Menyimpan…" else "Ganti foto", icon = "user", enabled = !busy) { pick("Pilih foto profil")?.let { f -> run("Foto profil diganti") { ProfileEdit.photo(f) } } }
            LinkText("Ganti banner", icon = "image", enabled = !busy && info != null) { pick("Pilih banner")?.let { f -> run("Banner diganti") { Profiles.banner(f) } } }
            LinkText(if (info?.video.isNullOrEmpty()) "Banner video" else "Ganti video", icon = "play", enabled = !busy && info != null) { FilePick.open("Pilih video banner", "mp4")?.let { f -> videoTrouble(f)?.let(Toasts::show) ?: onVideo(f) } }
            LinkText("Bingkai dan efek", icon = "sparkle") { nav.go(Route.Settings(SettingPage.LOOKS)) }
            if (!Account.profile?.avatar.isNullOrBlank()) LinkText("Hapus foto", icon = "trash", enabled = !busy) { run("Foto profil dihapus") { ProfileEdit.removePhoto() } }
            if (!info?.art.isNullOrEmpty()) LinkText("Hapus banner", icon = "trash", enabled = !busy) { run("Banner dihapus") { Profiles.removeBanner() } }
        }
    }
}
private fun pick(title: String) = FilePick.open(title, "jpg", "jpeg", "png", "webp", "gif")

/** Alasan [f] tidak bisa dipangkas; null = bisa. */
private fun videoTrouble(f: File): String? = when {
    !VideoTool.ready -> "Pengolah video tidak ditemukan. Pasang ulang NinoNime."
    f.length() > BannerRules.SOURCE_MAX -> "Video terlalu besar (${"%.1f".format(f.length() / 1_000_000f)} MB). Maksimal ${BannerRules.SOURCE_MAX / 1_000_000} MB."
    else -> null
}

@Composable
private fun Block(content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(20.dp)).padding(18.dp), Arrangement.spacedBy(16.dp)) { content() }

/** Muncul dari bawah begitu ada yang diubah. */
@Composable
private fun SaveBar(ready: Boolean, busy: Boolean, onReset: () -> Unit, onSave: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(Modifier.widthIn(max = 620.dp).fillMaxWidth().background(Nn.S2, shape).border(1.dp, Nn.Line, shape).padding(start = 18.dp, end = 10.dp, top = 9.dp, bottom = 9.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(if (LocalMetrics.current.compact) "Belum disimpan" else "Ada perubahan yang belum disimpan", Modifier.weight(1f), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 2)
        LinkText("Reset", enabled = !busy, onClick = onReset)
        MainButton("Simpan", busy = busy, enabled = ready, onClick = onSave)
    }
}
