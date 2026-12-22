package com.ninonime.app.ui.screens

import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnTextButton

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.MatureLib
import com.ninonime.app.data.MatureMode
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

private val MatureRed = Color(0xFFE5484D)

/** true bila sampul item ini harus ditutup (18+ dan belum dikonfirmasi pada sesi ini). */
internal fun Anime.veiled() = category == ContentCategory.MATURE && !MatureMode.confirmed

/** Sampul 18+ yang belum dikonfirmasi: diburamkan (Android 12+). Versi lama tetap tertutup oleh [MatureVeil]. */
internal fun Modifier.matureBlur(a: Anime): Modifier = if (a.veiled()) this.blur(18.dp) else this

/** Lapisan penutup sampul 18+: scrim gelap + ikon kunci + "18+". Tidak menggambar apa pun setelah dikonfirmasi. */
@Composable
internal fun BoxScope.MatureVeil(a: Anime, small: Boolean = true) {
    if (!a.veiled()) return
    Box(Modifier.matchParentSize().background(Color(0xCC0B1018)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(if (small) 30.dp else 36.dp).clip(CircleShape).background(MatureRed.copy(alpha = .22f)).border(1.dp, MatureRed.copy(alpha = .6f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("lock", 2.2f), null, tint = Color.White, modifier = Modifier.size(if (small) 15.dp else 18.dp))
            }
            Text("18+", fontSize = if (small) 11.sp else 13.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
    }
}

/** Lencana kecil "18+" di sampul. */
@Composable
internal fun MatureTag(fs: Float, modifier: Modifier = Modifier) = Text(
    "18+", fontSize = fs.sp, lineHeight = (fs * 1.2f).sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1, softWrap = false,
    modifier = modifier.clip(RoundedCornerShape(5.dp)).background(MatureRed).padding(horizontal = 5.dp, vertical = 1.5.dp),
)

/** Dialog konfirmasi usia; tampil selama ada aksi yang menunggu ([MatureMode.pending]). */
@Composable
internal fun MatureGate() {
    if (MatureMode.pending == null) return
    NnAlert(
        onDismissRequest = { MatureMode.cancel() },
        containerColor = Nn.S1,
        icon = { Icon(NnIcons.get("lock", 2f), null, tint = MatureRed, modifier = Modifier.size(26.dp)) },
        title = { Text("Konten 18+", style = MaterialTheme.typography.titleMedium) },
        text = {
            Text(
                "Konten ini khusus pengguna berusia minimal 18 tahun. Dengan melanjutkan, kamu menyatakan sudah berusia 18 tahun atau lebih. " +
                    "Konfirmasi berlaku sampai aplikasi ditutup.",
                style = MaterialTheme.typography.bodySmall,
            )
        },
        dismissButton = { NnTextButton(onClick = { MatureMode.cancel() }) { Text("Batal") } },
        confirmButton = { NnTextButton(onClick = { MatureMode.accept() }) { Text("Ya, Saya 18+") } },
    )
}

/** Kartu "Folder 18+" di Beranda (di bawah Donghua, di atas Tamat). */
@Composable
internal fun MatureFolderCard() {
    val openTab = LocalOpenTab.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().padding(top = 22.dp).clip(shape).background(Nn.S1).border(1.dp, MatureRed.copy(alpha = .35f), shape)
            .clickable { MatureMode.gate { openTab("mature") } }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(MatureRed.copy(alpha = .16f)), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("lock", 2f), null, tint = MatureRed, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Folder", style = MaterialTheme.typography.titleMedium)
                MatureTag(10f)
            }
            Text(
                if (MatureMode.confirmed) "Terbuka · favorit & riwayat khusus di HP ini" else "Konten dewasa · perlu konfirmasi usia",
                style = MaterialTheme.typography.bodySmall, color = Nn.Mu,
            )
        }
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}

/** Pengganti tombol Simpan/lonceng di Info judul 18+: Favorit lokal saja (tidak ke nn_saved, tanpa notifikasi). */
@Composable
internal fun MatureSaveBar(a: Anime, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    remember { MatureLib.ensure() }
    val saved = a.id in MatureLib.favs
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(if (saved) Nn.Red.copy(alpha = 0.16f) else Nn.S1)
            .border(1.dp, if (saved) Nn.RedT.copy(alpha = 0.5f) else Nn.Line, shape)
            .clickable {
                val on = MatureLib.toggleFav(a.id)
                com.ninonime.app.ui.common.NnToast.show(if (on) "Disimpan di Favorit 18+" else "Dihapus dari Favorit 18+")
            }.padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        com.ninonime.app.ui.common.ReactIcon(com.ninonime.app.ui.common.ReactKind.HEART, saved, NnIcons.get(if (saved) "heartF" else "heart", 2f), null, Nn.RedT, Nn.Tx, 17.dp)
        Spacer(Modifier.width(7.dp))
        Text(if (saved) "Tersimpan di Favorit 18+" else "Simpan ke Favorit 18+", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = if (saved) Nn.RedT else Nn.Tx)
    }
}
