package com.ninonime.desktop.ui.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ProfileSong
import com.ninonime.desktop.music.SongFiles
import com.ninonime.desktop.music.rememberSongPlayer
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.profile.LocalSkin
import com.ninonime.desktop.ui.profile.RowPanel

/**
 * Kartu Musik Profil. [auto] = langsung diputar berulang begitu profilnya dibuka, seperti di HP; tidak bila ada video yang sedang ditonton.
 */
@Composable
internal fun SongCard(song: ProfileSong, auto: Boolean) {
    val k = LocalSkin.current; val p = rememberSongPlayer()
    fun start(quiet: Boolean) = p.play(song.url, onFail = { if (!quiet) Toasts.show(it) }) { SongFiles.clip(song.url, song.startMs) }
    LaunchedEffect(song.url, song.startMs, auto) { if (auto && SongFiles.ready && !Player.open) start(true) else p.stop() }
    RowPanel {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            SongArt(song.artwork, 52.dp, k.panel, k.mute)
            Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
                Text("Musik Profil", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = k.tint)
                Text(song.title.ifBlank { "Lagu tanpa judul" }, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = k.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (song.artist.isNotBlank()) Text(song.artist, fontSize = 12.5.sp, color = k.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SongBars(p, p.playing, k.soft, k.tint)
            PlayDot(p.playing, p.loading, 38.dp, k.button, k.onButton) { if (p.id == null) start(false) else p.toggle() }
        }
    }
}
