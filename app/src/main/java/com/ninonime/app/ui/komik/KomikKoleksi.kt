package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.data.Supa
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.komik.KomikLibItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikTime
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/* Koleksi & Riwayat Mode Baca: tampilan mengikuti Favorit di web Ninokuu (fav.js + app.css). */

private const val ALL = "all"
private const val NEW = "new"
private val SORTS = listOf("update" to "Update terbaru", "read" to "Terakhir dibaca", "added" to "Terakhir ditambah", "az" to "Judul A-Z", "za" to "Judul Z-A")

private fun srcColor(id: String) = when (id) {
    "komiku" -> Color(0xFFFF6B70); "kiryuu" -> Color(0xFF5AA9FF); "shinigami" -> Color(0xFFB08AFF)
    "westmanga" -> Color(0xFF5DD39E); "bacakomik" -> Color(0xFFF2B33D); else -> Nn.Mu
}
private fun num(s: String?): Double? = s?.trim()?.toDoubleOrNull()
private fun fmtCh(s: String): String = s.toDoubleOrNull()?.let { if (it == Math.floor(it) && it < 1e9) it.toLong().toString() else s } ?: s

/** Pesan tengah layar: belum masuk / kosong / galat. */
@Composable
private fun Hint(icon: String, title: String, body: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().padding(top = 56.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get(icon, 2f), null, tint = Nn.Mu, modifier = Modifier.size(26.dp))
        }
        Text(title, color = Nn.Tx, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
        Text(body, color = Nn.Mu, fontSize = 12.5.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        if (action != null) Box(
            Modifier.padding(top = 18.dp).clip(CircleShape).background(Nn.Red).clickable(remember { MutableInteractionSource() }, null, onClick = onAction).padding(horizontal = 22.dp, vertical = 10.dp),
        ) { Text(action, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxSize().padding(top = 64.dp), contentAlignment = Alignment.TopCenter) { CircularProgressIndicator(color = Nn.Red, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp)) }
}

/** Memuat akun sekali; true bila layar boleh menampilkan isi (sudah masuk & data ada). */
@Composable
private fun gate(kind: String): Boolean {
    LaunchedEffect(Supa.session?.userId) { KomikLibrary.readPrefs(); KomikLibrary.refresh() }
    val ic = if (kind == "Koleksi") "heart" else "clock"
    if (Supa.session == null) { Hint(ic, "Masuk untuk melihat $kind", "$kind tersimpan di akunmu dan sama dengan web Ninokuu."); return false }
    if (!KomikLibrary.loaded) {
        val err = KomikLibrary.error
        if (err != null) { val sc = rememberCoroutineScope(); Hint(ic, "Gagal memuat $kind", err, "Coba lagi") { sc.launch { KomikLibrary.refresh(true) } } }
        else Loading()
        return false
    }
    return true
}

/** Kolom cari Ninokuu (Pencarian dan Favorit): garisnya menyala selama aktif, dan padam bersama kursornya begitu keyboard ditutup. [typing] = judul contoh yang diketik bergantian di [hint]. */
@Composable
internal fun SearchBox(
    value: String, hint: String, modifier: Modifier = Modifier, typing: List<String> = emptyList(), onSearch: (() -> Unit)? = null,
    onFocus: (Boolean) -> Unit = {}, onChange: (String) -> Unit,
) {
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    com.ninonime.app.ui.common.ReleaseFocusWithKeyboard(focused)
    val curA by androidx.compose.animation.core.animateFloatAsState(if (focused) 1f else 0f, androidx.compose.animation.core.tween(280), label = "cursorA")
    val bd by androidx.compose.animation.animateColorAsState(if (focused) Nn.Red.copy(alpha = 0.55f) else Nn.Line, androidx.compose.animation.core.tween(220), label = "searchBd")
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, bd, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(NnIcons.get("search", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
        // rata tengah: tinggi baris tulisan bayangan dan ketikannya berbeda, jadi rata atas membuat ketikannya naik turun saat bayangannya hilang
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            val hintA by androidx.compose.animation.core.animateFloatAsState(if (value.isNotEmpty()) 0f else if (focused) 0.45f else 1f, androidx.compose.animation.core.tween(260), label = "hintA")
            if (hintA > 0.01f) com.ninonime.app.ui.common.TypingHint(typing, hint, typing = !focused && value.isEmpty(), androidx.compose.material3.LocalTextStyle.current.copy(color = Nn.Mu.copy(alpha = Nn.Mu.alpha * hintA), fontSize = 14.sp), Modifier.padding(start = 2.dp))
            BasicTextField(
                value, onChange, singleLine = true, textStyle = TextStyle(color = Nn.Tx, fontSize = 14.sp),
                cursorBrush = SolidColor(Nn.Red.copy(alpha = curA)),
                keyboardOptions = if (onSearch == null) androidx.compose.foundation.text.KeyboardOptions.Default else androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = if (onSearch == null) androidx.compose.foundation.text.KeyboardActions.Default else androidx.compose.foundation.text.KeyboardActions(onSearch = { onSearch(); focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused; onFocus(it.isFocused) },
            )
        }
        // tombol hapus: muncul (pudar + membesar dengan pegas) begitu ada 1 huruf
        androidx.compose.animation.AnimatedVisibility(
            value.isNotEmpty(),
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(0.65f, 500f), initialScale = 0.4f),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)) + androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(120), targetScale = 0.4f),
        ) {
            Box(
                Modifier.size(24.dp).clip(CircleShape).background(Nn.S2).clickable(remember { MutableInteractionSource() }, null) { onChange("") },
                contentAlignment = Alignment.Center,
            ) { Icon(NnIcons.get("x", 2.4f), "Hapus", tint = Nn.Mu, modifier = Modifier.size(12.dp)) }
        }
    }
}

