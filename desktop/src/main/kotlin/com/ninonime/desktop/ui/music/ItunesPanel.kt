package com.ninonime.desktop.ui.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ItunesTrack
import com.ninonime.app.data.ProfileSong
import com.ninonime.desktop.music.SongFiles
import com.ninonime.desktop.music.SongPlayer
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.hovered

/** Kolom cari dan daftar lagu iTunes; kosong = tangga lagu Indonesia. */
@Composable
internal fun ItunesPanel(song: ProfileSong?, busy: Boolean, p: SongPlayer, query: String, onQuery: (String) -> Unit, found: Found, onPick: (ItunesTrack) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val top = query.trim().length < 2
    Field("Cari lagu atau artis", query, onQuery, placeholder = "Contoh: Lemon Kenshi Yonezu", icon = "search")
    Text(if (found.loading) (if (top) "Memuat lagu trending…" else "Mencari…") else if (top) "Trending minggu ini" else "Hasil pencarian", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (found.loading) Nn.Mu else Nn.Gold)
    if (found.note.isNotEmpty()) Text(found.note, fontSize = 14.sp, color = Nn.Soft)
    // hasil lama tetap tampil redup selama yang baru dicari, supaya daftarnya tidak berkedip
    Column(Modifier.alpha(if (found.loading) .5f else 1f), Arrangement.spacedBy(6.dp)) { found.tracks.forEach { t -> Track(t, t.previewUrl == song?.url, busy, p) { onPick(t) } } }
    if (found.tracks.isNotEmpty()) Text(if (top) "Tangga lagu iTunes Indonesia. Pratinjau 30 detik." else "Pratinjau 30 detik dari iTunes.", fontSize = 12.5.sp, color = Nn.Mu)
}

@Composable
private fun Track(t: ItunesTrack, used: Boolean, busy: Boolean, p: SongPlayer, onPick: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val shape = RoundedCornerShape(16.dp); val on = p.id == t.previewUrl
    val bg by animateColorAsState(if (on || src.hovered()) Nn.S2 else Nn.S1)
    Row(Modifier.fillMaxWidth().hoverable(src).background(bg, shape).padding(start = 9.dp, end = 12.dp, top = 9.dp, bottom = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        SongArt(t.artwork.replace("100x100", "200x200"), 50.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(t.title, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.artist, fontSize = 13.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (on) SongBars(p, p.playing, Nn.Mu, Nn.Gold, 42.dp, 26.dp)
        PlayDot(on && p.playing, on && p.loading, 36.dp) { p.press(t.previewUrl, loop = false) { SongFiles.clip(t.previewUrl, 0) } }
        GhostButton(if (used) "Dipakai" else "Pilih", active = used, enabled = !busy && !used, onClick = onPick)
    }
}
