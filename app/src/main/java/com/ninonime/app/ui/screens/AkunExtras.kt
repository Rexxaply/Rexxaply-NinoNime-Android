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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Account
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Level
import com.ninonime.app.data.Library
import com.ninonime.app.data.SavedItem
import com.ninonime.app.data.Social
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Kartu profil: foto Ninokuu, nama + lencana DEV/MOD/terverifikasi, rank, sisa EXP, dan bilah progres. Diketuk → halaman Level & Rank. */
@Composable
fun ProfileCard(onOpen: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { Account.refreshProfile() } }
    val p = Account.profile
    val role = p?.role.orEmpty()
    val lv = Level.of(p?.exp ?: 0, role)
    val prog = Level.progress(p?.exp ?: 0, role)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nn.S1).clickable(onClick = onOpen).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LevelAvatar(p, lv.color, lv.lv, 56.dp, Account.displayName)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(Account.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                when (role) {
                    "developer" -> Badge("DEV", Nn.Gold)
                    "moderator" -> Badge("MOD", Color(0xFF6FC3F2))
                }
                if (p?.verified == true) Icon(NnIcons.get("check", 2.8f), "Terverifikasi", tint = Color(0xFF0B1018), modifier = Modifier.size(15.dp).clip(CircleShape).background(Color(0xFF5DD39E)).padding(2.dp))
            }
            Text(
                listOfNotNull(Account.username?.let { "@$it" }, com.ninonime.app.data.Supa.session?.email).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, maxLines = 1,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RankPill(lv.rank, lv.color, Modifier.weight(1f, fill = false))
                Text("Lv ${lv.lv}", style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false)
            }
            if (prog != null) Text("${prog.second - prog.first} EXP lagi", style = MaterialTheme.typography.bodySmall, maxLines = 1)
            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Nn.S2)) {
                Box(Modifier.fillMaxWidth(if (prog == null) 1f else (prog.first.toFloat() / prog.second).coerceIn(.02f, 1f)).height(5.dp).clip(CircleShape).background(lv.color))
            }
        }
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Badge(t: String, c: Color) = Text(
    t, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = c, letterSpacing = .6.sp,
    modifier = Modifier.clip(RoundedCornerShape(5.dp)).border(1.dp, c.copy(alpha = .6f), RoundedCornerShape(5.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
)

private const val BACKUP_KIND = "ninonime-backup"

/**
 * Backup & pulihkan: satu berkas .json berisi Riwayat tontonan, daftar Favorit, dan letak bilah. Memulihkan MENGGABUNG (tidak menimpa):
 * riwayat yang lebih baru menang, favorit yang belum ada disimpan lagi ke akun lewat server.
 */
@Composable
fun BackupSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_LONG).show()

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            try {
                // koleksi diambil segar dari server bila bisa; kalau tidak, pakai yang ada di memori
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
                toast("Cadangan tersimpan: ${fav.size} favorit, ${WatchHistory.entries.size} riwayat.")
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { toast("Gagal menyimpan cadangan.") }
            finally { busy = false }
        }
    }

    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            try {
                val text = ctx.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }
                val o = Json.parseToJsonElement(text) as? JsonObject
                if (o == null || (o["kind"] as? JsonPrimitive)?.content != BACKUP_KIND) { toast("Berkas ini bukan cadangan NinoNime."); return@launch }
                val hist = (o["history"] as? JsonObject)?.let { WatchHistory.importJson(it) } ?: 0
                (o["navPos"] as? JsonPrimitive)?.content?.let { k -> com.ninonime.app.ui.nav.NavPos.entries.firstOrNull { it.key == k }?.let { com.ninonime.app.ui.nav.NavPrefs.set(it) } }
                // favorit: simpan lagi yang belum ada di akun ini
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
                toast("Dipulihkan: $hist riwayat, $added favorit baru" + if (failed > 0) " ($failed gagal)." else ".")
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { toast("Berkas cadangan tidak bisa dibaca.") }
            finally { busy = false }
        }
    }

    Text("DATA & PENYIMPANAN", style = MaterialTheme.typography.labelSmall, color = Nn.Mu, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp), letterSpacing = 1.2.sp)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
        BackupRow("down", "Cadangkan data", "Simpan favorit & riwayat ke berkas .json", !busy) {
            save.launch("ninonime-cadangan-${java.time.LocalDate.now()}.json")
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        BackupRow("refresh", "Pulihkan data", "Gabungkan dari berkas cadangan", !busy) { restore.launch(arrayOf("application/json", "text/plain", "*/*")) }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        var cache by remember { mutableStateOf(com.ninonime.app.data.AnimeApi.cacheSize()) }
        BackupRow("trash", "Bersihkan cache", if (cache <= 0) "Cache kosong" else "±${maxOf(1, cache / 1024)} KB di HP · jadwal & info anime", true) {
            com.ninonime.app.data.AnimeApi.clearCache(); cache = 0; toast("Cache dibersihkan")
        }
    }
    Text("Favorit tersimpan di akunmu (aman walau ganti HP). Riwayat tontonan hanya ada di HP ini, jadi cadangkan sebelum menghapus aplikasi.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp, top = 8.dp))
}

@Composable
private fun BackupRow(icon: String, title: String, sub: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(NnIcons.get(icon, 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(if (enabled) title else "Memproses…", style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
    }
}