@Composable
private fun SqBtn(icon: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)).clickable(remember { MutableInteractionSource() }, null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(NnIcons.get(icon, 2f), null, tint = Nn.Tx, modifier = Modifier.size(19.dp)) }
}

/**
 * Chip filter ala web (terpilih = putih berteks gelap) dengan kapsul penanda yang meregang & menyusut (morph) dari chip lama ke chip baru.
 * Tiga lapis supaya tidak ada warna abu-abu saat kapsul melintas: (1) latar chip gelap + bingkai, (2) kapsul putih, (3) teks di atasnya
 * (warna teks mengikuti seberapa banyak chip tertutup kapsul). Semuanya di wadah yang ikut tergulir.
 */
@Composable
private fun FilterChips(items: List<Triple<String, String, Boolean>>, cur: String, onPick: (String) -> Unit) {
    val track = rememberMorphTrack()
    val sel = items.indexOfFirst { it.first == cur }.coerceAtLeast(0)
    val white = Color(0xFFF2F4F8); val ink = Color(0xFF10151F)
    @Composable
    fun Content(i: Int, label: String, folder: Boolean, ghost: Boolean) {
        val c = if (ghost) 0f else track.cover(i)
        val fg = if (ghost) Color.Transparent else androidx.compose.ui.graphics.lerp(Nn.Tx, ink, c)
        if (folder) Icon(KomikIcons.get("folder"), null, tint = if (ghost) Color.Transparent else androidx.compose.ui.graphics.lerp(Nn.Mu, ink, c), modifier = Modifier.size(14.dp))
        Text(label, color = fg, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        // (1) latar & bingkai chip; ukuran tiap chip dicatat untuk kapsul
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEachIndexed { i, (_, label, folder) ->
                Row(
                    Modifier.track(track, i).height(38.dp).clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) { Content(i, label, folder, ghost = true) }
            }
        }
        // (2) kapsul putih yang bergerak
        MorphPill(track, sel, white, 19.dp, Modifier.height(38.dp))
        // (3) teks (dan sentuhan) di atas kapsul
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEachIndexed { i, (id, label, folder) ->
                Row(
                    Modifier.height(38.dp).clip(CircleShape).clickable(remember { MutableInteractionSource() }, null) { onPick(id) }.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) { Content(i, label, folder, ghost = false) }
            }
        }
    }
}


private fun isFresh(l: com.ninonime.app.data.komik.KomikLatest?): Boolean = com.ninonime.app.data.komik.KomikFresh.isNew(l, System.currentTimeMillis())

private fun typeLabel(t: String) = typeName(t)

/** Ukuran huruf yang tidak ikut skala huruf sistem (dp → sp setara), untuk lencana kecil di atas sampul. */
@Composable
private fun fixedSp(v: Float): androidx.compose.ui.unit.TextUnit = (v / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp

private fun keyOf(src: String, id: String) = "$src|$id"
private fun pairOf(k: String) = k.substringBefore('|') to k.substringAfter('|')

/** Dialog bergaya aplikasi: judul, isi bebas, tombol Batal + aksi. */
@Composable
private fun NkDialog(title: String, confirm: String, danger: Boolean = false, enabled: Boolean = true, onDismiss: () -> Unit, onConfirm: () -> Unit, body: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Nn.S1, shape = RoundedCornerShape(20.dp),
        title = { Text(title, color = Nn.Tx, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold) },
        text = body,
        confirmButton = { Text(confirm, color = if (!enabled) Nn.Mu else if (danger) Nn.RedT else Nn.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled, onClick = onConfirm).padding(horizontal = 12.dp, vertical = 8.dp)) },
        dismissButton = { Text("Batal", color = Nn.Mu, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 8.dp)) },
    )
}

@Composable
private fun DlgText(t: String) { Text(t, color = Nn.Soft, fontSize = 13.5.sp, lineHeight = 19.sp) }

/** Kolom ketik nama rak (maks. 30 huruf). */
@Composable
private fun NameField(value: String, hint: String, onChange: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(12.dp)).background(Nn.S2).border(1.dp, Nn.Line, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Text(hint, color = Nn.Mu, fontSize = 14.sp)
        BasicTextField(value, { if (it.length <= 30) onChange(it) }, singleLine = true, textStyle = TextStyle(color = Nn.Tx, fontSize = 14.sp), cursorBrush = SolidColor(Nn.Red), modifier = Modifier.fillMaxWidth())
    }
}

