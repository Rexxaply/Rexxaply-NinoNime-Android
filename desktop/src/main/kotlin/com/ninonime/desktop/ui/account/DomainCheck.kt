package com.ninonime.desktop.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.desktop.theme.Nn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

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
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Text(
            badge, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = tint, maxLines = 1, softWrap = false,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(tint.copy(alpha = .16f))
                .border(1.dp, tint.copy(alpha = .45f), RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
        )
        Text(detail, fontSize = 11.5.sp, color = tint, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Baris "Pakai Domain Baru" saat situsnya terbukti pindah. */
@Composable
internal fun DomainMoved(url: String, saving: Boolean, enabled: Boolean = true, onUse: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Nn.Gold.copy(alpha = .12f)).border(1.dp, Nn.Gold.copy(alpha = .4f), RoundedCornerShape(10.dp))
        .clickable(enabled = enabled && !saving, onClick = onUse).padding(horizontal = 12.dp, vertical = 8.dp),
    Arrangement.SpaceBetween, Alignment.CenterVertically,
) {
    Text(
        if (saving) "Menyimpan domain baru…" else "Pakai Domain Baru ($url)",
        Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
    if (!saving) Text(
        "Update", Modifier.clip(RoundedCornerShape(6.dp)).background(Nn.Gold).padding(horizontal = 8.dp, vertical = 3.dp),
        fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B1018),
    )
}

/** Batas tunggu tombol Uji: domain mati/diblokir tidak boleh memutar selamanya. */
private const val PROBE_TIMEOUT_MS = 7_000L

/** Uji satu domain: ikuti redirect terkontrol (maks 5 hop), cek HTTP & soft redirect aktif. */
internal suspend fun probeDomain(url: String): ProbeResult {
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
    } catch (e: CancellationException) { throw e
    } catch (e: Exception) {
        ProbeResult(ProbeStatus.ERROR, reason = e.message ?: "Tidak terjangkau", elapsedMs = System.currentTimeMillis() - t0)
    }
}
