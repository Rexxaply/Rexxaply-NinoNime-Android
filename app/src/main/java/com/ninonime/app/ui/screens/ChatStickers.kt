package com.ninonime.app.ui.screens

import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnTextButton

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ninonime.app.data.Sticker
import com.ninonime.app.data.Stickers
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SHEET = Color(0xFF121826)
private val SCRIM = Color(0x9E03050A)

/**
 * Panel stiker: tab Semua (yang sering kupakai/favorit, urut jumlah pakai) / Populer (semua stiker, urut pemakaian semua pengguna) / Buatanku (+ kotak "Buat"). Ketuk = kirim, tekan lama = lembar opsi.
 * [canCreate] false = tanpa kotak "Buat" (dipakai dari dalam editor). [only] = (id pengguna, nama) → hanya stiker buatan orang itu ("Lihat stiker dari …").
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun StickerPanel(onPick: (Sticker) -> Unit, onClose: () -> Unit, only: Pair<String, String>? = null, canCreate: Boolean = true) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<Sticker>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var more by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var uploading by remember { mutableStateOf(false) }
    // stiker animasi: pilih berkas WebP animasi lalu unggah apa adanya (tanpa editor)
    val pickAnim = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            uploading = true
            try {
                val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    if (com.ninonime.app.data.Media.sizeOf(ctx, uri) > Stickers.MAX_ANIM_BYTES) null
                    else ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }
                val msg = if (bytes == null) "Stiker animasi terlalu besar, maksimal 500 KB." else Stickers.checkAnimated(bytes)
                if (msg != null) com.ninonime.app.ui.common.NnToast.show(msg)
                else { Stickers.create(bytes!!, ""); reload++; com.ninonime.app.ui.common.NnToast.show("Stiker animasi ditambahkan") }
            } catch (e: Exception) { com.ninonime.app.ui.common.NnToast.show(e.message ?: "Gagal mengunggah stiker.") }
            finally { uploading = false }
        }
    }
    // stiker animasi dari video (.mp4) seperti WhatsApp: dipotong & dipadatkan di HP, lalu diunggah
    var videoUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val pickVideo = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { uri -> if (uri != null) videoUri = uri }
    var opt by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var searched by remember { mutableStateOf("") }   // kata yang sedang dipakai mencari (setelah jeda mengetik)
    LaunchedEffect(query) { if (query.trim() != searched) { delay(350); searched = query.trim() } }

    suspend fun page(before: Long?, offset: Int = 0): List<Sticker> = when {
        only != null -> Stickers.byUser(only.first, before)
        tab == 0 -> Stickers.mineUsed()
        tab == 1 -> Stickers.popular(offset, searched)
        else -> Stickers.byUser(null, before)
    }

    LaunchedEffect(tab, reload, if (tab == 1) searched else "") {
        err = null
        try { val l = page(null); items = l; more = tab != 0 && l.size >= 60 }
        catch (e: Exception) { err = e.message ?: "Stiker belum bisa dimuat." }
    }

    // tablet / layar lebar: panel lebih lebar & tinggi, kotak stiker lebih besar (HP tetap 480 dp)
    val cfgW = androidx.compose.ui.platform.LocalConfiguration.current
    val wideSheet = cfgW.screenWidthDp >= 720
    ModalBottomSheet(
        onDismissRequest = onClose, containerColor = SHEET, scrimColor = SCRIM, dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        sheetMaxWidth = if (wideSheet) 760.dp else 640.dp,
    ) {
        Column(Modifier.fillMaxWidth().height(if (wideSheet) maxOf(480f, cfgW.screenHeightDp * 0.68f).dp else 480.dp).navigationBarsPadding().padding(horizontal = 14.dp).padding(top = 16.dp)) {
            if (only != null) Text(
                "Stiker dari ${only.second}", fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
            ) else Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Semua", "Populer", "Buatanku").forEachIndexed { i, label ->
                    val on = tab == i
                    Text(
                        label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else Nn.Mu,
                        modifier = Modifier.clip(CircleShape).background(if (on) Nn.Red else Nn.S1).border(1.dp, if (on) Nn.Red else Nn.Line, CircleShape)
                            .clickable { if (tab != i) { tab = i; items = null } }.padding(horizontal = 15.dp, vertical = 7.dp),
                    )
                }
            }
            if (only == null && tab == 1) NnField(
                "", query, { if (it.length <= 40) query = it }, Modifier.padding(bottom = 10.dp),
                placeholder = "Cari stiker: nama, kata kunci, atau pembuat",
            )
            val l = items
            val mineTab = only == null && tab == 2
            when {
                err != null -> Text(
                    err.orEmpty() + "\nKetuk untuk coba lagi.", color = Nn.RedT, fontSize = 12.5.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(28.dp).clickable { reload++ },
                )
                l == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = if (wideSheet) 100.dp else 76.dp), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (mineTab && canCreate) item(key = "new") {
                        Column(
                            Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Nn.Gold.copy(alpha = 0.08f))
                                .border(1.dp, Nn.Gold.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).clickable { creating = true },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(NnIcons.get("plus", 2.2f), null, tint = Nn.Gold, modifier = Modifier.size(24.dp))
                            Text("Buat", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
                    if (mineTab && canCreate && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) item(key = "anim") {
                        Column(
                            Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Nn.Gold.copy(alpha = 0.08f))
                                .border(1.dp, Nn.Gold.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).clickable(enabled = !uploading) { pickAnim.launch("image/webp") },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(NnIcons.get("plus", 2.2f), null, tint = Nn.Gold, modifier = Modifier.size(24.dp))
                            Text(if (uploading) "Mengunggah…" else "WebP", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
                    if (mineTab && canCreate && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) item(key = "video") {
                        Column(
                            Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Nn.Gold.copy(alpha = 0.08f))
                                .border(1.dp, Nn.Gold.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).clickable(enabled = !uploading) { pickVideo.launch("video/*") },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(NnIcons.get("plus", 2.2f), null, tint = Nn.Gold, modifier = Modifier.size(24.dp))
                            Text(if (uploading) "Mengunggah…" else "Dari video", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
                    items(l, key = { it.key }) { s ->
                        Box(
                            Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Nn.S1)
                                .combinedClickable(onClick = { onPick(s) }, onLongClick = { opt = s.key }).padding(6.dp),
                        ) { AsyncImage(s.url, "Stiker", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    }
                    if (l.isEmpty() && !(mineTab && canCreate)) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            when {
                                only != null -> "Pengguna ini belum membuat stiker."
                                tab == 0 -> "Belum ada stiker yang sering kamu pakai. Kirim stiker dari tab Populer atau Buatanku, nanti muncul di sini."
                                tab == 1 -> if (searched.isNotEmpty()) "Tidak ada stiker untuk \"$searched\". Coba kata lain." else "Belum ada stiker yang dibagikan."
                                else -> "Belum ada stiker. Jadilah yang pertama membuat di tab Buatanku."
                            },
                            fontSize = 12.5.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp, horizontal = 12.dp),
                        )
                    }
                    if (more) item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(6.dp), contentAlignment = Alignment.Center) {
                            if (loadingMore) CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                            else Text(
                                "Muat lagi", color = Nn.Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clip(CircleShape).clickable {
                                    loadingMore = true
                                    scope.launch {
                                        runCatching { page(l.lastOrNull()?.id, l.size) }.onSuccess { next ->
                                            items = l + next.filter { n -> l.none { it.key == n.key } }
                                            more = next.size >= 60
                                        }
                                        loadingMore = false
                                    }
                                }.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                    if (mineTab) item(key = "hint", span = { GridItemSpan(maxLineSpan) }) {
                        Text("Tekan lama stiker untuk favorit atau hapus.", fontSize = 11.sp, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                }
            }
        }
    }
    videoUri?.let { u -> StickerVideoEditor(u, onDone = { videoUri = null; reload++ }, onClose = { videoUri = null }) }
    if (creating) StickerEditor(onDone = { creating = false; reload++ }, onClose = { creating = false })
    opt?.let { key ->
        StickerOptions(key, onSend = { s -> opt = null; onPick(s) }, onViewUser = null, onClose = { changed -> opt = null; if (changed) reload++ })
    }
}

/**
 * Lembar opsi saat stiker diketuk (seperti WhatsApp/Telegram): gambar besar, WATERMARK (hanya di sini, tidak menempel di
 * gambar), pembuat; Tambah/Hapus Favorit, Kirim stiker ini, Lihat stiker dari pembuat, Hapus stiker (milik sendiri).
 * [onClose] menerima true bila favorit/stiker berubah (panel memuat ulang).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StickerOptions(key: String, onSend: (Sticker) -> Unit, onViewUser: ((String, String) -> Unit)?, onClose: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember(key) { mutableStateOf<Sticker?>(null) }
    var loaded by remember(key) { mutableStateOf(false) }
    var changed by remember(key) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var editTags by remember(key) { mutableStateOf<String?>(null) }
    LaunchedEffect(key) {
        info = runCatching { Stickers.info(key) }.getOrNull()
        loaded = true
    }
    ModalBottomSheet(
        onDismissRequest = { onClose(changed) }, containerColor = SHEET, scrimColor = SCRIM, dragHandle = null,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(top = 20.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StickerImage(key, 168)
            val i = info
            if (i != null) {
                Text(i.wm, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
                Text("Dibuat oleh ${if (i.mine) "kamu" else i.owner}", fontSize = 11.5.sp, color = Nn.Mu, modifier = Modifier.padding(top = 2.dp))
                if (i.tags.isNotBlank()) Text(i.tags, fontSize = 11.5.sp, color = Nn.Soft, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
            }
            Spacer(Modifier.height(16.dp))
            when {
                !loaded -> CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                i == null -> Text("Stiker ini sudah dihapus pembuatnya.", fontSize = 12.5.sp, color = Nn.Mu, modifier = Modifier.padding(bottom = 8.dp))
                else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OptRow(if (i.fav) "heartF" else "heart", if (i.fav) "Hapus dari Favorit" else "Tambah ke Favorit", if (i.fav) Nn.RedT else Nn.Tx) {
                        if (busy) return@OptRow
                        busy = true
                        scope.launch {
                            val e = runCatching { Stickers.setFav(key, !i.fav) }.getOrElse { it.message ?: "Gagal, coba lagi." }
                            if (e != null) com.ninonime.app.ui.common.NnToast.show(e)
                            else { info = i.copy(fav = !i.fav); changed = true }
                            busy = false
                        }
                    }
                    OptRow("send", "Kirim stiker ini", Nn.Tx) { onSend(i) }
                    if (onViewUser != null && !i.mine && i.uid.isNotEmpty()) OptRow("user", "Lihat stiker dari ${i.owner}", Nn.Tx) { onViewUser(i.uid, i.owner) }
                    if (i.mine) OptRow("tag", if (i.tags.isBlank()) "Tambah kata kunci" else "Ubah kata kunci", Nn.Tx) { editTags = i.tags }
                    if (i.mine) OptRow("trash", "Hapus stiker", Nn.RedT) {
                        if (busy) return@OptRow
                        busy = true
                        scope.launch {
                            runCatching { Stickers.delete(key) }
                                .onSuccess { com.ninonime.app.ui.common.NnToast.show("Stiker dihapus"); onClose(true) }
                                .onFailure { com.ninonime.app.ui.common.NnToast.show(it.message ?: "Gagal menghapus.") }
                            busy = false
                        }
                    }
                }
            }
        }
    }
    editTags?.let { t ->
        NnAlert(
            onDismissRequest = { editTags = null }, containerColor = Nn.S2,
            title = { Text("Kata kunci stiker", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { NnField("", t, { if (it.length <= 80) editTags = it }, placeholder = "mis. Nino") },
            confirmButton = {
                NnTextButton({
                    val v = t.trim(); editTags = null
                    scope.launch {
                        val e = runCatching { Stickers.setTags(key, v) }.getOrElse { it.message ?: "Gagal, coba lagi." }
                        if (e != null) com.ninonime.app.ui.common.NnToast.show(e)
                        else { info = info?.copy(tags = v); changed = true; com.ninonime.app.ui.common.NnToast.show("Kata kunci disimpan") }
                    }
                }) { Text("Simpan") }
            },
            dismissButton = { NnTextButton({ editTags = null }) { Text("Batal") } },
        )
    }
}

@Composable
private fun OptRow(icon: String, label: String, tint: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(19.dp))
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
