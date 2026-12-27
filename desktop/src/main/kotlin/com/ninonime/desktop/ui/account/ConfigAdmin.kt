package com.ninonime.desktop.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.config.ProbeResult
import com.ninonime.app.data.config.ProbeStatus
import com.ninonime.app.data.config.RemoteConfig
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.SettingGroup
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.common.ToggleRow
import kotlinx.coroutines.launch

private val CONFIG_NAMES = mapOf(
    "samehadaku" to "Samehadaku", "kuronime" to "Kuronime", "anichin" to "Anichin", "animasu" to "Animasu",
    "nino3" to "NinoNime 3", "nino4" to "NinoNime 4",
    "alqanime" to "NinoNime 5 (Alqanime)", "kusonime" to "Kusonime (Batch Offline)",
    "idlix" to "IDLIX (Drama & Film)", "moviebox" to "MovieBox (Drama & Film)", "kisskh" to "NinoNime DK (Drakor)",
    "vip" to "NinoNime VIP (Film)", "vip_series" to "NinoNime VIP (Series)",
    "tap2play" to "Tap2Play (Drama & Film)",
)

/** Panel admin Remote Config: domain sumber, sakelar NinoNime 5/Kusonime, dan host iklan tambahan. */
@Composable
internal fun RemoteConfigAdmin() {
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
                    tests[id]?.let { DomainStatus(it, Modifier.weight(1f)) }
                }
                val movedUrl = tests[id]?.takeIf { it.status == ProbeStatus.MOVED }?.detectedUrl
                if (!movedUrl.isNullOrBlank()) DomainMoved(movedUrl, updating[id] == true, !busy) {
                    scope.launch {
                        updating[id] = true; msg = null
                        fields[id] = movedUrl
                        val r = RemoteConfig.save(fields.toMap(), ads.lines(), mapOf("alqanime_enabled" to alqOn, "kusonime_enabled" to kusOn))
                        msg = r ?: "Domain ${CONFIG_NAMES[id] ?: id} diperbarui ke $movedUrl."
                        if (r == null) { reload(); Toasts.show("Domain diperbarui ke $movedUrl") }
                        updating.remove(id)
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

/** Buang satu garis miring penutup saat mengetik, kecuali bagian skema ("https://"). */
private fun stripSlash(t: String): String = if (t.endsWith("/") && !t.endsWith("//")) t.dropLast(1) else t
