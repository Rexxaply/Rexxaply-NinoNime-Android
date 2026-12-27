package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.config.DomainProbe
import com.ninonime.app.data.config.ProbeResult
import com.ninonime.app.data.config.ProbeStatus
import com.ninonime.app.data.config.RemoteConfig
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

private val NAMES = mapOf("samehadaku" to "Samehadaku", "kuronime" to "Kuronime", "anichin" to "Anichin", "animasu" to "Animasu", "nino3" to "NinoNime 3", "nino4" to "NinoNime 4", "alqanime" to "NinoNime 5", "kusonime" to "Kusonime (Batch Offline)", "idlix" to "IDLIX (Drama & Film)", "moviebox" to "MovieBox (Drama & Film)", "kisskh" to "NinoNime DK (Drakor)", "vip" to "NinoNime VIP (Film)", "vip_series" to "NinoNime VIP (Series)", "tap2play" to "Tap2Play (Drama & Film)")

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

    val tests = remember { mutableStateMapOf<String, ProbeResult>() }
    val testing = remember { mutableStateMapOf<String, Boolean>() }
    val updating = remember { mutableStateMapOf<String, Boolean>() }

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
                tests[id]?.let { r ->
                    val (badgeText, badgeColor) = when (r.status) {
                        ProbeStatus.OK -> "OK" to Nn.Ok
                        ProbeStatus.MOVED -> "PINDAH DOMAIN" to Nn.Gold
                        ProbeStatus.BLOCKED, ProbeStatus.ERROR -> "ERROR" to Nn.RedT
                    }
                    val detail = when (r.status) {
                        ProbeStatus.OK -> "${r.elapsedMs} ms"
                        ProbeStatus.MOVED -> "→ ${r.detectedUrl.orEmpty()} · ${r.elapsedMs} ms"
                        ProbeStatus.BLOCKED, ProbeStatus.ERROR -> r.reason.ifBlank { "Tidak terjangkau" }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(
                                badgeText, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = badgeColor, maxLines = 1, softWrap = false,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(badgeColor.copy(alpha = 0.16f)).border(1.dp, badgeColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                            Text(detail, fontSize = 11.5.sp, color = if (r.status == ProbeStatus.OK) Nn.Ok else badgeColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            val movedUrl = tests[id]?.takeIf { it.status == ProbeStatus.MOVED }?.detectedUrl
            if (!movedUrl.isNullOrBlank()) {
                val isUpd = updating[id] == true
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Nn.Gold.copy(alpha = 0.12f)).border(1.dp, Nn.Gold.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .clickable(enabled = !isUpd && !busy) {
                            scope.launch {
                                updating[id] = true; msg = null
                                fields[id] = movedUrl
                                val r = RemoteConfig.save(fields.toMap(), ads.lines())
                                msg = r ?: "Domain ${NAMES[id] ?: id} diperbarui ke $movedUrl."
                                if (r == null) {
                                    reloadFields()
                                    tests.remove(id)
                                    NnToast.show("Domain diperbarui ke $movedUrl")
                                }
                                updating.remove(id)
                            }
                        }.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text(if (isUpd) "Menyimpan domain baru…" else "Pakai Domain Baru ($movedUrl)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (!isUpd) Text("Update", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B1018), modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Nn.Gold).padding(horizontal = 8.dp, vertical = 3.dp))
                }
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

/** Uji satu domain: ikuti redirect terkontrol (maks 5 hop), cek HTTP & soft redirect aktif (dengan verifikasi anti ping-pong/404). */
private suspend fun probeDomain(url: String): ProbeResult {
    val t0 = System.currentTimeMillis()
    return try {
        val resp = kotlinx.coroutines.withTimeoutOrNull(PROBE_TIMEOUT_MS) {
            com.ninonime.app.data.source.SourceHttp.probe(url, DomainProbe.MAX_REDIRECTS)
        }
        val dt = System.currentTimeMillis() - t0
        if (resp == null) return ProbeResult(ProbeStatus.ERROR, reason = "Tidak menjawab dalam ${PROBE_TIMEOUT_MS / 1000} detik (domain mati/diblokir?).", elapsedMs = dt)
        val initial = DomainProbe.evaluate(url, resp.finalUrl, resp.code, resp.body, dt)
        if (initial.status == ProbeStatus.MOVED && initial.reason == DomainProbe.REASON_SOFT_REDIRECT && !initial.detectedUrl.isNullOrBlank()) {
            val targetUrl = initial.detectedUrl
            val verify = kotlinx.coroutines.withTimeoutOrNull(4_000L) {
                runCatching { com.ninonime.app.data.source.SourceHttp.probe(targetUrl, DomainProbe.MAX_REDIRECTS) }.getOrNull()
            }
            val totalDt = System.currentTimeMillis() - t0
            return if (verify == null) ProbeResult(ProbeStatus.OK, elapsedMs = totalDt)
            else DomainProbe.verifySoftRedirectTarget(url, targetUrl, verify.finalUrl, verify.code, verify.body, totalDt)
        }
        initial
    } catch (e: kotlinx.coroutines.CancellationException) { throw e
    } catch (e: Exception) {
        ProbeResult(ProbeStatus.ERROR, reason = e.message ?: "Tidak terjangkau", elapsedMs = System.currentTimeMillis() - t0)
    }
}
