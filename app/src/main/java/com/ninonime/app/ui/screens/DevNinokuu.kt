package com.ninonime.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikSourceConfig
import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.common.NnTextButton
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/**
 * Tab "Ninokuu" (Panel developer, hanya admin): domain situs, alamat API, domain sampul, dan cara ambil data tiap sumber komik
 * (Otomatis / Langsung dari HP / Lewat server). Sama dengan Panel developer Ninokuu PWA → Domain sumber (baris `sources` di app_config),
 * jadi berlaku di APK NinoNime, APK Ninokuu, dan server tanpa APK baru. SQL: supabase/nn-dev-ninokuu.sql.
 */
@Composable
internal fun DevNinokuu() {
    if (!Account.isAdmin) return
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { KomikSourceConfig.refresh(0) }

    DevHead("Domain sumber Ninokuu")
    DevCard {
        Text(
            "Ganti domain tanpa update aplikasi. Kosongkan = alamat bawaan. Berlaku di server ±5 menit dan di HP pengguna saat aplikasi dibuka (paling lama 6 jam, " +
                "atau 10 menit bila ambil data lewat HP gagal)." + KomikSourceConfig.updatedAt.takeIf { it > 0 }?.let { " Disinkronkan ${fmtWhen(java.time.Instant.ofEpochMilli(it).atOffset(java.time.ZoneOffset.UTC).toString())}." }.orEmpty(),
            fontSize = 12.sp, color = Nn.Mu, lineHeight = 17.sp,
        )
        KomikSourceConfig.DEFS.forEach { d ->
            SourceBox(d, open == d.id, onToggle = { open = if (open == d.id) null else d.id })
        }
        DevBtn("Muat ulang dari server") { scope.launch { KomikSourceConfig.refresh(0); NnToast.show("Domain sumber dimuat ulang") } }
    }
    DevHead("Cara ambil data")
    DevCard {
        Text("• Otomatis: Shinigami langsung dari HP; WestManga dari HP dulu, server bila HP gagal; Komiku dari HP dulu, server bila HP gagal; Kiryuu lewat server, pindah ke HP 30 menit bila situsnya menolak server.", fontSize = 12.sp, color = Nn.Soft)
        Text("• Langsung dari HP: jaringan HP pengguna yang membuka situs (hemat server, tapi tiap HP bisa beda hasil).", fontSize = 12.sp, color = Nn.Soft)
        Text("• Lewat server: Edge Function ninokuu-api. Pakai bila jalur HP rusak, selama situsnya tidak menolak server.", fontSize = 12.sp, color = Nn.Soft)
        Text("Uji = domainnya hidup atau sudah pindah. Uji isi = katalog, daftar chapter, dan gambar chapternya benar-benar terbaca di HP ini. BacaKomik selalu lewat server. Alamat API Komiku hanya dipakai server.", fontSize = 11.5.sp, color = Nn.Mu)
    }
}

