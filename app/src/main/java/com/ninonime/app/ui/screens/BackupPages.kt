package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Library
import com.ninonime.app.data.Social
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.ui.player.PIcons
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

private const val BACKUP_KIND = "ninonime-backup"

internal fun fmtSize(b: Long): String = when {
    b >= 1_048_576 -> (b / 1_048_576.0).let { if (it >= 10) "${it.toInt()} MB" else "%.1f MB".format(it) }
    b > 0 -> "${maxOf(1, b / 1024)} KB"
    else -> "0 KB"
}

/** Ukuran cache (byte): gambar sampul/avatar di disk + data anime & jadwal. */
private fun cacheParts(ctx: android.content.Context): Pair<Long, Long> =
    (coil.Coil.imageLoader(ctx).diskCache?.size ?: 0L) to com.ninonime.app.data.AnimeApi.cacheSize()

// ---------------------------------------------------------------------------------------------------
// "Data & penyimpanan" di Akun: Backup / Pulihkan (halaman sendiri) dan Bersihkan cache (dialog)
// ---------------------------------------------------------------------------------------------------
@Composable
fun DataSection() {
    val ctx = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(cacheParts(ctx).let { it.first + it.second }) }
    Text("DATA & PENYIMPANAN", style = MaterialTheme.typography.labelSmall, color = Nn.Mu, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp), letterSpacing = 1.2.sp)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
        DataRow(NnIcons.get("cloud", 2f), "Backup data offline", "Simpan koleksi, riwayat, dan pengaturan ke file") { AkunStore.page = "backup" }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        DataRow(NnIcons.get("refresh", 2f), "Pulihkan data", "Gabungkan dari file backup") { AkunStore.page = "restore" }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        DataRow(NnIcons.get("trash", 2f), "Bersihkan cache", if (size <= 0) "Cache kosong" else "±${fmtSize(size)} di HP · gambar, jadwal & info anime") {
            size = cacheParts(ctx).let { it.first + it.second }; ask = true
        }
    }
    Text("Favorit tersimpan di akunmu (aman walau ganti HP). Riwayat tontonan hanya ada di HP ini, jadi cadangkan sebelum menghapus aplikasi.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp, top = 8.dp))
    if (ask) CacheDialog(onClose = { ask = false; size = cacheParts(ctx).let { it.first + it.second } })
}

@Composable
private fun DataRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: () -> Unit) {
    // ukuran sama dengan baris panel lain di Akun (KpRow): ikon 20dp tanpa kotak, padding 16dp
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun CacheDialog(onClose: () -> Unit, komik: Boolean = false) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val (img, data0) = remember { cacheParts(ctx) }
    val data = if (komik) 0L else data0
    var busy by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(28.dp)
    Dialog(onDismissRequest = { if (!busy) onClose() }) {
        Column(Modifier.fillMaxWidth().clip(shape).background(Color(0xFF111620)).border(1.dp, Nn.Line, shape).padding(24.dp)) {
            Text("Bersihkan cache?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            Column(Modifier.fillMaxWidth().padding(vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("±${fmtSize(img + data)}", fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx)
                Text("perkiraan cache di HP", style = MaterialTheme.typography.bodyMedium, color = Nn.Mu)
            }
            CacheLine("image", if (komik) "Gambar sampul & halaman" else "Gambar sampul & avatar", fmtSize(img))
            Box(Modifier.height(8.dp))
            if (komik) CacheLine("book", "Daftar & detail komik", "di memori") else CacheLine("tv", "Data anime & jadwal", fmtSize(data))
            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                Icon(NnIcons.get("shield", 2f), null, tint = Color(0xFF5DD39E), modifier = Modifier.size(20.dp))
                Text(if (komik) "Koleksi, riwayat & login tetap aman" else "Favorit, riwayat & login tetap aman", style = MaterialTheme.typography.bodyMedium, color = Nn.Soft)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DialogBtn("Batal", Nn.S2, Nn.Tx, Modifier.weight(1f)) { if (!busy) onClose() }
                DialogBtn(if (busy) "Membersihkan…" else "Bersihkan", Color(0x33E0242B), Nn.RedT, Modifier.weight(1f)) {
                    if (busy) return@DialogBtn
                    busy = true
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            val l = coil.Coil.imageLoader(ctx)
                            l.memoryCache?.clear(); l.diskCache?.clear()
                            if (!komik) com.ninonime.app.data.AnimeApi.clearCache()
                        }
                        if (komik) com.ninonime.app.ui.komik.KomikCache.clear()   // state Compose: di utas utama
                        com.ninonime.app.ui.common.NnToast.show("Cache dibersihkan")
                        onClose()
                    }
                }
            }
        }
    }
}

