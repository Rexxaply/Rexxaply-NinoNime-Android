package com.ninonime.desktop.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.AnimeApi
import com.ninonime.desktop.account.Backup
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.images.Clips
import com.ninonime.desktop.images.ImageDisk
import com.ninonime.desktop.music.SongFiles
import com.ninonime.desktop.platform.FilePick
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.SettingGroup
import com.ninonime.desktop.ui.common.SettingRow
import com.ninonime.desktop.ui.common.SettingsPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DataPage() = SettingsPage("Data dan penyimpanan") {
    var busy by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    var size by remember { mutableLongStateOf(0L) }
    LaunchedEffect(busy) { size = withContext(Dispatchers.IO) { ImageDisk.size() + Clips.size() + SongFiles.size() } + AnimeApi.cacheSize() }
    fun run(what: String, work: suspend () -> String) {
        if (busy != null) return
        busy = what; result = null
        Boot.scope.launch { result = runCatching { work() }.getOrElse { it.message ?: "Belum berhasil. Coba lagi." }; busy = null }
    }
    SettingGroup("Backup") {
        SettingRow("cloud", if (busy == "simpan") "Menyimpan…" else "Simpan backup", "Favorit, riwayat tontonan, koleksi dan riwayat komik ke satu file. Bisa di-restore di HP.", onClick = {
            FilePick.save("Simpan backup", Backup.name())?.let { f -> run("simpan") { Backup.save(if (f.name.contains('.')) f else java.io.File(f.path + ".json")) } }
        })
        SettingRow("restore", if (busy == "pulih") "Memulihkan…" else "Restore backup", "Digabung dengan datamu sekarang, tidak menimpa. Bisa dari NinoNime atau Ninokuu.", onClick = {
            FilePick.open("Pilih file backup", "json", "txt")?.let { f -> run("pulih") { Backup.restore(f) } }
        })
    }
    result?.let { Text(it, Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(18.dp)).padding(18.dp), fontSize = 14.5.sp, lineHeight = 22.sp, color = Nn.Soft) }
    SettingGroup("Penyimpanan") {
        SettingRow("trash", if (busy == "cache") "Menghapus…" else "Hapus cache", (if (size < 1024 * 1024) "Hampir kosong" else "${size / 1024 / 1024} MB gambar dan info anime") + ". Akun, favorit, dan riwayatmu tidak ikut terhapus.", onClick = {
            run("cache") { withContext(Dispatchers.IO) { ImageDisk.clear(); Clips.clear(); SongFiles.clear() }; AnimeApi.clearCache(); "Cache sudah dihapus. Gambar di-download lagi saat dibuka." }
        })
    }
    if (Account.isAdmin) { RemoteConfigAdmin(); ComicDomains() }
}
