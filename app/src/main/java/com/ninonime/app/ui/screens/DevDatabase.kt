package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.DbInfo
import com.ninonime.app.data.DevDb
import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnTextButton
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

/**
 * Tab "Database" (Panel developer, hanya admin): ukuran database vs batas paket gratis, tabel terbesar, isi Storage, dan pembersihan
 * data tidak penting (log lama, cache kedaluwarsa, token mati…). Tiap pembersihan menampilkan jumlah dulu dan wajib dikonfirmasi;
 * data akun, koleksi, riwayat, EXP, koin, kosmetik, chat, komentar, dan log audit tidak pernah disentuh. SQL: supabase/nn-dev-ninokuu.sql.
 */
@Composable
internal fun DevDatabase() {
    if (!Account.isAdmin) return
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<DbInfo?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var busy by remember { mutableStateOf(false) }
    suspend fun load() {
        try { info = DevDb.load(); err = null }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { err = e.message ?: "Gagal memuat." }
    }
    LaunchedEffect(Unit) { load() }

    err?.let {
        DevCard {
            Text(it, style = MaterialTheme.typography.bodySmall, color = Nn.RedT)
            Text("Kalau soal fungsi tidak ditemukan, jalankan supabase/nn-dev-ninokuu.sql di SQL Editor Supabase.", style = MaterialTheme.typography.bodySmall)
        }
    }
    val h = info
    if (h == null) { if (err == null) DevCard { Text("Memuat…", fontSize = 12.5.sp, color = Nn.Mu) }; return }

    DevHead("Ukuran database")
    DevCard {
        val frac = (h.dbBytes.toFloat() / DevDb.DB_LIMIT).coerceIn(0f, 1f)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmtBytes(h.dbBytes), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx)
            Text("dari ${fmtBytes(DevDb.DB_LIMIT)} (${"%.1f".format(frac * 100)}%)", fontSize = 12.sp, color = Nn.Mu)
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Nn.S2)) {
            Box(Modifier.fillMaxWidth(frac.coerceAtLeast(.01f)).height(8.dp).clip(CircleShape).background(if (frac > .8f) Nn.RedT else if (frac > .5f) Nn.Gold else Nn.Ok))
        }
        Text("${h.users} akun · ${h.active7} aktif 7 hari terakhir", fontSize = 12.sp, color = Nn.Soft)
        Text("Egress (kuota 5 GB/bulan) tidak bisa dibaca dari sini; lihat dasbor Supabase → Usage.", fontSize = 11.5.sp, color = Nn.Mu)
    }

    DevHead("Bersihkan data tidak penting")
    DevCard {
        Text("Jumlah di bawah dihitung saat tab dibuka. Setiap pembersihan dicatat di log audit.", fontSize = 12.sp, color = Nn.Mu)
        DevDb.CLEAN.forEach { (k, v) ->
            val n = h.clean.firstOrNull { it.kind == k }?.n ?: 0L
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(v.first, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
                    Text(v.second, fontSize = 11.5.sp, color = Nn.Mu, lineHeight = 15.sp)
                }
                if (n > 0) DevBtn("Hapus $n", Nn.RedT) { if (!busy) ask = k to n } else DevChip("Bersih", Nn.Ok)
            }
        }
        DevBtn(if (busy) "Memuat…" else "Hitung ulang") { if (!busy) scope.launch { busy = true; load(); busy = false } }
    }

    DevHead("Tabel terbesar")
    DevCard {
        Row(Modifier.fillMaxWidth()) {
            Text("Tabel", fontSize = 11.sp, color = Nn.Mu, modifier = Modifier.weight(2f))
            Text("± Baris", fontSize = 11.sp, color = Nn.Mu, modifier = Modifier.weight(1f))
            Text("Ukuran", fontSize = 11.sp, color = Nn.Mu, modifier = Modifier.weight(1f))
        }
        h.tables.forEach { t ->
            Row(Modifier.fillMaxWidth()) {
                Text(t.name, fontSize = 12.5.sp, color = Nn.Tx, maxLines = 1, modifier = Modifier.weight(2f))
                Text("%,d".format(t.rows), fontSize = 12.5.sp, color = Nn.Soft, modifier = Modifier.weight(1f))
                Text(fmtBytes(t.bytes), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, modifier = Modifier.weight(1f))
            }
        }
    }

    DevHead("Storage Supabase")
    DevCard {
        if (h.storage.isEmpty()) Text("Tidak ada berkas di Storage Supabase (stiker, avatar, banner, dan lagu ada di R2; lihat tab Kesehatan).", fontSize = 12.sp, color = Nn.Mu)
        h.storage.forEach { b ->
            Row(Modifier.fillMaxWidth()) {
                Text(b.bucket, fontSize = 12.5.sp, color = Nn.Tx, modifier = Modifier.weight(2f))
                Text("${b.n} berkas", fontSize = 12.5.sp, color = Nn.Soft, modifier = Modifier.weight(1f))
                Text(fmtBytes(b.bytes), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, modifier = Modifier.weight(1f))
            }
        }
    }

    ask?.let { (k, n) ->
        val v = DevDb.CLEAN[k]
        NnAlert(
            onDismissRequest = { ask = null }, containerColor = Nn.S2, danger = true,
            title = { Text("Hapus ${v?.first?.lowercase()}?") },
            text = { Text("±$n baris dihapus permanen dan tidak bisa dikembalikan. ${v?.second.orEmpty()}") },
            dismissButton = { NnTextButton({ ask = null }) { Text("Batal") } },
            confirmButton = {
                NnTextButton({
                    ask = null
                    scope.launch {
                        busy = true
                        try { val d = DevDb.clean(k); NnToast.show("$d baris dihapus"); load() }
                        catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Exception) { NnToast.show(e.message ?: "Gagal menghapus.") }
                        busy = false
                    }
                }) { Text("Hapus") }
            },
        )
    }
}
