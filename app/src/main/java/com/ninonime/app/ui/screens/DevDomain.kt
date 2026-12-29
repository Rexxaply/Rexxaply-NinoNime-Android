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
import androidx.compose.runtime.mutableStateOf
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
import com.ninonime.app.data.config.DomainProbe
import com.ninonime.app.data.config.ProbeResult
import com.ninonime.app.data.config.ProbeStatus
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikSourceConfig
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// Uji domain di Panel developer: dipakai tab Domain (Anime, Drama & Film, komik) dan tab Ninokuu, jadi statusnya selalu sama.

/** Lencana hasil uji: OK, PINDAH DOMAIN, atau ERROR beserta alasannya. */
@Composable
internal fun DomainStatus(r: ProbeResult, modifier: Modifier = Modifier) {
    val (badge, tint) = when (r.status) {
        ProbeStatus.OK -> "OK" to Nn.Ok
        ProbeStatus.MOVED -> "PINDAH DOMAIN" to Nn.Gold
        ProbeStatus.BLOCKED, ProbeStatus.ERROR -> "ERROR" to Nn.RedT
    }
    val detail = when (r.status) {
        ProbeStatus.OK -> "${r.elapsedMs} ms"
        ProbeStatus.MOVED -> "→ ${r.detectedUrl.orEmpty()} · ${r.elapsedMs} ms"
        ProbeStatus.BLOCKED, ProbeStatus.ERROR -> r.reason.ifBlank { "Tidak terjangkau" }
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            badge, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = tint, maxLines = 1, softWrap = false,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(tint.copy(alpha = 0.16f)).border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
        )
        Text(detail, fontSize = 11.5.sp, color = tint, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Baris "Pakai Domain Baru" saat situsnya terbukti pindah. */
@Composable
internal fun DomainMoved(url: String, saving: Boolean, enabled: Boolean = true, onUse: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Nn.Gold.copy(alpha = 0.12f)).border(1.dp, Nn.Gold.copy(alpha = 0.4f), shape)
            .clickable(enabled = enabled && !saving, onClick = onUse).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (saving) "Menyimpan domain baru…" else "Pakai Domain Baru ($url)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (!saving) Text("Update", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B1018), modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Nn.Gold).padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

/**
 * Satu sumber komik: domain yang sedang dipakai, Uji, dan peringatan pindah domain. Domain baru disimpan ke baris `sources`
 * ([KomikSourceConfig.save]) tanpa mengubah alamat API, sampul, dan cara ambil datanya.
 */
@Composable
internal fun KomikDomainRow(d: KomikSourceConfig.Def, showName: Boolean = true) {
    val scope = rememberCoroutineScope()
    val cur = KomikSourceConfig.all[d.id] ?: KomikSourceConfig.Entry()
    val url = KomikSourceConfig.site(d.id, d.site.substringBefore(','))
    var result by remember(url) { mutableStateOf<ProbeResult?>(null) }
    var testing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showName) Text(d.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
        Text(url, fontSize = 12.sp, color = if (cur.site.isBlank()) Nn.Mu else Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            NnButton("Uji", { scope.launch { testing = true; result = KomikApi.probe(d.id, url, probeDomain(url)); testing = false } }, Modifier.width(92.dp), primary = false, busy = testing)
            result?.let { DomainStatus(it, Modifier.weight(1f)) }
        }
        val moved = result?.takeIf { it.status == ProbeStatus.MOVED }?.detectedUrl?.let { KomikSourceConfig.origin(it) }.orEmpty()
        if (moved.isNotEmpty()) DomainMoved(moved, saving) {
            scope.launch {
                saving = true
                try {
                    // WestManga boleh punya beberapa domain: hanya yang pertama (yang diuji) diganti
                    val rest = cur.site.ifBlank { d.site }.split(',').drop(1).map { it.trim() }.filter { it.isNotEmpty() && it != moved }
                    KomikSourceConfig.save(d.id, cur.copy(site = (listOf(moved) + rest).joinToString(",")))
                    NnToast.show("Domain ${d.name} diperbarui ke $moved")
                } catch (e: CancellationException) { throw e
                } catch (e: Exception) { NnToast.show(e.message ?: "Gagal menyimpan.") }
                saving = false
            }
        }
    }
}

/** Batas tunggu tombol Uji: domain mati/diblokir tidak boleh memutar selamanya. */
private const val PROBE_TIMEOUT_MS = 7_000L

/** Uji satu domain: ikuti redirect terkontrol (maks 5 hop), cek HTTP & soft redirect aktif (dengan verifikasi anti ping-pong/404). */
internal suspend fun probeDomain(url: String): ProbeResult {
    val t0 = System.currentTimeMillis()
    return try {
        val resp = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
            SourceHttp.probe(url, DomainProbe.MAX_REDIRECTS)
        }
        val dt = System.currentTimeMillis() - t0
        if (resp == null) return ProbeResult(ProbeStatus.ERROR, reason = "Tidak menjawab dalam ${PROBE_TIMEOUT_MS / 1000} detik (domain mati/diblokir?).", elapsedMs = dt)
        val initial = DomainProbe.evaluate(url, resp.finalUrl, resp.code, resp.body, dt)
        if (initial.status == ProbeStatus.MOVED && initial.reason == DomainProbe.REASON_SOFT_REDIRECT && !initial.detectedUrl.isNullOrBlank()) {
            val targetUrl = initial.detectedUrl
            val verify = withTimeoutOrNull(4_000L) {
                runCatching { SourceHttp.probe(targetUrl, DomainProbe.MAX_REDIRECTS) }.getOrNull()
            }
            val totalDt = System.currentTimeMillis() - t0
            return if (verify == null) ProbeResult(ProbeStatus.OK, elapsedMs = totalDt)
            else DomainProbe.verifySoftRedirectTarget(url, targetUrl, verify.finalUrl, verify.code, verify.body, totalDt)
        }
        initial
    } catch (e: CancellationException) { throw e
    } catch (e: Exception) {
        ProbeResult(ProbeStatus.ERROR, reason = e.message ?: "Tidak terjangkau", elapsedMs = System.currentTimeMillis() - t0)
    }
}