@Composable
private fun SourceBox(d: KomikSourceConfig.Def, expanded: Boolean, onToggle: () -> Unit) {
    val scope = rememberCoroutineScope()
    val cur = KomikSourceConfig.all[d.id] ?: KomikSourceConfig.Entry()
    var site by remember(cur) { mutableStateOf(cur.site) }
    var api by remember(cur) { mutableStateOf(cur.api) }
    var cover by remember(cur) { mutableStateOf(cur.cover) }
    var mode by remember(cur) { mutableStateOf(cur.mode) }
    var busy by remember { mutableStateOf(false) }
    var test by remember { mutableStateOf<String?>(null) }
    var askReset by remember { mutableStateOf(false) }
    val summary = listOf(cur.site, cur.api, cur.cover, KomikSourceConfig.MODES.firstOrNull { it.first == cur.mode && cur.mode != "auto" }?.second.orEmpty())
        .filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { "alamat bawaan" }
    fun bad(v: String) = v.isNotBlank() && v.split(',').any { KomikSourceConfig.origin(it).isEmpty() }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nn.S2).animateContentSize(spring(Spring.DampingRatioNoBouncy, 420f)),
    ) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(d.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
                Text(summary, fontSize = 11.5.sp, color = if (summary == "alamat bawaan") Nn.Mu else Nn.Gold, maxLines = 2)
            }
            Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp).rotate(if (expanded) 90f else 0f))
        }
        if (expanded) Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NnField(if (d.multi) "Domain utama (boleh beberapa, pisah koma)" else "Domain utama", site, { site = it.trim() }, placeholder = d.site,
                hint = if (bad(site)) "Harus https://nama.domain tanpa jalur." else null, hintColor = Nn.RedT)
            if (d.api.isNotEmpty()) NnField("Alamat API", api, { api = it.trim() }, placeholder = d.api,
                hint = if (bad(api)) "Harus https://nama.domain tanpa jalur." else null, hintColor = Nn.RedT)
            if (d.cover.isNotEmpty()) NnField("Domain sampul", cover, { cover = it.trim() }, placeholder = d.cover,
                hint = if (bad(cover)) "Harus https://nama.domain tanpa jalur." else "Host gambar sampul (thumbnail). Halaman chapter tidak ikut berubah.", hintColor = if (bad(cover)) Nn.RedT else Nn.Mu)
            if (d.direct) {
                Text("Ambil data", fontSize = 12.sp, color = Nn.Mu, modifier = Modifier.padding(top = 4.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S1).padding(3.dp)) {
                    KomikSourceConfig.MODES.forEach { (k, l) ->
                        val on = mode == k
                        Text(l, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = if (on) Nn.Gold else Nn.Mu, maxLines = 1,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) Nn.Gold.copy(alpha = .16f) else Nn.S1).clickable { mode = k }.padding(vertical = 9.dp))
                    }
                }
            }
            Text("Domain yang sedang dipakai", fontSize = 12.sp, color = Nn.Mu, modifier = Modifier.padding(top = 4.dp))
            KomikDomainRow(d, showName = false)
            test?.let { Text(it, fontSize = 12.sp, color = if (it.startsWith("OK")) Nn.Ok else Nn.RedT) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NnButton("Simpan", {
                    if (bad(site) || bad(api) || bad(cover)) { NnToast.show("Periksa alamat yang ditandai merah."); return@NnButton }
                    scope.launch {
                        busy = true
                        try { KomikSourceConfig.save(d.id, KomikSourceConfig.Entry(site, api, cover, mode)); NnToast.show("${d.name} disimpan") }
                        catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Exception) { NnToast.show(e.message ?: "Gagal menyimpan.") }
                        busy = false
                    }
                }, Modifier.weight(1f), busy = busy)
                NnButton("Uji isi", {
                    scope.launch {
                        busy = true; test = null
                        val t0 = System.currentTimeMillis()
                        test = try { "OK · ${KomikApi.check(d.id)} · ${System.currentTimeMillis() - t0} ms" }
                            catch (e: kotlinx.coroutines.CancellationException) { throw e }
                            catch (e: Exception) { "Gagal: ${e.message ?: "tidak terjangkau"}" }
                        busy = false
                    }
                }, Modifier.weight(1f), primary = false, busy = busy)
            }
            DevBtn("Kembali ke bawaan", Nn.RedT) { askReset = true }
        }
    }
    if (askReset) NnAlert(
        onDismissRequest = { askReset = false }, containerColor = Nn.S2, danger = true,
        title = { Text("Kembalikan ${d.name} ke alamat bawaan?") },
        text = { Text("Domain utama, API, sampul, dan cara ambil data untuk ${d.name} dikosongkan.") },
        dismissButton = { NnTextButton({ askReset = false }) { Text("Batal") } },
        confirmButton = {
            NnTextButton({
                askReset = false
                scope.launch {
                    try { KomikSourceConfig.save(d.id, KomikSourceConfig.Entry()); NnToast.show("${d.name} kembali ke bawaan") }
                    catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (e: Exception) { NnToast.show(e.message ?: "Gagal.") }
                }
            }) { Text("Kembalikan") }
        },
    )
}
