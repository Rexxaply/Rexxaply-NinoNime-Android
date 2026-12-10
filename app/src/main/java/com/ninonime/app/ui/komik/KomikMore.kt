package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Account
import com.ninonime.app.data.Level
import com.ninonime.app.data.Push
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Wallet
import com.ninonime.app.data.komik.KomikDownloads
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.common.NnTextButton
import com.ninonime.app.ui.screens.AkunPage
import com.ninonime.app.ui.screens.AkunStore
import com.ninonime.app.ui.screens.DataSection
import com.ninonime.app.ui.screens.ProfileCard
import com.ninonime.app.ui.screens.TrakteerCard
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/**
 * Tab "Lainnya" Mode Baca (susunan seperti Ninokuu). Kartu profil (avatar + bingkai + rank), Akun, Level & Rank, data, Traktir,
 * dan halaman turunannya memakai komponen & halaman native NinoNime; layar Akun Mode Tonton tidak diubah.
 * Halaman turunan (Akun, Level & Rank, Backup, Tentang, …) dibuka lewat [AkunStore.page] seperti di Akun biasa.
 */
@Composable
fun KomikMore(onAdmin: () -> Unit, onKeypass: () -> Unit) {
    val page = AkunStore.page
    val scroll = rememberScrollState()
    if (page != null) AkunPage(page, onKeypass) else MoreHome(onAdmin, scroll)
}

@Composable
private fun MoreHome(onAdmin: () -> Unit, scroll: androidx.compose.foundation.ScrollState) {
    val scope = rememberCoroutineScope()
    val openTab = LocalOpenTab.current
    var askOut by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { Wallet.refresh() } }
    val lvi = Level.of(Account.profile?.exp ?: 0, Account.profile?.role.orEmpty())

    Column(Modifier.fillMaxSize().verticalScroll(scroll).statusBarsPadding().padding(horizontal = 20.dp)) {
        Text("Lainnya", color = Nn.Tx, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 22.dp, bottom = 18.dp))
        ProfileCard { openTab("profile/me") }
        MoreSection("Akun")
        Group {
            MoreRow("user", "Akun", "Foto profil · nama tampilan · email · password") { AkunStore.page = "akun" }
        }
        if (Account.isAdmin) {
            MoreSection("Developer")
            Group { MoreRow("shield", "Panel developer", "Moderasi, pengumuman, statistik", onClick = onAdmin) }
        }
        MoreSection("Bacaanmu")
        val dl = KomikDownloads.active
        val dlSub = when {
            dl != null -> "Mengunduh ${dl.title} · ${(dl.percent * 100).toInt()}%"
            KomikDownloads.doneNote != null -> KomikDownloads.doneNote.orEmpty()
            else -> "${KomikDownloads.saved.size} file tersimpan · ${"%.1f".format(KomikDownloads.savedMb)} MB"
        }
        Group {
            MoreRow("star", "Level & Rank", "${lvi.rank} · Lv ${lvi.lv}") { AkunStore.page = "level" }
            Divider()
            MoreRow("cal", "Rekap bacaan", "Mingguan · bulanan · bagikan sebagai gambar") { NnToast.show("Rekap bacaan hadir di tahap berikutnya.") }
            Divider()
            MoreRow("down", "Unduhan", dlSub) { KomikFavState.sub = "unduhan"; openTab("k-favorit") }
            Divider()
            MoreRow("clock", "Riwayat baca", "Judul yang pernah kamu baca") { KomikFavState.sub = "riwayat"; openTab("k-favorit") }
            Divider()
            MoreRow("filter", "Pengaturan", "Pembaca, tampilan, notifikasi chapter") { NnToast.show("Pengaturan baca hadir di tahap berikutnya.") }
        }
        DataSection()
        MoreSection("Traktir Ninokuu")
        TrakteerCard()
        MoreSection("Dukungan")
        Group {
            MoreRow("info", "Tentang aplikasi", "Versi ${BuildConfig.VERSION_NAME} · periksa pembaruan") { AkunStore.page = "about" }
            Divider()
            MoreRow("shield", "Kebijakan privasi", "") { AkunStore.page = "privacy" }
            Divider()
            MoreRow("doc", "Ketentuan pengguna", "") { AkunStore.page = "terms" }
        }
        MoreSection("Sesi")
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).clickable { askOut = true }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(NnIcons.get("out", 2f), null, tint = Nn.RedT, modifier = Modifier.size(20.dp))
            Text("Keluar", style = MaterialTheme.typography.titleSmall, color = Nn.RedT)
        }
        Text("NinoNime versi ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(top = 22.dp), textAlign = TextAlign.Center)
        Spacer(Modifier.height(130.dp))
    }
    if (askOut) NnAlert(
        iconName = "out", onDismissRequest = { askOut = false }, containerColor = Nn.S2,
        title = { Text("Keluar dari akun?", style = MaterialTheme.typography.titleMedium) },
        dismissButton = { NnTextButton({ askOut = false }) { Text("Batal") } },
        confirmButton = { NnTextButton({ askOut = false; scope.launch { AkunStore.page = null; Push.unregister(); Account.signOut(); NnToast.show("Kamu sudah keluar") } }) { Text("Keluar") } },
    )
}

@Composable
private fun MoreSection(t: String) {
    Text(t.uppercase(), style = MaterialTheme.typography.labelSmall, color = Nn.Mu, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp), letterSpacing = 1.2.sp)
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) { content() }
}

@Composable
private fun Divider() { Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line)) }

@Composable
private fun MoreRow(icon: String, title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(NnIcons.get(icon, 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 2)
        }
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}
