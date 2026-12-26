package com.ninonime.desktop.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.AnimeApi
import com.ninonime.app.data.config.DomainProbe
import com.ninonime.app.data.config.ProbeResult
import com.ninonime.app.data.config.ProbeStatus
import com.ninonime.app.data.config.RemoteConfig
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.desktop.account.Backup
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.images.Clips
import com.ninonime.desktop.images.ImageDisk
import com.ninonime.desktop.music.SongFiles
import com.ninonime.desktop.platform.FilePick
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.SettingGroup
import com.ninonime.desktop.ui.common.SettingRow
import com.ninonime.desktop.ui.common.SettingsPage
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.common.ToggleRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val CONFIG_NAMES = mapOf(
    "samehadaku" to "Samehadaku", "kuronime" to "Kuronime", "anichin" to "Anichin", "animasu" to "Animasu",
    "nino3" to "NinoNime 3", "nino4" to "NinoNime 4",
    "alqanime" to "NinoNime 5 (Alqanime)", "kusonime" to "Kusonime (Batch Offline)",
    "idlix" to "IDLIX (Drama & Film)", "moviebox" to "MovieBox (Drama & Film)", "kisskh" to "NinoNime DK (Drakor)",
    "vip" to "NinoNime VIP (Film)", "vip_series" to "NinoNime VIP (Series)",
)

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
        SettingRow("restore", if (busy == "pulih") "Memulihkan…" else "Restore backup", "Digabung dengan yang sudah ada, tidak menimpa. Menerima backup NinoNime dan Ninokuu.", onClick = {
            FilePick.open("Pilih file backup", "json", "txt")?.let { f -> run("pulih") { Backup.restore(f) } }
        })
    }
    result?.let { Text(it, Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(18.dp)).padding(18.dp), fontSize = 14.5.sp, lineHeight = 22.sp, color = Nn.Soft) }
    SettingGroup("Penyimpanan") {
        SettingRow("trash", if (busy == "cache") "Menghapus…" else "Hapus cache", (if (size < 1024 * 1024) "Hampir kosong" else "${size / 1024 / 1024} MB gambar dan info anime") + ". Akun, favorit, dan riwayatmu tidak ikut terhapus.", onClick = {
            run("cache") { withContext(Dispatchers.IO) { ImageDisk.clear(); Clips.clear(); SongFiles.clear() }; AnimeApi.clearCache(); "Cache sudah dihapus. Gambar di-download lagi saat dibuka." }
        })
    }
    if (Account.isAdmin) RemoteConfigAdmin()
}

