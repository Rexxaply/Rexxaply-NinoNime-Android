package com.ninonime.desktop.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.ItunesTrack
import com.ninonime.app.data.MusicSearch
import com.ninonime.app.data.ProfileSong
import com.ninonime.desktop.account.Songs
import com.ninonime.desktop.music.SongFiles
import com.ninonime.desktop.music.SongPlayer
import com.ninonime.desktop.music.rememberSongPlayer
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.SettingsPage
import com.ninonime.desktop.ui.common.SlideTabs
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Hasil pencarian yang sedang tampil. [note] = keterangan bila kosong atau gagal. */
internal class Found(val tracks: List<ItunesTrack> = emptyList(), val note: String = "", val loading: Boolean = false)

/** Memilih Musik Profil: cari di iTunes, atau unggah lagu sendiri. Dibuka dari Edit Profile. */
@Composable
internal fun MusicPage(song: ProfileSong?, busy: Boolean, run: (String, suspend () -> Unit) -> Unit, onClose: () -> Unit) {
    val nav = LocalNavigator.current
    DisposableEffect(nav) { nav.over = onClose; onDispose { nav.over = null } }
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf(Found(loading = true)) }
    LaunchedEffect(query) {
        val q = query.trim(); val top = q.length < 2
        if (!top) delay(400)
        found = Found(found.tracks, loading = true)
        found = try { (if (top) MusicSearch.trending() else MusicSearch.search(q)).let { Found(it, if (it.isEmpty()) (if (top) "Tangga lagunya belum bisa dimuat." else "Tidak ada lagu dengan pratinjau untuk \"$q\".") else "") } }
        catch (e: CancellationException) { throw e } catch (e: Exception) { Found(note = (e as? ApiError)?.message ?: "Pencarian belum berhasil. Periksa koneksi internetmu.") }
    }
    MusicContent(song, busy, rememberSongPlayer(), query, { query = it }, found, run)
}

@Composable
internal fun MusicContent(song: ProfileSong?, busy: Boolean, p: SongPlayer, query: String, onQuery: (String) -> Unit, found: Found, run: (String, suspend () -> Unit) -> Unit) = SettingsPage("Musik Profil", "Diputar otomatis dan berulang saat profilmu dibuka, di HP maupun PC. Paling lama 30 detik.", 780) {
    var tab by remember { mutableIntStateOf(0) }
    if (song != null) Current(song, busy, p) { p.stop(); run("Lagu profil dihapus") { Songs.clear(song) } }
    SlideTabs(listOf("Cari di iTunes", "Upload lagu"), tab, Modifier.widthIn(max = 420.dp).fillMaxWidth()) { tab = it; p.stop() }
    if (tab == 0) ItunesPanel(song, busy, p, query, onQuery, found) { t -> p.stop(); run("Musik profil dipasang") { Songs.itunes(t, song) } }
    else UploadPanel(song, busy, p, run)
    if (song != null && SongFiles.own(song.url)) SavedPanel(song, busy, p, run)
}

/** Memutar lagu [id], atau menjeda dan melanjutkannya bila memang sedang dipegang. */
internal fun SongPlayer.press(id: String, loop: Boolean = true, load: suspend () -> ByteArray) { if (this.id == id) toggle() else play(id, loop, Toasts::show, load) }

/** Lagu yang sekarang terpasang. */
@Composable
private fun Current(song: ProfileSong, busy: Boolean, p: SongPlayer, onClear: () -> Unit) = Panel {
    val id = "pakai|${song.url}|${song.startMs}"; val mine = p.id == id
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        SongArt(song.artwork, 64.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text("Sedang dipakai", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Nn.Gold)
            Text(song.title.ifBlank { "Lagu tanpa judul" }, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (song.artist.isNotBlank()) Text(song.artist, fontSize = 13.5.sp, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SongBars(p, mine && p.playing, Nn.Mu, Nn.Gold)
        PlayDot(mine && p.playing, mine && p.loading, 42.dp) { p.press(id) { SongFiles.clip(song.url, song.startMs) } }
    }
    LinkText(if (busy) "Memproses…" else "Hapus lagu", icon = "trash", enabled = !busy, onClick = onClear)
}

@Composable
internal fun Panel(content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(20.dp)).padding(16.dp), Arrangement.spacedBy(12.dp)) { content() }
