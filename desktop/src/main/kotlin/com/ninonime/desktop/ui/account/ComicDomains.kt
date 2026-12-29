package com.ninonime.desktop.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.config.ProbeResult
import com.ninonime.app.data.config.ProbeStatus
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikSourceConfig
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.SettingGroup
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Domain tiap sumber komik (khusus admin). Domain baru berlaku juga di HP dan di web Ninokuu. */
@Composable
internal fun ComicDomains() {
    LaunchedEffect(Unit) { KomikSourceConfig.refresh(0) }
    SettingGroup("Domain sumber komik (admin)") {
        Text(
            "Uji = domainnya hidup, sudah pindah, atau hanya halaman portal. Uji isi = katalog, daftar chapter, dan gambar chapternya benar-benar terbaca di PC ini.",
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 12.sp, lineHeight = 18.sp, color = Nn.Mu,
        )
        KomikSourceConfig.DEFS.forEach { ComicDomain(it) }
    }
}

@Composable
private fun ComicDomain(d: KomikSourceConfig.Def) {
    val scope = rememberCoroutineScope()
    val now = KomikSourceConfig.all[d.id] ?: KomikSourceConfig.Entry()
    val url = KomikSourceConfig.site(d.id, d.site.substringBefore(','))
    var probe by remember(url) { mutableStateOf<ProbeResult?>(null) }
    var content by remember(url) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf("") }      // yang sedang berjalan: "uji", "isi", atau "simpan"
    fun run(what: String, work: suspend () -> Unit) { if (busy.isEmpty()) scope.launch { busy = what; try { work() } finally { busy = "" } } }

    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), Arrangement.spacedBy(7.dp)) {
        Text(d.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
        Text(url, fontSize = 12.5.sp, color = if (now.site.isBlank()) Nn.Mu else Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            GhostButton(if (busy == "uji") "Menguji…" else "Uji", enabled = busy.isEmpty(), onClick = { run("uji") { probe = KomikApi.probe(d.id, url, probeDomain(url)) } })
            GhostButton(if (busy == "isi") "Membaca…" else "Uji isi", enabled = busy.isEmpty(), onClick = { run("isi") { content = checkContent(d.id) } })
            probe?.let { DomainStatus(it, Modifier.weight(1f)) }
        }
        content?.let { Text(it, fontSize = 12.sp, lineHeight = 18.sp, color = if (it.startsWith("OK")) Nn.Ok else Nn.RedT) }
        val moved = probe?.takeIf { it.status == ProbeStatus.MOVED }?.detectedUrl?.let(KomikSourceConfig::origin).orEmpty()
        if (moved.isNotEmpty()) DomainMoved(moved, busy == "simpan", busy.isEmpty()) {
            run("simpan") {
                val error = try { KomikSourceConfig.save(d.id, now.copy(site = movedSites(now.site.ifBlank { d.site }, moved))); null } catch (e: CancellationException) { throw e } catch (e: Exception) { e.message ?: "Domain belum tersimpan. Coba lagi." }
                Toasts.show(error ?: "Domain ${d.name} diperbarui ke $moved")
            }
        }
    }
}

/** WestManga boleh punya beberapa domain: hanya yang pertama (yang diuji) diganti. */
internal fun movedSites(sites: String, moved: String): String =
    (listOf(moved) + sites.split(',').drop(1).map { it.trim() }.filter { it.isNotEmpty() && it != moved }).joinToString(",")

private suspend fun checkContent(id: String): String {
    val t0 = System.currentTimeMillis()
    return try { "OK · ${KomikApi.check(id)} · ${System.currentTimeMillis() - t0} ms" } catch (e: CancellationException) { throw e } catch (e: Exception) { "Gagal: ${e.message ?: "tidak ada jawaban"}" }
}