/** Panel admin Remote Config: domain sumber, sakelar NinoNime 5/Kusonime, dan host iklan tambahan. */
@Composable
private fun RemoteConfigAdmin() {
    val scope = rememberCoroutineScope()
    val fields = remember { mutableStateMapOf<String, String>().apply { putAll(RemoteConfig.currentDomains()) } }
    var ads by remember { mutableStateOf(RemoteConfig.extraAdHosts().joinToString("\n")) }
    var alqOn by remember { mutableStateOf(RemoteConfig.isEnabled("alqanime_enabled", true)) }
    var kusOn by remember { mutableStateOf(RemoteConfig.isEnabled("kusonime_enabled", true)) }
    val tests = remember { mutableStateMapOf<String, ProbeResult>() }
    val testing = remember { mutableStateMapOf<String, Boolean>() }
    val updating = remember { mutableStateMapOf<String, Boolean>() }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }

    fun reload() {
        RemoteConfig.currentDomains().forEach { (k, v) -> fields[k] = v }
        ads = RemoteConfig.extraAdHosts().joinToString("\n")
        alqOn = RemoteConfig.isEnabled("alqanime_enabled", true)
        kusOn = RemoteConfig.isEnabled("kusonime_enabled", true)
        tests.clear()
    }

    SettingGroup("Remote Config (admin)") {
        Text(
            "Diawali https://, tanpa garis miring di akhir. Perubahan berlaku di semua perangkat saat aplikasi memuat config (startup berikutnya) atau tombol Muat ulang.",
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 12.sp, lineHeight = 18.sp, color = Nn.Mu,
        )
        RemoteConfig.PANEL.forEach { id ->
            val v = fields[id].orEmpty()
            val bad = v.isNotBlank() && RemoteConfig.normalizeUrl(v) == null
            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Field(
                    CONFIG_NAMES[id] ?: id, v, { fields[id] = stripSlash(it.trim()); tests.remove(id) },
                    placeholder = RemoteConfig.DEFAULTS[id].orEmpty(),
                    hint = if (bad) "Harus diawali https:// dan berupa alamat yang benar." else null, hintColor = Nn.RedT,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    val isTesting = testing[id] == true
                    GhostButton(if (isTesting) "Menguji…" else "Uji", enabled = !isTesting, onClick = {
                        val url = (RemoteConfig.normalizeUrl(v) ?: RemoteConfig.DEFAULTS[id]).orEmpty().trimEnd('/')
                        if (bad || url.isBlank()) { Toasts.show("Alamat belum valid."); return@GhostButton }
                        scope.launch { testing[id] = true; tests[id] = probeDomain(url); testing.remove(id) }
                    })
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
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Text(
                                badgeText, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = badgeColor, maxLines = 1, softWrap = false,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(badgeColor.copy(alpha = .16f))
                                    .border(1.dp, badgeColor.copy(alpha = .45f), RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                            Text(detail, fontSize = 11.5.sp, color = if (r.status == ProbeStatus.OK) Nn.Ok else badgeColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                val movedUrl = tests[id]?.takeIf { it.status == ProbeStatus.MOVED }?.detectedUrl
                if (!movedUrl.isNullOrBlank()) {
                    val isUpd = updating[id] == true
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Nn.Gold.copy(alpha = .12f))
                            .border(1.dp, Nn.Gold.copy(alpha = .4f), RoundedCornerShape(10.dp))
                            .clickable(enabled = !isUpd && !busy) {
                                scope.launch {
                                    updating[id] = true; msg = null
                                    fields[id] = movedUrl
                                    val r = RemoteConfig.save(fields.toMap(), ads.lines(), mapOf("alqanime_enabled" to alqOn, "kusonime_enabled" to kusOn))
                                    msg = r ?: "Domain ${CONFIG_NAMES[id] ?: id} diperbarui ke $movedUrl."
                                    if (r == null) { reload(); Toasts.show("Domain diperbarui ke $movedUrl") }
                                    updating.remove(id)
                                }
                            }.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (isUpd) "Menyimpan domain baru…" else "Pakai Domain Baru ($movedUrl)",
                            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        if (!isUpd) Text(
                            "Update", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B1018),
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Nn.Gold).padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
    SettingGroup("Sakelar sumber") {
        ToggleRow("cloud", "NinoNime 5 (Alqanime)", "Bila dimatikan, NinoNime 5 dilewati di Cari dan Beranda.", alqOn, enabled = !busy) { alqOn = it }
        ToggleRow("cloud", "Kusonime (Batch Offline)", "Sumber arsip batch dan paket subtitle softsub Kusonime.", kusOn, enabled = !busy) { kusOn = it }
    }
    SettingGroup("Host iklan tambahan (pemblokir WebView)") {
        Field("", ads, { ads = it.take(6000) }, Modifier.padding(horizontal = 8.dp, vertical = 6.dp), placeholder = "ads.contoh.com", hint = "Satu host per baris, mis. ads.contoh.com. Hanya menambah blokir.")
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        msg?.let { Text(it, fontSize = 12.5.sp, color = if (it.startsWith("Tersimpan") || it.startsWith("Config dimuat") || it.startsWith("Domain ")) Nn.Gold else Nn.RedT) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MainButton("Simpan", Modifier.weight(1f), icon = "check", busy = busy, onClick = {
                scope.launch {
                    busy = true; msg = null
                    val r = RemoteConfig.save(fields.toMap(), ads.lines(), mapOf("alqanime_enabled" to alqOn, "kusonime_enabled" to kusOn))
                    msg = r ?: "Tersimpan dan diterapkan."
                    if (r == null) { reload(); Toasts.show("Config disimpan") }
                    busy = false
                }
            })
            GhostButton("Muat ulang", Modifier.weight(1f), icon = "refresh", enabled = !busy, onClick = {
                scope.launch {
                    busy = true; msg = null
                    val r = RemoteConfig.refresh()
                    msg = r ?: "Config dimuat dari server."
                    if (r == null) reload()
                    busy = false
                }
            })
        }
    }
}

/** Batas tunggu tombol Uji: domain mati/diblokir tidak boleh memutar selamanya. */
private const val PROBE_TIMEOUT_MS = 7_000L

/** Buang satu garis miring penutup saat mengetik, kecuali bagian skema ("https://"). */
private fun stripSlash(t: String): String = if (t.endsWith("/") && !t.endsWith("//")) t.dropLast(1) else t

/** Uji satu domain: ikuti redirect terkontrol (maks 5 hop), cek HTTP & soft redirect aktif. */
private suspend fun probeDomain(url: String): ProbeResult {
    val t0 = System.currentTimeMillis()
    return try {
        val resp = withTimeoutOrNull(PROBE_TIMEOUT_MS) { SourceHttp.probe(url, DomainProbe.MAX_REDIRECTS) }
        val dt = System.currentTimeMillis() - t0
        if (resp == null) return ProbeResult(ProbeStatus.ERROR, reason = "Tidak menjawab dalam ${PROBE_TIMEOUT_MS / 1000} detik (domain mati/diblokir?).", elapsedMs = dt)
        val initial = DomainProbe.evaluate(url, resp.finalUrl, resp.code, resp.body, dt)
        if (initial.status == ProbeStatus.MOVED && initial.reason == DomainProbe.REASON_SOFT_REDIRECT && !initial.detectedUrl.isNullOrBlank()) {
            val targetUrl = initial.detectedUrl
            val verify = withTimeoutOrNull(4_000L) { runCatching { SourceHttp.probe(targetUrl, DomainProbe.MAX_REDIRECTS) }.getOrNull() }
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
