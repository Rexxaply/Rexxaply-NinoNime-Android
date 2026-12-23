package com.ninonime.desktop.ui.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ProfileSong
import com.ninonime.desktop.account.OwnSong
import com.ninonime.desktop.account.Songs
import com.ninonime.desktop.images.ImageDecoder
import com.ninonime.desktop.music.SongFiles
import com.ninonime.desktop.music.SongPlayer
import com.ninonime.desktop.platform.FilePick
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.Toasts
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Mengunggah lagu dari PC: pilih berkas, pilih bagiannya, lalu isi judul, artis, dan foto bila mau. */
@Composable
internal fun UploadPanel(old: ProfileSong?, busy: Boolean, p: SongPlayer, run: (String, suspend () -> Unit) -> Unit) = Panel {
    val scope = rememberCoroutineScope()
    var own by remember { mutableStateOf<OwnSong?>(null) }
    var checking by remember { mutableStateOf(false) }
    var start by remember { mutableFloatStateOf(0f) }
    var title by remember { mutableStateOf("") }; var artist by remember { mutableStateOf("") }
    var cover by remember { mutableStateOf<File?>(null) }
    // sudah terpasang: formulirnya dikosongkan, pengaturannya pindah ke kotak di bawah
    LaunchedEffect(old?.url) { own = null; cover = null; title = ""; artist = ""; start = 0f }
    val a = own
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        GhostButton(if (checking) "Memeriksa…" else if (a == null) "Pilih lagu dari PC" else "Ganti lagu", icon = "note", enabled = !checking && !busy) {
            FilePick.open("Pilih lagu", *Songs.ENDS)?.let { f ->
                checking = true; p.stop()
                scope.launch {
                    try {
                        val was = own?.file?.nameWithoutExtension?.take(80)
                        own = Songs.check(f); start = 0f; if (title.isBlank() || title == was) title = f.nameWithoutExtension.take(80)
                    }
                    catch (e: CancellationException) { throw e } catch (e: Exception) { own = null; Toasts.show(e.message ?: "Lagu tidak bisa dibuka.") }
                    checking = false
                }
            }
        }
        Text("MP3, M4A, OGG, atau WAV, paling besar 8 MB.", fontSize = 13.sp, color = Nn.Mu)
    }
    if (a == null) return@Panel
    PartPicker("berkas|${a.file.path}", a.ms, start, p, { start = it }) { SongFiles.clip(a.file, it) }
    Field("Judul (opsional)", title, { title = it.replace('\n', ' ').take(80) })
    Field("Artis (opsional)", artist, { artist = it.replace('\n', ' ').take(80) })
    CoverPick(cover, "", !busy, { cover = it }, if (cover != null) ({ cover = null }) else null)
    MainButton("Simpan sebagai Musik Profil", busy = busy, enabled = !busy) { p.stop(); val c = cover; val s = start.toInt(); run("Musik profil dipasang") { Songs.upload(a, title.trim(), artist.trim(), s, c, old) } }
}

/** Mengatur ulang lagu unggahan yang sudah terpasang: bagian yang diputar dan foto singlenya. */
@Composable
internal fun SavedPanel(song: ProfileSong, busy: Boolean, p: SongPlayer, run: (String, suspend () -> Unit) -> Unit) = Panel {
    var ms by remember(song.url) { mutableLongStateOf(0L) }
    LaunchedEffect(song.url) { ms = try { SongFiles.length(SongFiles.file(song.url)) } catch (e: CancellationException) { throw e } catch (e: Exception) { 0L } }
    var start by remember(song.url, song.startMs) { mutableFloatStateOf(song.startMs.toFloat()) }
    if (ms > SongFiles.CLIP_MS) {
        Text("Atur bagian lagu", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        PartPicker("atur|${song.url}", ms, start, p, { start = it }) { SongFiles.clip(song.url, it) }
        MainButton("Simpan bagian ini", busy = busy, enabled = !busy && start.toInt() != song.startMs) { p.stop(); val s = start.toInt(); run("Bagian lagu disimpan") { Songs.start(song, s) } }
    }
    CoverPick(null, song.artwork, !busy, { f -> run("Foto single disimpan") { Songs.cover(song, f) } }, if (song.artwork.isNotEmpty()) ({ run("Foto single dihapus") { Songs.cover(song, null) } }) else null)
}

/** Memilih 30 detik mana yang diputar. Menggeser selagi berbunyi langsung memutar bagian yang baru. */
@Composable
private fun PartPicker(id: String, ms: Long, start: Float, p: SongPlayer, onStart: (Float) -> Unit, clip: suspend (Int) -> ByteArray) {
    val last = (ms - SongFiles.CLIP_MS).coerceAtLeast(0L).toFloat(); val on = p.id == id
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        PlayDot(on && p.playing, on && p.loading, 40.dp) { p.press(id) { clip(start.toInt()) } }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(if (last > 0) "Mulai ${clock(start.toLong())} sampai ${clock(start.toLong() + SongFiles.CLIP_MS)}" else "Durasi ${clock(ms)}", fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
            Text(if (last > 0) "Dari ${clock(ms)}. Yang diputar 30 detik dari titik ini." else "Diputar penuh dan berulang.", fontSize = 13.sp, color = Nn.Mu)
        }
        SongBars(p, on && p.playing, Nn.Mu, Nn.Gold)
    }
    if (last > 0) Slider(
        start.coerceIn(0f, last), onStart, Modifier.fillMaxWidth(), valueRange = 0f..last,
        onValueChangeFinished = { if (p.id == id) p.play(id, onFail = Toasts::show) { clip(start.toInt()) } },
        colors = SliderDefaults.colors(thumbColor = Nn.Gold, activeTrackColor = Nn.Gold, inactiveTrackColor = Nn.Line),
    )
}

/** Foto single: [file] = yang baru dipilih, [url] = yang sudah tersimpan. */
@Composable
private fun CoverPick(file: File?, url: String, enabled: Boolean, onPick: (File) -> Unit, onRemove: (() -> Unit)?) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    val fresh by produceState<ImageBitmap?>(null, file) { value = file?.let { f -> withContext(Dispatchers.IO) { runCatching { ImageDecoder.decode(f.readBytes(), 180) }.getOrNull() } } }
    SongArt(url, 60.dp, fresh = fresh)
    Column(Modifier.weight(1f)) {
        Text("Foto single (opsional)", fontSize = 14.sp, fontWeight = FontWeight.Bold)
        if (file != null) Text(file.name, fontSize = 13.sp, color = Nn.Soft, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LinkText(if (file == null && url.isEmpty()) "Pilih foto" else "Ganti foto", icon = "image", enabled = enabled) { FilePick.open("Pilih foto single", "jpg", "jpeg", "png", "webp")?.let(onPick) }
            if (onRemove != null) LinkText("Hapus", icon = "trash", enabled = enabled, onClick = onRemove)
        }
    }
}