/**
 * Dock aksi yang MELAYANG di atas bilah bawah saat mode pilih: tetap terjangkau walau daftar sudah digulir jauh.
 * Isi: batal (✕), jumlah terpilih, lalu aksi (Semua / Rak / Hapus).
 */
@Composable
private fun BoxScope.SelectDock(visible: Boolean, n: Int, onCancel: () -> Unit, actions: @Composable () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(
        visible, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 98.dp, start = 14.dp, end = 14.dp),
        enter = androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(.82f, 420f)) { it } + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(140)),
        exit = androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(160)) { it } + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)),
    ) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).shadow(14.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)).background(Color(0xF2182131)).border(1.dp, Nn.Line, RoundedCornerShape(28.dp)).padding(start = 6.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(42.dp).clip(CircleShape).clickable(remember { MutableInteractionSource() }, null, onClick = onCancel), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("x", 2.2f), null, tint = Nn.Tx, modifier = Modifier.size(19.dp))
            }
            Text("$n dipilih", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.weight(1f))
            actions()
        }
    }
}

@Composable
private fun BarAct(icon: String, label: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.height(36.dp).clip(CircleShape).background(if (danger) Color(0x33E5484D) else Nn.S2).clickable(remember { MutableInteractionSource() }, null, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon == "folder") Icon(KomikIcons.get("folder"), null, tint = if (danger) Nn.RedT else Nn.Tx, modifier = Modifier.size(14.dp))
        else Icon(NnIcons.get(icon, 2f), null, tint = if (danger) Nn.RedT else Nn.Tx, modifier = Modifier.size(14.dp))
        Text(label, color = if (danger) Nn.RedT else Nn.Tx, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
    }
}

private fun fail(e: Throwable) = NnToast.show(e.message ?: "Gagal. Coba lagi.")

/** Tergulir = sudah lewat beberapa piksel dari paling atas (dasar untuk melebarkan kolom pencarian). */
internal fun LazyListState.isScrolledDown() = firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 8
internal fun LazyGridState.isScrolledDown() = firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 8

/**
 * Kolom pencarian Favorit yang menempel di bawah tab Koleksi | Riwayat | Unduhan.
 * Di paling atas ukurannya mengikuti tab (Koleksi berbagi baris dengan tombol urut & tampilan, Riwayat/Unduhan penuh);
 * begitu daftar tergulir ia melebar (morph pegas) selebar tab dan tombol urut & tampilan memudar. Lebar yang sama
 * antar tab (mode tergulir) tidak beranimasi, hanya isinya yang berganti. Selama mengetik lebarnya juga penuh.
 */
@Composable
internal fun FavSearchBar(sub: String, scrolled: Boolean, q: String, hint: String, onQ: (String) -> Unit) {
    var sortOpen by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    val showBtns = sub == "koleksi" && !scrolled && !writing
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(48.dp)) {
        val full = maxWidth
        val w by androidx.compose.animation.core.animateDpAsState(if (showBtns) full - 112.dp else full, androidx.compose.animation.core.spring(1f, 170f), label = "favSearchW")
        val a by androidx.compose.animation.core.animateFloatAsState(if (showBtns) 1f else 0f, androidx.compose.animation.core.spring(1f, 220f), label = "favSearchBtn")
        // tombol urut & tampilan di kanan; memudar + mengecil saat kolom pencarian melebar menutupinya
        Row(Modifier.align(Alignment.CenterEnd).graphicsLayer { alpha = a; scaleX = 0.8f + 0.2f * a; scaleY = 0.8f + 0.2f * a }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                if (a > 0.01f) {
                    Box {
                        SqBtn("sort") { if (showBtns) sortOpen = true }
                        androidx.compose.material3.DropdownMenu(sortOpen, { sortOpen = false }, containerColor = Nn.S2) {
                            SORTS.forEach { (k, n) ->
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text(n, color = if (k == KomikLibrary.sort) Nn.Gold else Nn.Tx, fontSize = 13.5.sp, fontWeight = if (k == KomikLibrary.sort) FontWeight.Bold else FontWeight.Medium) },
                                    onClick = { KomikLibrary.chooseSort(k); sortOpen = false },
                                )
                            }
                        }
                    }
                }
            }
            Box {
                if (a > 0.01f) SqBtn(if (KomikLibrary.grid) "list" else "grid") { if (showBtns) KomikLibrary.chooseGrid(!KomikLibrary.grid) }
            }
        }
        SearchBox(q, hint, Modifier.width(w).align(Alignment.CenterStart), onFocus = { writing = it }, onChange = onQ)
    }
}