@Composable
private fun CacheLine(icon: String, label: String, size: String) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Nn.S2).padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(NnIcons.get(icon, 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(size, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
    }
}

@Composable
private fun DialogBtn(label: String, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(54.dp).clip(RoundedCornerShape(18.dp)).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BigBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(if (enabled) Nn.Red else Nn.S2).clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Text(if (enabled) label else "Memproses…", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------------------------------------------
// Halaman Backup data offline
// ---------------------------------------------------------------------------------------------------
/** Satu berkas .json: Riwayat tontonan, daftar Favorit, dan letak bilah. */
@Composable
fun BackupPage() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var favN by remember { mutableIntStateOf(Library.items?.size ?: 0) }
    WatchHistory.ensure()
    LaunchedEffect(Unit) { runCatching { Library.load() }; favN = Library.items?.size ?: favN }
    fun toast(m: String) = com.ninonime.app.ui.common.NnToast.show(m)

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            try {
                runCatching { Library.load() }
                val fav = Library.items.orEmpty()
                val json = buildJsonObject {
                    put("kind", BACKUP_KIND); put("version", 1); put("app", BuildConfig.VERSION_NAME); put("at", System.currentTimeMillis())
                    put("history", WatchHistory.exportJson())
                    put("favorites", buildJsonArray { fav.forEach { add(buildJsonObject {
                        put("id", it.id); put("t", it.title); put("c", it.cover); put("n", it.notify); put("k", it.category.name); put("s", it.sourceId); put("a", it.air)
                    }) } })
                    put("navPos", com.ninonime.app.ui.nav.NavPrefs.pos.key)
                }
                ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toString().toByteArray()) }
                toast("Backup tersimpan: ${fav.size} favorit, ${WatchHistory.entries.size} riwayat.")
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { toast("Gagal menyimpan backup.") }
            finally { busy = false }
        }
    }

    Text("Simpan salinan data NinoNime ke file di HP. Berguna sebelum ganti HP atau memasang ulang aplikasi.", style = MaterialTheme.typography.bodyLarge, color = Nn.Mu)
    Column(
        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 16.dp).clip(RoundedCornerShape(24.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(24.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Isi backup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text("$favN judul koleksi · ${WatchHistory.entries.size} riwayat tonton · pengaturan", style = MaterialTheme.typography.bodyMedium, color = Nn.Mu)
    }
    BigBtn(PIcons.get("download", 2.2f), "Simpan file backup", !busy) { save.launch("ninonime-backup-${java.time.LocalDate.now()}.json") }
}

// ---------------------------------------------------------------------------------------------------
// Halaman Pulihkan data
// ---------------------------------------------------------------------------------------------------
/** Memulihkan MENGGABUNG (tidak menimpa): riwayat yang lebih baru menang, favorit yang belum ada disimpan lagi ke akun lewat server. */
@Composable
fun RestorePage() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    fun toast(m: String) = com.ninonime.app.ui.common.NnToast.show(m)

    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true; result = null
        scope.launch {
            try {
                val text = ctx.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }
                val o = Json.parseToJsonElement(text) as? JsonObject
                if (o == null || (o["kind"] as? JsonPrimitive)?.content != BACKUP_KIND) { toast("Berkas ini bukan backup NinoNime."); return@launch }
                val hist = (o["history"] as? JsonObject)?.let { WatchHistory.importJson(it) } ?: 0
                (o["navPos"] as? JsonPrimitive)?.content?.let { k -> com.ninonime.app.ui.nav.NavPos.entries.firstOrNull { it.key == k }?.let { com.ninonime.app.ui.nav.NavPrefs.set(it) } }
                runCatching { Library.load() }
                val have = Library.items.orEmpty().map { it.id }.toSet()
                var added = 0; var failed = 0
                for (e in (o["favorites"] as? JsonArray).orEmpty()) {
                    val f = e as? JsonObject ?: continue
                    val id = (f["id"] as? JsonPrimitive)?.intOrNull ?: continue
                    if (id in have) continue
                    val a = Anime(
                        id = id, title = (f["t"] as? JsonPrimitive)?.content.orEmpty(), cover = (f["c"] as? JsonPrimitive)?.content.orEmpty(),
                        category = runCatching { ContentCategory.valueOf((f["k"] as? JsonPrimitive)?.content.orEmpty()) }.getOrDefault(ContentCategory.ANIME),
                        sourceId = (f["s"] as? JsonPrimitive)?.content.orEmpty(),
                    )
                    try { Social.save(a, notify = (f["n"] as? JsonPrimitive)?.boolean == true); added++ } catch (ex: kotlinx.coroutines.CancellationException) { throw ex } catch (ex: Exception) { failed++ }
                }
                runCatching { Library.load() }
                result = "Dipulihkan: $hist riwayat, $added favorit baru" + if (failed > 0) " ($failed gagal)." else "."
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { toast("Berkas backup tidak bisa dibaca.") }
            finally { busy = false }
        }
    }

    Text("Pilih file backup (.json) dari HP. Data di file digabung dengan data yang sudah ada; judul yang sama tidak terduplikat.", style = MaterialTheme.typography.bodyLarge, color = Nn.Mu)
    Box(Modifier.height(18.dp))
    BigBtn(NnIcons.get("refresh", 2.2f), "Pilih file backup", !busy) { restore.launch(arrayOf("application/json", "text/plain", "*/*")) }
    result?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = Nn.Tx, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(20.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(20.dp)).padding(16.dp))
    }
}
