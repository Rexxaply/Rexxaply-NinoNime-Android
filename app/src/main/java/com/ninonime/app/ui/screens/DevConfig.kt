package com.ninonime.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.config.RemoteConfig
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

private val NAMES = mapOf("samehadaku" to "Samehadaku", "kuronime" to "Kuronime", "anichin" to "Anichin", "animasu" to "Animasu", "idlix" to "IDLIX (Drama & Film)", "moviebox" to "MovieBox (Drama & Film)", "kisskh" to "NinoNime DK (Drakor)", "vip" to "NinoNime VIP (Film)", "vip_series" to "NinoNime VIP (Series)")

/**
 * Tab Domain (Panel developer, hanya admin): ubah domain tiap sumber katalog dan host iklan tambahan WebView. Simpan = upsert ke
 * `app_config` (RPC nn_config_set, khusus admin) lalu cache HP diperbarui; "Muat ulang" menarik config terbaru dari server.
 * Sumber 18+ tidak ada di sini (isolasi).
 */
@Composable
internal fun DevConfig() {
    if (!Account.isAdmin) return          // tersembunyi total untuk akun biasa
    val scope = rememberCoroutineScope()
    val fields = remember { mutableStateMapOf<String, String>().apply { putAll(RemoteConfig.currentDomains()) } }
    var ads by remember { mutableStateOf(RemoteConfig.extraAdHosts().joinToString("\n")) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }

    val tests = remember { mutableStateMapOf<String, String>() }
    val testing = remember { mutableStateMapOf<String, Boolean>() }

    fun reloadFields() { RemoteConfig.currentDomains().forEach { (k, v) -> fields[k] = v }; ads = RemoteConfig.extraAdHosts().joinToString("\n") }

    DevHead("Domain sumber")
    DevCard {
        Text("Diawali https://, tanpa garis miring di akhir. Perubahan berlaku di semua HP saat aplikasi memuat config (startup berikutnya) atau tombol Muat ulang.", fontSize = 12.sp, color = Nn.Mu)
        RemoteConfig.PANEL.forEach { id ->
            val v = fields[id].orEmpty()
            val bad = v.isNotBlank() && RemoteConfig.normalizeUrl(v) == null
            NnField(NAMES[id] ?: id, v, { fields[id] = stripSlash(it.trim()); tests.remove(id) }, placeholder = RemoteConfig.DEFAULTS[id].orEmpty())
            if (bad) Text("Harus diawali https:// dan berupa alamat yang benar.", fontSize = 11.5.sp, color = Nn.RedT)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                // Uji: buka alamat yang sedang diisi (atau bawaan bila kosong) dan laporkan hasilnya; tidak menyimpan apa pun
                NnButton("Uji", {
                    val url = (RemoteConfig.normalizeUrl(v) ?: RemoteConfig.DEFAULTS[id]).orEmpty().trimEnd('/')
                    if (bad || url.isBlank()) { NnToast.show("Alamat belum valid."); return@NnButton }
                    scope.launch { testing[id] = true; tests[id] = probeDomain(url); testing.remove(id) }
                }, Modifier.width(92.dp), primary = false, busy = testing[id] == true)
                tests[id]?.let { Text(it, fontSize = 12.sp, color = if (it.startsWith("OK")) Nn.Ok else Nn.RedT, modifier = Modifier.weight(1f)) }
            }
        }
    }
    DevHead("Host iklan tambahan (pemblokir WebView)")
    DevCard {
        Text("Satu host per baris, mis. ads.contoh.com. Hanya menambah blokir; host pemutar yang dikenal tidak ikut diblokir.", fontSize = 12.sp, color = Nn.Mu)
        NnField("", ads, { ads = it.take(6000) }, placeholder = "ads.contoh.com")
    }
    Column(Modifier.fillMaxWidth().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        msg?.let { Text(it, fontSize = 12.5.sp, color = if (it.startsWith("Tersimpan") || it.startsWith("Config dimuat")) Nn.Gold else Nn.RedT) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NnButton("Simpan", {
                scope.launch {
                    busy = true; msg = null
                    val r = RemoteConfig.save(fields.toMap(), ads.lines())
                    msg = r ?: "Tersimpan dan diterapkan."
                    if (r == null) { reloadFields(); NnToast.show("Config disimpan") }
                    busy = false
                }
            }, Modifier.weight(1f), busy = busy)
            NnButton("Muat ulang", {
                scope.launch {
                    busy = true; msg = null
                    val r = RemoteConfig.refresh()
                    msg = r ?: "Config dimuat dari server."
                    if (r == null) reloadFields()
                    busy = false
                }
            }, Modifier.weight(1f), primary = false, busy = busy)
        }
    }
}

/** Batas tunggu tombol Uji: domain mati/diblokir tidak boleh memutar selamanya. */
private const val PROBE_TIMEOUT_MS = 7_000L

/** Buang satu garis miring penutup saat mengetik, kecuali bagian skema ("https://") supaya tidak berubah jadi "https:". */
private fun stripSlash(t: String): String = if (t.endsWith("/") && !t.endsWith("//")) t.dropLast(1) else t

/** Uji satu domain: ambil halaman utamanya (batas [PROBE_TIMEOUT_MS]) dan laporkan lama & status. Tidak menyimpan apa pun. */
private suspend fun probeDomain(url: String): String {
    val t0 = System.currentTimeMillis()
    return try {
        val ok = kotlinx.coroutines.withTimeoutOrNull(PROBE_TIMEOUT_MS) {
            com.ninonime.app.data.source.SourceHttp.get(url)
            true
        } ?: false
        if (ok) "OK · ${System.currentTimeMillis() - t0} ms"
        else "Gagal: tidak menjawab dalam ${PROBE_TIMEOUT_MS / 1000} detik (domain mati/diblokir?)."
    } catch (e: kotlinx.coroutines.CancellationException) { throw e
    } catch (e: com.ninonime.app.data.ApiError) {
        if (e.status > 0) "Gagal: HTTP ${e.status}${if (e.status in setOf(403, 429, 503)) " (kemungkinan diblokir/Cloudflare)" else ""}" else "Gagal: ${e.message ?: "tidak terjangkau"}"
    } catch (e: Exception) { "Gagal: ${e.message ?: "tidak terjangkau"}" }
}
