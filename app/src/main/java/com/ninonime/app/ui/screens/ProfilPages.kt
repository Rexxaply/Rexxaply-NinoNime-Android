package com.ninonime.app.ui.screens

import com.ninonime.app.data.NameLooks
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnTextButton

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Level
import com.ninonime.app.data.ProfilEdit
import com.ninonime.app.data.ShopFrame
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

/** Bagian atas halaman Akun: foto profil berbingkai, ganti/hapus foto, ganti username, dan jalan masuk ke toko bingkai. */
@Composable
internal fun ProfilSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var askName by remember { mutableStateOf(false) }
    var askDisplay by remember { mutableStateOf(false) }
    var askStyle by remember { mutableStateOf(false) }
    val p = Account.profile
    val lv = Level.of(p?.exp ?: 0, p?.role.orEmpty())
    fun toast(s: String) = com.ninonime.app.ui.common.NnToast.show(s)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { busy = true; scope.launch { try { ProfilEdit.setAvatar(ctx, uri); toast("Foto profil diganti") } catch (e: Exception) { toast(e.message ?: "Gagal mengganti foto.") }; busy = false } }
    }
    LaunchedEffect(Unit) { runCatching { Wallet.refresh() } }
    var topId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { Wallet.topupCode() }.onSuccess { topId = it } }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(contentAlignment = Alignment.Center) {
            LevelAvatar(p, lv.color, lv.lv, 96.dp, Account.displayName)
            if (busy) CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
        }
        MaterialTheme.typography.titleMedium.let { NameText(Account.displayName, NameLooks.mine, it.fontSize.value, Nn.Tx, weight = it.fontWeight ?: FontWeight.Bold, style = it) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DevBtn(if (p?.avatar != null) "Ganti foto" else "Pilih foto", Nn.Gold) { if (!busy) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            if (p?.avatar != null) DevBtn("Hapus foto", Nn.RedT) {
                if (!busy) { busy = true; scope.launch { try { ProfilEdit.removeAvatar(); toast("Foto dihapus") } catch (e: Exception) { toast(e.message ?: "Gagal.") }; busy = false } }
            }
        }
        Text("Foto dipotong persegi dan dipakai juga di Ninokuu. Maks 10 MB.", style = MaterialTheme.typography.bodySmall)
    }
    Spacer10()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1)) {
        ProfRow("user", "Username", Account.username?.let { "@$it" } ?: "Belum ada", "Ubah") { askName = true }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        ProfRow("user", "Nama tampilan", Account.nnName ?: "Belum diatur · tampil: ${Account.displayName}", "Ubah") { askDisplay = true }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        ProfRow("sparkle", "Gaya nama", NameLooks.mine?.let { "${it.font.title} · ${it.fx.title}" } ?: "Huruf, warna, dan efek", "Atur") { askStyle = true }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        ProfRow("copy", "UID", topId ?: "Memuat…", "Salin") {
            topId?.let { id ->
                (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("ID top up", id))
                toast("UID disalin")
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        ProfRow("star", "Store", "Beli bingkai & gaya chat · ${Wallet.coins} koin", "Buka") { AkunStore.page = "store" }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        ProfRow("star", "Bingkai avatar", "Custom avatar · " + frameLabel(), "Atur") { AkunStore.page = "frame" }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        ProfRow("star", "Tampilan chat", "Custom chat · bubble · label rank", "Atur") { AkunStore.page = "style" }
    }
    Text(
        "Koin didapat dari bonus harian, menonton, chat, dan komentar. Tukar di Store dengan bingkai avatar dan gaya chat.",
        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp, top = 8.dp),
    )
    if (askStyle) NameStyleSheet { askStyle = false }
    if (askName) UsernameDialog(onDone = { askName = false })
    if (askDisplay) DisplayNameDialog(onDone = { askDisplay = false })
}

private fun frameLabel(): String = if (Wallet.frame == "rank") "Bingkai rank" else if (Wallet.frame.startsWith("rank:")) "Bingkai " + (com.ninonime.app.data.Level.ladder.getOrNull(effTier(Wallet.frame, 0))?.name ?: "rank") else Wallet.shop.firstOrNull { it.id == Wallet.frame }?.name ?: "Bingkai rank"