// ============================================================ Koleksi

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun KoleksiPane(q: String, gridState: LazyGridState, listState: LazyListState, onOpen: (String, String) -> Unit, onRead: (String, String, String, Int) -> Unit = { _, _, _, _ -> }) {
    if (!gate("Koleksi")) return
    val all = KomikLibrary.lib
    // Cek chapter baru otomatis selama Koleksi terlihat dan aplikasi di depan (saat dibuka/kembali, lalu tiap 3 menit; per komik tetap dibatasi
    // KomikLibrary.CHECK_MS). Urutan "Update terbaru" ikut naik sendiri karena KomikLibrary.latest adalah state; tidak perlu ketuk komik dulu.
    val lifeOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(all.size, lifeOwner) {
        lifeOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) { KomikLibrary.refreshLatest(); kotlinx.coroutines.delay(180_000L) }
        }
    }
    if (all.isEmpty()) { Hint("heart", "Koleksi masih kosong", "Ketuk ikon hati di halaman komik untuk menyimpannya di sini."); return }

    val sc = rememberCoroutineScope()
    var filter by remember { mutableStateOf(KomikFavState.filter) }
    androidx.compose.runtime.LaunchedEffect(filter) { KomikFavState.filter = filter }
    var sel by remember { mutableStateOf(setOf<String>()) }
    var moveDlg by remember { mutableStateOf(false) }
    var newShelf by remember { mutableStateOf("") }
    var delDlg by remember { mutableStateOf(false) }
    var renameDlg by remember { mutableStateOf(false) }
    var renameTo by remember { mutableStateOf("") }
    var shelfDelDlg by remember { mutableStateOf(false) }
    val selecting = sel.isNotEmpty()
    BackHandler(selecting) { sel = emptySet() }
    val latest = KomikLibrary.latest
    val hist = KomikLibrary.hist
    fun key(m: KomikLibItem) = keyOf(m.src, m.id)
    val readOf = { m: KomikLibItem -> hist.firstOrNull { it.src == m.src && it.id == m.id } }
    val shelves = all.map { it.shelf }.filter { it.isNotBlank() }.distinct().sorted()
    if (filter.startsWith("r:") && filter.removePrefix("r:") !in shelves) filter = ALL
    val shelfOn = if (filter.startsWith("r:")) filter.removePrefix("r:") else ""

    val tsOf = { s: String? -> s?.let { KomikTime.epochMs(it) } ?: 0L }
    val byTitle = Comparator<KomikLibItem> { a, b -> a.title.compareTo(b.title, ignoreCase = true) }
    val sorted = when (KomikLibrary.sort) {
        "read" -> all.sortedByDescending { tsOf(readOf(it)?.readAt) }
        "added" -> all.sortedByDescending { tsOf(it.addedAt) }
        "az" -> all.sortedWith(byTitle)
        "za" -> all.sortedWith(byTitle.reversed())
        else -> com.ninonime.app.data.komik.KomikFresh.order(all, { latest[key(it)] }, { it.addedAt }, { it.title })
    }
    val shown = sorted.filter { m ->
        (q.isBlank() || m.title.contains(q.trim(), ignoreCase = true)) &&
            when {
                filter == ALL -> true
                filter == NEW -> isFresh(latest[key(m)])
                filter.startsWith("r:") -> m.shelf == shelfOn
                else -> latest[key(m)]?.type.equals(filter, ignoreCase = true)
            }
    }.distinctBy(::key)      // kunci kartu = komiknya sendiri (bukan urutannya), supaya kartu yang berpindah tempat ikut beranimasi
    val sortName = SORTS.firstOrNull { it.first == KomikLibrary.sort }?.second ?: SORTS[0].second
    fun toggle(m: KomikLibItem) { val k = key(m); sel = if (k in sel) sel - k else sel + k }

    @Composable
    fun Head() {
        Column(Modifier.animateContentSize(androidx.compose.animation.core.spring(1f, 520f)), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FilterChips(
                buildList {
                    add(Triple(ALL, "Semua", false)); add(Triple(NEW, "New update", false))
                    shelves.forEach { add(Triple("r:$it", it, true)) }
                    add(Triple("manga", "Manga", false)); add(Triple("manhwa", "Manhwa", false)); add(Triple("manhua", "Manhua", false))
                },
                filter,
            ) { filter = it }
            if (shelfOn.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(buildAnnotatedString { append("Rak "); withStyle(SpanStyle(color = Nn.Tx, fontWeight = FontWeight.Bold)) { append(shelfOn) }; append(" · ${shown.size} judul") }, color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1)
                Text("Ubah nama", color = Nn.RedT, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { renameTo = shelfOn; renameDlg = true })
                Text("Hapus rak", color = Nn.RedT, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { shelfDelDlg = true })
            } else Text("${shown.size} dari ${all.size} judul · $sortName · tersinkron", color = Nn.Mu, fontSize = 12.sp)
        }
    }

    val showTop by remember(KomikLibrary.grid, gridState, listState) {
        androidx.compose.runtime.derivedStateOf {
            (if (KomikLibrary.grid) gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex) > 2
        }
    }
    var pulling by remember { mutableStateOf(false) }
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = pulling,
        onRefresh = { sc.launch { pulling = true; try { if (!KomikLibrary.pullRefresh()) NnToast.show("Koleksi baru saja diperbarui. Tunggu sebentar, ya.") } finally { pulling = false } } },
        modifier = Modifier.fillMaxSize(),
    ) {
    Box(Modifier.fillMaxSize()) {
    // ganti tampilan kartu dan daftar: pudar singkat (posisi gulir masing-masing tetap)
    androidx.compose.animation.AnimatedContent(
        KomikLibrary.grid, Modifier.fillMaxSize(),
        transitionSpec = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, 60)) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)) },
        label = "favView",
    ) { grid -> if (grid) {
        LazyVerticalGrid(
            GridCells.Fixed(komikCols()), Modifier.fillMaxSize(), state = gridState,
            contentPadding = PaddingValues(top = 12.dp, bottom = 130.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "head") { Head() }
            if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "empty") { Box(Modifier.animateItem()) { Empty() } }
            items(shown, key = ::key, contentType = { "komik" }) { m -> Box(Modifier.animateItem()) { LibCard(m, latest[key(m)], readOf(m), key(m) in sel, selecting, { if (selecting) toggle(m) else onOpen(m.src, m.id) }) { toggle(m) } } }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(top = 12.dp, bottom = 130.dp)) {
            item(key = "head") { Box(Modifier.padding(bottom = 6.dp)) { Head() } }
            if (shown.isEmpty()) item(key = "empty") { Box(Modifier.animateItem()) { Empty() } }
            items(shown, key = ::key, contentType = { "komik" }) { m -> Box(Modifier.animateItem()) { LibRow(m, latest[key(m)], readOf(m), key(m) in sel, selecting, { if (selecting) toggle(m) else onOpen(m.src, m.id) }, { toggle(m) }) { r -> onRead(m.src, m.id, r?.chapter.orEmpty(), r?.page ?: 1) } } }
        }
    } }
    com.ninonime.app.ui.common.ScrollTopButton(
        visible = showTop && !selecting,
        onClick = { sc.launch { if (KomikLibrary.grid) gridState.animateScrollToItem(0) else listState.animateScrollToItem(0) } },
        modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(bottom = 98.dp),
    )
    SelectDock(selecting, sel.size, { sel = emptySet() }) {
        BarAct("check", "Semua") { sel = shown.map { key(it) }.toSet() }
        BarAct("folder", "Rak") { newShelf = ""; moveDlg = true }
        BarAct("trash", "Hapus", danger = true) { delDlg = true }
    }
    }
    }

    if (moveDlg) {
        val trimmed = newShelf.trim()
        NkDialog("Pindahkan ke rak", if (trimmed.isEmpty()) "Pilih rak" else "Buat & pindah", enabled = trimmed.isNotEmpty(), onDismiss = { moveDlg = false },
            onConfirm = {
                val keys = sel.map { pairOf(it) }; moveDlg = false; sel = emptySet()
                sc.launch { runCatching { KomikLibrary.setShelf(keys, trimmed) }.onSuccess { NnToast.show("Dipindah ke rak $trimmed") }.onFailure(::fail) }
            }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                shelves.forEach { s ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S2).clickable {
                        val keys = sel.map { pairOf(it) }; moveDlg = false; sel = emptySet()
                        sc.launch { runCatching { KomikLibrary.setShelf(keys, s) }.onSuccess { NnToast.show("Dipindah ke rak $s") }.onFailure(::fail) }
                    }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(KomikIcons.get("folder"), null, tint = Nn.Mu, modifier = Modifier.size(16.dp))
                        Text(s, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                if (sel.any { key -> all.firstOrNull { keyOf(it.src, it.id) == key }?.shelf?.isNotBlank() == true }) {
                    Text("Keluarkan dari rak", color = Nn.RedT, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                        val keys = sel.map { pairOf(it) }; moveDlg = false; sel = emptySet()
                        sc.launch { runCatching { KomikLibrary.setShelf(keys, null) }.onSuccess { NnToast.show("Dikeluarkan dari rak") }.onFailure(::fail) }
                    }.padding(vertical = 8.dp))
                }
                Text("Rak baru", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                NameField(newShelf, "Nama rak (maks. 30 huruf)") { newShelf = it }
            }
        }
    }
    if (delDlg) NkDialog("Hapus dari Koleksi?", "Hapus", danger = true, onDismiss = { delDlg = false }, onConfirm = {
        val keys = sel.map { pairOf(it) }; delDlg = false; sel = emptySet()
        sc.launch { runCatching { KomikLibrary.remove(keys) }.onSuccess { NnToast.show("${keys.size} komik dihapus dari Koleksi") }.onFailure(::fail) }
    }) { DlgText("${sel.size} komik akan dihapus dari Koleksi (juga di web Ninokuu). Riwayat bacamu tidak ikut terhapus.") }
    if (renameDlg) NkDialog("Ubah nama rak", "Simpan", enabled = renameTo.trim().isNotEmpty(), onDismiss = { renameDlg = false }, onConfirm = {
        val from = shelfOn; val to = renameTo.trim(); renameDlg = false
        sc.launch { runCatching { KomikLibrary.renameShelf(from, to) }.onSuccess { filter = "r:" + to.take(30) }.onFailure(::fail) }
    }) { NameField(renameTo, "Nama rak") { renameTo = it } }
    if (shelfDelDlg) NkDialog("Hapus rak \"$shelfOn\"?", "Hapus rak", danger = true, onDismiss = { shelfDelDlg = false }, onConfirm = {
        val from = shelfOn; shelfDelDlg = false
        sc.launch { runCatching { KomikLibrary.renameShelf(from, null) }.onSuccess { filter = ALL; NnToast.show("Rak dihapus. Komiknya masih ada di Koleksi") }.onFailure(::fail) }
    }) { DlgText("Hanya raknya yang dihapus. Komiknya tetap ada di Koleksi.") }
}

