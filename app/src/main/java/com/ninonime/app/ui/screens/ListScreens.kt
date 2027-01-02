package com.ninonime.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeLists
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.CoverTone
import com.ninonime.app.data.Media
import com.ninonime.app.data.ProfilePalette
import com.ninonime.app.ui.common.CoverArt
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.ListEditor
import com.ninonime.app.ui.common.ListPage
import com.ninonime.app.ui.common.ListPicker
import com.ninonime.app.ui.common.ListShelf
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.common.PageTone
import com.ninonime.app.ui.common.SceneFind
import com.ninonime.app.ui.common.ScenePhoto
import com.ninonime.app.ui.common.softTone
import com.ninonime.app.ui.cover.uprightCover
import com.ninonime.app.ui.screens.profile.rememberImageSeed
import com.ninonime.app.ui.theme.Nn
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* Bagian HP dari koleksi buatan sendiri, cari anime dari gambar, dan warna halaman Info. Isinya di ui/common (dipakai juga oleh PC). */

private val Art: CoverArt = { url, title, m -> CoverImage(url, title, m) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(Color(0xFF3A3F52))) },
) {
    Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp).padding(bottom = 18.dp)) {
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
        content()
    }
}

/** Rak "Koleksi buatanmu" di atas judul yang tersimpan. */
@Composable
internal fun FavShelf() {
    val go = LocalOpenTab.current; var making by remember { mutableStateOf(false) }
    ListShelf(Art, 20.dp, Modifier.padding(bottom = 22.dp), onNew = { making = true }) { go("koleksi/$it") }
    if (making) Sheet("Koleksi baru", { making = false }) { ListEditor(null) { making = false; go("koleksi/$it") } }
}

@Composable
internal fun MyListScreen(id: Long, onBack: () -> Unit) {
    val open = LocalOpenAnime.current; var editing by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        ListPage(id, Art, gridCols(), 20.dp, top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), bottom = 130.dp, onBack = onBack, onEdit = { editing = true }) { open(it, "list") }
    }
    AnimeLists.find(id)?.let { x -> if (editing) Sheet("Ubah koleksi", { editing = false }) { ListEditor(x) { editing = false } } }
}

/** Memasukkan judul ke koleksi dari halaman Info. */
@Composable
internal fun ListPickSheet(a: Anime, onClose: () -> Unit) = Sheet("Masukkan ke koleksi", onClose) { ListPicker(a, Art, Modifier.fillMaxWidth()) }

/** Apakah judul ini sudah ada di salah satu koleksi; daftarnya dimuat sekali. */
@Composable
internal fun rememberListed(a: Anime): Boolean { LaunchedEffect(Unit) { if (AnimeLists.lists == null && AnimeLists.fits(a)) AnimeLists.load() }; return AnimeLists.lists.orEmpty().any { a.id in it.ids } }

/** Gambar dari galeri, diputar tegak dan dikecilkan: trace.moe tidak butuh yang besar, dan kuota internetmu hemat. */
private suspend fun readScene(ctx: android.content.Context, uri: Uri): ScenePhoto? = withContext(Dispatchers.IO) {
    val b = Media.loadBitmap(ctx, uri, 960) ?: return@withContext null
    val out = ByteArrayOutputStream(); if (!b.compress(Bitmap.CompressFormat.JPEG, 86, out)) return@withContext null
    ScenePhoto(b.asImageBitmap(), out.toByteArray())
}

/** Mencari anime dari tangkapan layar. [onType] = mencari namanya lewat kolom biasa. */
@Composable
internal fun SceneSheet(onClose: () -> Unit, onType: (String) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val open = LocalOpenAnime.current; var photo by remember { mutableStateOf<ScenePhoto?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch { val p = try { readScene(ctx, uri) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }; if (p != null) photo = p else NnToast.show("Gambarnya tidak bisa dibuka. Coba gambar lain.") }
    }
    Sheet("Cari dari gambar", onClose) {
        SceneFind(photo, Art, if (photo == null) Modifier else Modifier.fillMaxHeight(.82f), onChoose = { pick.launch("image/*") }, onOpen = { onClose(); open(it, "scene") }, onType = { onClose(); onType(it) })
    }
}

/** Warna halaman Info menurut sampulnya. 18+ memakai warna NinoNime, karena sampulnya tidak boleh disimpan di HP. */
@Composable
internal fun rememberPageTone(a: Anime?): PageTone {
    val cover = a?.takeIf { it.category != ContentCategory.MATURE }?.let { uprightCover(it, sharp = false) }.orEmpty()
    val seed = rememberImageSeed("", cover, "")
    return softTone(remember(seed, cover) { CoverTone.of(seed.takeIf { cover.isNotEmpty() && it != ProfilePalette.DEFAULT }) })
}