@Composable
private fun Spacer10() = Box(Modifier.height(10.dp))

@Composable
private fun ProfRow(icon: String, title: String, sub: String, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        androidx.compose.material3.Icon(com.ninonime.app.ui.theme.NnIcons.get(icon, 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall); Text(sub, style = MaterialTheme.typography.bodySmall) }
        Text(action, color = Nn.Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun UsernameDialog(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var v by remember { mutableStateOf(Account.username.orEmpty()) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    NnAlert(
        onDismissRequest = { if (!busy) onDone() }, containerColor = Nn.S2,
        title = { Text("Ganti username", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NnField("", v, { v = Account.cleanUsername(it); err = null }, placeholder = "username", leading = "@")
                Text(err ?: "3–20 karakter: huruf kecil, angka, titik, atau garis bawah, diawali huruf. Dipakai untuk masuk dan tag @, dan hanya bisa diganti sekali tiap 7 hari. Nama yang dilihat orang lain ada di Nama tampilan.",
                    style = MaterialTheme.typography.bodySmall, color = if (err != null) Nn.RedT else Nn.Mu)
            }
        },
        dismissButton = { NnTextButton({ if (!busy) onDone() }) { Text("Batal") } },
        confirmButton = {
            NnTextButton({
                if (!Account.USER_RE.matches(v)) { err = "Format username belum sesuai."; return@NnTextButton }
                busy = true
                scope.launch {
                    try { ProfilEdit.changeUsername(v); com.ninonime.app.ui.common.NnToast.show("Username diganti"); onDone() }
                    catch (e: Exception) { err = e.message ?: "Gagal mengganti username."; busy = false }
                }
            }) { Text(if (busy) "Menyimpan…" else "Simpan") }
        },
    )
}

/** Nama tampilan NinoNime: boleh huruf besar, spasi, emoji (2–24 karakter). Kosongkan untuk kembali ke nama Ninokuu / username. */
@Composable
private fun DisplayNameDialog(onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var v by remember { mutableStateOf(Account.nnName.orEmpty()) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    NnAlert(
        onDismissRequest = { if (!busy) onDone() }, containerColor = Nn.S2,
        title = { Text("Nama tampilan", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NnField("", v, { v = it.replace('\n', ' ').replace("@", "").take(24); err = null }, placeholder = Account.username ?: "nama tampilan")
                Text(err ?: "2–24 karakter, boleh huruf besar dan spasi. Nama ini yang dilihat orang lain di chat, komentar, dan notifikasi. Kosongkan untuk memakai nama Ninokuu atau username.",
                    style = MaterialTheme.typography.bodySmall, color = if (err != null) Nn.RedT else Nn.Mu)
            }
        },
        dismissButton = { NnTextButton({ if (!busy) onDone() }) { Text("Batal") } },
        confirmButton = {
            NnTextButton({
                val t = v.trim()
                if (t.isNotEmpty() && t.length < 2) { err = "Nama tampilan minimal 2 karakter."; return@NnTextButton }
                busy = true
                scope.launch {
                    try { ProfilEdit.changeDisplayName(t); com.ninonime.app.ui.common.NnToast.show("Nama tampilan disimpan"); onDone() }
                    catch (e: Exception) { err = e.message ?: "Gagal menyimpan nama tampilan."; busy = false }
                }
            }) { Text(if (busy) "Menyimpan…" else "Simpan") }
        },
    )
}

/** Halaman Bingkai: koin, bonus harian, bingkai rank, dan toko (beli pakai koin / khusus pendukung Trakteer). */
@Composable
internal fun FramePage() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busyId by remember { mutableStateOf<String?>(null) }
    val p = Account.profile
    val lv = Level.of(p?.exp ?: 0, p?.role.orEmpty())
    fun toast(s: String) = com.ninonime.app.ui.common.NnToast.show(s)
    fun act(id: String, f: suspend () -> String) { if (busyId != null) return; busyId = id; scope.launch { try { toast(f()) } catch (e: Exception) { toast(e.message ?: "Gagal.") }; busyId = null } }
    LaunchedEffect(Unit) { runCatching { Wallet.refresh() } }

    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text("${Wallet.coins} koin", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Gold)
            Text("Dapat dari bonus harian, chat (+1), dan komentar (+3), dengan batas harian.", style = MaterialTheme.typography.bodySmall)
        }
        DevBtn(if (Wallet.dailyReady) "Ambil +20" else "Sudah diambil", if (Wallet.dailyReady) Nn.Gold else Nn.Mu) { if (Wallet.dailyReady) act("daily") { Wallet.daily() } }
    }
    DevHead("Bingkai kamu")
    FrameTile("rank", "Bingkai rank", "Otomatis mengikuti rank-mu (${lv.rank})", lv.color, lv.lv, Wallet.frame == "rank", true, null, busyId == "rank") { act("rank") { Wallet.use("rank") } }
    // bingkai rank yang sudah terlewat (dan rank sekarang) bisa dipilih bebas
    val tierNow = Frames.tierOf(lv.lv)
    val steps = com.ninonime.app.data.Level.ladder
    if (tierNow > 0) {
        DevHead("Bingkai rank terlewat")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (i in tierNow downTo 0) {
                val id = "rank:${i + 1}"
                FrameTile(id, steps[i].name, if (i == tierNow) "Rank kamu sekarang" else "Sudah kamu lewati", steps[i].color, steps[i].from, Wallet.frame == id, true, null, busyId == id) { act(id) { Wallet.use(id) } }
            }
        }
    }
    DevHead("Toko bingkai")
    if (Wallet.shop.isEmpty()) Text("Memuat toko…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(4.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Wallet.shop.forEach { f -> ShopTile(f, lv.color, lv.lv, busyId == f.id) { act(f.id) { if (f.id in Wallet.owned) Wallet.use(f.id) else Wallet.buy(f.id) } } }
    }
    Text("Bingkai bertanda Trakteer tidak dijual dengan koin. Kirim dukungan lewat kartu Traktir NinoNime, lalu developer mengaktifkannya untuk akunmu.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, top = 12.dp))
}

@Composable
internal fun ShopTile(f: ShopFrame, rankColor: androidx.compose.ui.graphics.Color, lv: Int, busy: Boolean, onClick: () -> Unit) {
    val owned = f.id in Wallet.owned
    val using = Wallet.frame == f.id
    val sub = if (f.premium) (if (owned) "Pendukung Trakteer" else "Khusus pendukung Trakteer") else "${f.price} koin"
    FrameTile(f.id, f.name, sub, rankColor, lv, using, owned || false, f.price.takeIf { !f.premium && !owned }, busy, locked = f.premium && !owned, onClick = onClick)
}

@Composable
private fun FrameTile(
    id: String, name: String, sub: String, rankColor: androidx.compose.ui.graphics.Color, lv: Int, using: Boolean, owned: Boolean, price: Int?, busy: Boolean,
    locked: Boolean = false, onClick: () -> Unit,
) {
    FxWhenVisible {
    val p = Account.profile
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.padding(frameMargin(id, Frames.tierOf(lv), 56.dp)).size(64.dp).frameRing(id, rankColor, Frames.tierOf(lv)).padding(4.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(56.dp).clip(CircleShape).background(Nn.S2), contentAlignment = Alignment.Center) {
                val ini = (p?.name?.takeIf { it.isNotBlank() } ?: Account.displayName).take(1).uppercase().ifEmpty { "?" }
                Text(ini, color = Nn.Gold, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                p?.avatar?.let { com.ninonime.app.ui.common.AvatarImage(it, Modifier.fillMaxWidth().height(56.dp)) }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = if (locked) Nn.Gold else Nn.Mu)
        }
        when {
            using -> Text("Dipakai", color = Nn.Ok, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            locked -> {}
            busy -> CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            owned -> DevBtn("Pakai", Nn.Gold, onClick)
            price != null -> DevBtn("Beli · $price", if (Wallet.coins >= price) Nn.Gold else Nn.Mu, onClick)
        }
    }
    }
}