@Composable
private fun Empty() {
    Column(Modifier.fillMaxWidth().padding(top = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Tidak ada yang cocok", color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("Coba kata lain atau ganti filternya.", color = Nn.Mu, fontSize = 12.5.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Penanda pilih (centang merah) untuk mode pilih banyak. */
@Composable
private fun Tick(on: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.size(24.dp).clip(CircleShape).background(if (on) Nn.Red else Color(0x990B1018)).border(1.5.dp, if (on) Nn.Red else Color(0xB3FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
        if (on) Icon(NnIcons.get("check", 2.6f), null, tint = Color.White, modifier = Modifier.size(14.dp))
    }
}

/**
 * Kartu Koleksi: sampul memenuhi kartu, "NEW UPDATE" di kiri atas bila ada chapter baru, "Terbaru N" dan "Dibaca N" bertumpuk di kiri bawah, lonceng bila
 * notifikasinya menyala. Sumber dan jenis komik ditulis di bawah judul. Tekan lama = pilih.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibCard(m: KomikLibItem, lt: com.ninonime.app.data.komik.KomikLatest?, r: KomikHistItem?, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = onClick, onLongClick = onLong)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(12.dp)).background(Nn.S2)) {
            LibCover(m.src, m.id, m.cover, m.title, Modifier.fillMaxSize(), enabled = !selecting)
            if (selected) Box(Modifier.fillMaxSize().background(Color(0x66E5484D)))
            // lencana kecil seperti Ninokuu asli; ukuran huruf tetap (tidak ikut besar-kecil huruf sistem) agar tidak membengkak di HP berhuruf besar
            Column(Modifier.align(Alignment.BottomStart).padding(5.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (lt != null) Text("Terbaru ${fmtCh(lt.ch)}", color = Color.White, fontSize = fixedSp(9f), lineHeight = fixedSp(11f), fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Nn.Red).padding(horizontal = 4.dp, vertical = 1.5.dp))
                Text(if (r != null) "Dibaca ${fmtCh(r.chapter)}" else "Belum dibaca", color = Nn.Tx, fontSize = fixedSp(9f), lineHeight = fixedSp(11f), fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xCC0B1018)).padding(horizontal = 4.dp, vertical = 1.5.dp))
            }
            if (isFresh(lt)) Text("NEW UPDATE", color = Color.White, fontSize = fixedSp(7.5f), lineHeight = fixedSp(9f), fontWeight = FontWeight.ExtraBold, maxLines = 1,
                modifier = Modifier.align(Alignment.TopStart).padding(5.dp).clip(RoundedCornerShape(4.dp)).background(Nn.Red).padding(horizontal = 4.dp, vertical = 1.5.dp))
            if (m.notify && !selected) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp).clip(CircleShape).background(Color(0xCC0B1018)), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("bell", 2f), null, tint = Nn.Gold, modifier = Modifier.size(10.dp))
            }
            if (selected) Tick(true, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Text(m.title, color = Nn.Tx, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        val ty = lt?.type.orEmpty()
        Text(srcName(m.src) + if (ty.isNotEmpty()) " · " + typeLabel(ty) else "", color = Nn.Mu, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(top = 1.dp))
    }
}

@Composable
private fun Bar(frac: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x1AFFFFFF))) {
        Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).height(3.dp).background(Nn.Red))
    }
}

/** Baris daftar web (.fa-row): judul, sumber · lonceng · "Ch. x / terbaru", bar progres, lencana +N di kanan. Tekan lama = pilih. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibRow(m: KomikLibItem, lt: com.ninonime.app.data.komik.KomikLatest?, r: KomikHistItem?, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onLong: () -> Unit, onPlay: (KomikHistItem?) -> Unit) {
    val L = num(lt?.ch); val R = num(r?.chapter)
    val frac = if (L != null && L > 0 && R != null) ((R / L).toFloat()).coerceIn(.04f, 1f) else 0f
    val gap = if (L != null && R != null && L > R) Math.floor(L).toInt() - Math.floor(R).toInt() else 0
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().background(if (selected) Color(0x22E5484D) else Color.Transparent).combinedClickable(onClick = onClick, onLongClick = onLong).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box {
                LibCover(m.src, m.id, m.cover, m.title, Modifier.width(48.dp).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(9.dp)), 32.dp, !selecting)
                if (selected) Tick(true, Modifier.align(Alignment.TopStart).padding(3.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(m.title, color = Nn.Tx, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(srcColor(m.src)))
                    val ty = lt?.type.orEmpty()
                    Text(srcName(m.src) + if (ty.isNotEmpty()) " · " + typeLabel(ty) else "", color = Nn.Mu, fontSize = 11.5.sp, maxLines = 1)
                    if (m.notify) Icon(NnIcons.get("bell", 2f), null, tint = Nn.Gold, modifier = Modifier.size(11.dp))
                    Text("·", color = Nn.Mu, fontSize = 11.5.sp)
                    Text(
                        buildAnnotatedString {
                            if (r != null) { withStyle(SpanStyle(color = Nn.Tx, fontWeight = FontWeight.Bold)) { append("Ch. ${fmtCh(r.chapter)}") }; if (lt != null) append(" / ${fmtCh(lt.ch)}") }
                            else if (lt != null) append("${fmtCh(lt.ch)} chapter") else append("Belum dibaca")
                        },
                        color = Nn.Mu, fontSize = 11.5.sp, maxLines = 1,
                    )
                }
                Bar(frac, Modifier.padding(top = 3.dp))
            }
            if (gap > 0) Row(
                Modifier.clip(CircleShape).background(Nn.Red).clickable { onPlay(r) }.padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text("+$gap", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                Icon(KomikIcons.get(KomikIcons.READ, 2.4f), null, tint = Color.White, modifier = Modifier.size(13.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line.copy(alpha = .6f)))
    }
}

// ============================================================ Riwayat

@Composable
fun RiwayatPane(q: String, list: LazyListState, onOpen: (String, String) -> Unit, onRead: (String, String, String, Int) -> Unit = { _, _, _, _ -> }) {
    if (!gate("Riwayat")) return
    val histAll = KomikLibrary.hist
    if (histAll.isEmpty()) { Hint("clock", "Belum ada riwayat", "Chapter yang kamu baca muncul di sini."); return }
    val sc = rememberCoroutineScope()
    var sel by remember { mutableStateOf(setOf<String>()) }
    var delDlg by remember { mutableStateOf(false) }
    var clearDlg by remember { mutableStateOf(false) }
    var oneDel by remember { mutableStateOf<KomikHistItem?>(null) }
    val selecting = sel.isNotEmpty()
    BackHandler(selecting) { sel = emptySet() }
    val latest = KomikLibrary.latest
    val nowMs = remember(histAll.size) { System.currentTimeMillis() }
    val hq = q.trim()
    val hist = if (hq.isEmpty()) histAll.toList() else histAll.filter { it.title.contains(hq, ignoreCase = true) }
    val top = if (hq.isEmpty()) hist.firstOrNull() else null
    // kunci baris = komiknya sendiri (bukan urutannya), supaya baris yang berpindah tempat ikut beranimasi
    val rest = (if (top != null) hist.drop(1) else hist).distinctBy { keyOf(it.src, it.id) }
    fun toggle(h: KomikHistItem) { val k = keyOf(h.src, h.id); sel = if (k in sel) sel - k else sel + k }
    val tap = { h: KomikHistItem -> if (selecting) toggle(h) else onOpen(h.src, h.id) }
    val showTop by remember(list) { androidx.compose.runtime.derivedStateOf { list.firstVisibleItemIndex > 2 } }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = 0.dp, bottom = 130.dp)) {
        if (top != null) {
            item(key = "ht") { Text("Terakhir dibuka", color = Nn.Tx, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.animateItem().padding(top = 12.dp, bottom = 12.dp)) }
            item(key = "hero") { Box(Modifier.animateItem()) { HistHero(top, latest[KomikLibrary.key(top.src, top.id)], nowMs, keyOf(top.src, top.id) in sel, selecting, { tap(top) }, { toggle(top) }, { onRead(top.src, top.id, top.chapter, top.page) }) { oneDel = top } } }
        }
        item(key = "rt") {
            Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (hq.isNotEmpty()) "Hasil pencarian" else "Bacaan sebelumnya", color = Nn.Tx, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Text("${rest.size} judul", color = Nn.Mu, fontSize = 12.sp)
                if (hq.isEmpty()) Text("Bersihkan", color = Nn.RedT, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { clearDlg = true })
            }
        }
        if (rest.isEmpty()) item(key = "empty") { if (hq.isNotEmpty()) Empty() else Text("Belum ada bacaan lain", color = Nn.Mu, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp)) }
        items(rest, key = { "r" + keyOf(it.src, it.id) }, contentType = { "baca" }) { h -> Box(Modifier.animateItem()) { HistRow(h, latest[KomikLibrary.key(h.src, h.id)], nowMs, keyOf(h.src, h.id) in sel, selecting, { tap(h) }, { toggle(h) }, { onRead(h.src, h.id, h.chapter, h.page) }) { oneDel = h } } }
    }
    com.ninonime.app.ui.common.ScrollTopButton(
        visible = showTop && !selecting,
        onClick = { sc.launch { list.animateScrollToItem(0) } },
        modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(bottom = 98.dp),
    )
    SelectDock(selecting, sel.size, { sel = emptySet() }) {
        BarAct("check", "Semua") { sel = hist.map { keyOf(it.src, it.id) }.toSet() }
        BarAct("trash", "Hapus", danger = true) { delDlg = true }
    }
    }
    if (delDlg) NkDialog("Hapus dari riwayat?", "Hapus", danger = true, onDismiss = { delDlg = false }, onConfirm = {
        val keys = sel.map { pairOf(it) }; delDlg = false; sel = emptySet()
        sc.launch { runCatching { KomikLibrary.removeHist(keys) }.onSuccess { NnToast.show("${keys.size} judul dihapus dari riwayat") }.onFailure(::fail) }
    }) { DlgText("${sel.size} judul akan dihapus dari riwayat bacamu (juga di web Ninokuu). Koleksi tidak berubah.") }
    oneDel?.let { h ->
        NkDialog("Hapus dari riwayat?", "Hapus", danger = true, onDismiss = { oneDel = null }, onConfirm = {
            oneDel = null
            sc.launch { runCatching { KomikLibrary.removeHist(listOf(h.src to h.id)) }.onSuccess { NnToast.show("Dihapus dari riwayat") }.onFailure(::fail) }
        }) { DlgText("\"${h.title}\" akan dihapus dari riwayat bacamu (juga di web Ninokuu).") }
    }
    if (clearDlg) NkDialog("Bersihkan seluruh riwayat?", "Bersihkan", danger = true, onDismiss = { clearDlg = false }, onConfirm = {
        clearDlg = false
        sc.launch { runCatching { KomikLibrary.clearHist() }.onSuccess { NnToast.show("Riwayat dibersihkan") }.onFailure(::fail) }
    }) { DlgText("Semua ${histAll.size} judul di riwayat akan dihapus dari akunmu, termasuk di web Ninokuu. Tindakan ini tidak bisa dibatalkan.") }
}

private fun histFrac(h: KomikHistItem, lt: com.ninonime.app.data.komik.KomikLatest?): Float {
    // posisi halaman di chapter terakhir dibaca bila jumlah halamannya tercatat di HP; selain itu perkiraan chapter / chapter terbaru
    com.ninonime.app.data.komik.KomikReader.pageFrac(h.src, h.id, h.chapter, h.page)?.let { return it }
    val L = num(lt?.ch); val R = num(h.chapter)
    return if (L != null && L > 0 && R != null) ((R / L).toFloat()).coerceIn(.04f, 1f) else .04f
}

@Composable
private fun HistMeta(h: KomikHistItem, nowMs: Long) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(srcColor(h.src)))
        val ago = KomikTime.ago(h.readAt, nowMs)
        Text(srcName(h.src) + if (ago.isNotEmpty()) "  ·  $ago" else "", color = Nn.Mu, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun HistChapter(h: KomikHistItem) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = Nn.Tx, fontWeight = FontWeight.Bold)) { append("Ch. ${fmtCh(h.chapter)}") }
            if (h.page > 1) append("  ·  hal ${h.page}")
        },
        color = Nn.Mu, fontSize = 12.sp, maxLines = 1,
    )
}

/** Tombol titik tiga: hapus judul ini dari riwayat. */
@Composable
private fun DotsBtn(onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).clickable(remember { MutableInteractionSource() }, null, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(NnIcons.get("dots", 2.4f), null, tint = Nn.Mu, modifier = Modifier.size(20.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistHero(h: KomikHistItem, lt: com.ninonime.app.data.komik.KomikLatest?, nowMs: Long, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onLong: () -> Unit, onPlay: () -> Unit, onMore: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().background(if (selected) Color(0x22E5484D) else Color.Transparent).combinedClickable(onClick = onClick, onLongClick = onLong).padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box {
                LibCover(h.src, h.id, h.cover, h.title, Modifier.width(88.dp).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(12.dp)), enabled = !selecting)
                if (selected) Tick(true, Modifier.align(Alignment.TopStart).padding(4.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(h.title, color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                HistMeta(h, nowMs)
                HistChapter(h)
                Bar(histFrac(h, lt), Modifier.padding(top = 2.dp))
                Row(
                    Modifier.padding(top = 10.dp).height(40.dp).clip(CircleShape).background(Nn.Red).clickable(onClick = onPlay).padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Icon(KomikIcons.get(KomikIcons.READ, 2.2f), null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("Lanjut baca", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                }
            }
            DotsBtn(onMore)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line.copy(alpha = .6f)))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistRow(h: KomikHistItem, lt: com.ninonime.app.data.komik.KomikLatest?, nowMs: Long, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onLong: () -> Unit, onPlay: () -> Unit, onMore: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().background(if (selected) Color(0x22E5484D) else Color.Transparent).combinedClickable(onClick = onClick, onLongClick = onLong).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box {
                LibCover(h.src, h.id, h.cover, h.title, Modifier.width(52.dp).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(9.dp)), 32.dp, !selecting)
                if (selected) Tick(true, Modifier.align(Alignment.TopStart).padding(3.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(h.title, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                HistMeta(h, nowMs)
                HistChapter(h)
                Bar(histFrac(h, lt), Modifier.padding(top = 3.dp))
            }
            Row(
                Modifier.height(36.dp).clip(CircleShape).background(Nn.Red).clickable(onClick = onPlay).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(KomikIcons.get(KomikIcons.READ, 2.2f), null, tint = Color.White, modifier = Modifier.size(15.dp))
                Text("Lanjut", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
            DotsBtn(onMore)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line.copy(alpha = .6f)))
    }
}
