package com.ninonime.desktop.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.SettingsPage

@Composable
internal fun DocPage(title: String, parts: List<Pair<String, String>>) = SettingsPage(title, "Terakhir diperbarui 23 Desember 2026") {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(22.dp)) {
        parts.forEach { (head, body) ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(head, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(body, fontSize = 14.5.sp, lineHeight = 23.sp, color = Nn.Soft)
            }
        }
    }
}

internal val PRIVACY = listOf(
    "Data akun" to "Email, username, dan password dipakai untuk masuk. Password disimpan terenkripsi oleh Supabase, bukan teks aslinya. Akunnya satu dengan aplikasi HP dan Ninokuu.",
    "Keypass" to "Keypass terikat ke akunmu. Saat meminta keypass lewat bot WhatsApp, nomor pengirimnya dicatat untuk membatasi permintaan.",
    "Favorit dan riwayat" to "Favorit, riwayat tontonan, koleksi komik, dan riwayat baca tersimpan di akunmu supaya sama di HP dan PC. Semuanya bisa kamu hapus dari halaman Riwayat dan Koleksi.",
    "Hubungan dengan HP" to "HP dan PC berbicara langsung di WiFi-mu lewat sambungan terenkripsi. Untuk saling menemukan, alamat PC di jaringan rumahmu disimpan di akunmu dan dihapus saat fitur ini dimatikan.",
    "Yang disimpan di PC" to "Sesi masuk dikunci ke akun Windows-mu. Cache gambar bisa dibersihkan di Data dan penyimpanan, dan mencopot NinoNime menghapus semuanya.",
    "Pihak ketiga" to "Info, video, dan komik diambil dari layanan pihak ketiga, yang menerima alamat internetmu seperti saat kamu membuka situsnya.",
)
internal val TERMS = listOf(
    "Penggunaan" to "NinoNime hanya untuk pengguna yang diundang pemiliknya. Jangan memakai aplikasi ini untuk hal yang melanggar hukum.",
    "Konten" to "NinoNime dan Ninokuu tidak menyimpan atau mengunggah video maupun komik, hanya menampilkannya dari layanan pihak ketiga. Hak cipta tiap karya milik pembuat dan penerbitnya. Dukung karya favoritmu lewat rilis resmi bila tersedia.",
    "Keypass" to "Keypass bersifat pribadi: jangan dibagikan atau dijual. Pemilik dapat mencabut keypass bila ada penyalahgunaan.",
    "Perubahan" to "Fitur dan ketentuan bisa berubah. Perubahan penting diumumkan di aplikasi.",
)
