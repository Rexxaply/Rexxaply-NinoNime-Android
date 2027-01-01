package com.ninonime.app.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeList
import com.ninonime.app.data.AnimeLists
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.SavedItem
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/* Koleksi anime buatan sendiri: rak di Favorit, pembuat koleksi, pemilih koleksi di halaman Info, dan halaman isinya. Dipakai juga oleh PC (bersama.txt), jadi tidak boleh memakai apa pun yang hanya ada di Android. */

private val Well = Color(0xFF0F121C)
private val Raised = Color(0xFF232A3B)
private val Line = Color(0xFF2B3142)
private val Bright = Color(0xFFF2F4F8)
private val Faint = Color(0xFFA3ACBD)
private val Gold = Color(0xFFF2B33D)
private val Red = Color(0xFFE0242B)

private val TINTS = listOf("Merah" to 0xFFE0242B, "Emas" to 0xFFD9992B, "Biru" to 0xFF3E7BEB, "Hijau" to 0xFF2FA36B, "Ungu" to 0xFF8B5CF6, "Merah muda" to 0xFFE0578F, "Toska" to 0xFF1FA3A3, "Abu-abu" to 0xFF6B7688)
internal fun listTint(i: Int) = Color(TINTS[i.coerceIn(0, TINTS.lastIndex)].second)

private fun trouble(e: Exception) = NnToast.show((e as? ApiError)?.message ?: "Belum tersimpan. Cek internetmu.")

/** Sampul terbaru yang disusun seperti kipas di atas warna koleksinya. */
@Composable
internal fun ListFan(covers: List<String>, tint: Int, art: CoverArt, modifier: Modifier = Modifier) = BoxWithConstraints(
    modifier.background(Brush.linearGradient(listOf(listTint(tint).copy(alpha = .85f), listTint(tint).copy(alpha = .28f)))), Alignment.Center,
) {
    val w = minOf(maxWidth * .36f, maxHeight * .54f); val shape = RoundedCornerShape(w * .1f)
    if (covers.isEmpty()) Icon(NnIcons.get("layers", 1.8f), null, tint = Color.White.copy(alpha = .85f), modifier = Modifier.size(w * .7f))
    else {
        val l = covers.take(3)
        // yang terbaru di tengah dan paling depan
        fun place(i: Int) = when { l.size == 1 -> 0; l.size == 2 -> if (i == 0) -1 else 1; else -> listOf(0, -1, 1)[i] }
        for (i in l.indices.reversed()) {
            val side = place(i); val push = if (l.size == 2) .34f else .66f
            Box(Modifier.offset(x = w * (side * push), y = if (side == 0) 0.dp else w * .07f).rotate(side * if (l.size == 2) 5f else 9f).size(w, w * 1.45f).clip(shape).background(Well).border(1.dp, Color(0x40FFFFFF), shape)) { art(l[i], "", Modifier.fillMaxSize()) }
        }
    }
}

/** Rak "Koleksi buatanmu" di Favorit. [pad] = jarak tepi halaman. */
@Composable
internal fun ListShelf(art: CoverArt, pad: Dp, modifier: Modifier = Modifier, card: Dp = 158.dp, onNew: () -> Unit, onOpen: (Long) -> Unit) {
    LaunchedEffect(Unit) { AnimeLists.load() }
    val l = AnimeLists.lists; val scope = rememberCoroutineScope()
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = pad), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Koleksi buatanmu", color = Bright, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.ExtraBold)
            if (!l.isNullOrEmpty()) Row(Modifier.clip(CircleShape).clickable(onClick = onNew).padding(horizontal = 10.dp, vertical = 7.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Icon(NnIcons.get("plus", 2.4f), null, tint = Gold, modifier = Modifier.size(14.dp)); Text("Buat", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        when {
            l == null && AnimeLists.failed -> ListNote("Koleksi buatanmu belum bisa dimuat.", "Coba lagi") { scope.launch { AnimeLists.load() } }
            l == null -> Box(Modifier.padding(start = pad).size(card, card * .66f).clip(RoundedCornerShape(18.dp)).background(Raised.copy(alpha = .5f)))
            l.isEmpty() -> Row(
                Modifier.padding(horizontal = pad).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Raised.copy(alpha = .55f)).clickable(onClick = onNew).padding(14.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Red), Alignment.Center) { Icon(NnIcons.get("plus", 2.4f), null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    Text("Buat koleksi pertamamu", color = Bright, fontSize = 14.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Kumpulkan judul sesukamu, misalnya \"Tonton saat hujan\".", color = Faint, fontSize = 12.5.sp, lineHeight = 17.sp)
                }
            }
            else -> LazyRow(contentPadding = PaddingValues(horizontal = pad), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(l, key = { it.id }) { x ->
                    Column(Modifier.width(card).clip(RoundedCornerShape(18.dp)).clickable { onOpen(x.id) }.padding(bottom = 4.dp), Arrangement.spacedBy(8.dp)) {
                        ListFan(x.covers, x.tint, art, Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(18.dp)))
                        Column(Modifier.padding(horizontal = 4.dp)) {
                            Text(x.name, color = Bright, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${x.ids.size} judul", color = Faint, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                }
            }
        }
    }
}

/** Membuat koleksi baru ([list] null) atau mengubah nama dan warnanya. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ListEditor(list: AnimeList?, modifier: Modifier = Modifier, onDone: (Long) -> Unit) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
    var name by remember { mutableStateOf(list?.name.orEmpty()) }; var tint by remember { mutableIntStateOf(list?.tint ?: (AnimeLists.lists.orEmpty().size % TINTS.size)) }
    var busy by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope(); val ready = name.isNotBlank() && !busy
    fun save() { if (!ready) return; busy = true; scope.launch { try { onDone(AnimeLists.save(list?.id, name, tint)) } catch (e: CancellationException) { throw e } catch (e: Exception) { trouble(e) } finally { busy = false } } }
    Row(Modifier.fillMaxWidth().height(50.dp).background(Well, RoundedCornerShape(16.dp)).border(1.dp, Line, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f), Alignment.CenterStart) {
            if (name.isEmpty()) Text("Nama koleksi", color = Faint, fontSize = 15.sp, maxLines = 1)
            BasicTextField(name, { name = it.take(AnimeLists.MAX_NAME) }, Modifier.fillMaxWidth().semantics { contentDescription = "Nama koleksi" }, singleLine = true, textStyle = LocalTextStyle.current.copy(color = Bright, fontSize = 15.sp), cursorBrush = SolidColor(Gold))
        }
        if (name.length >= AnimeLists.MAX_NAME - 10) Text("${name.length}/${AnimeLists.MAX_NAME}", color = Faint, fontSize = 11.5.sp)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TINTS.forEachIndexed { i, (label, c) ->
            Box(Modifier.size(42.dp).semantics { contentDescription = "Warna $label"; selected = i == tint }.clip(CircleShape).clickable { tint = i }.border(2.dp, if (i == tint) Bright else Color.Transparent, CircleShape).padding(5.dp).clip(CircleShape).background(Color(c)), Alignment.Center) {
                if (i == tint) Icon(NnIcons.get("check", 3f), null, tint = Color.White, modifier = Modifier.size(15.dp))
            }
        }
    }
    BigButton(if (list == null) "Buat koleksi" else "Simpan", ready, busy, ::save)
}

/** Memasukkan [a] ke koleksi, dari halaman Info. */
@Composable
internal fun ListPicker(a: Anime, art: CoverArt, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { if (AnimeLists.lists == null) AnimeLists.load() }
    var making by remember { mutableStateOf(false) }; var moving by remember { mutableStateOf(emptySet<Long>()) }; val scope = rememberCoroutineScope(); val l = AnimeLists.lists
    fun toggle(id: Long, on: Boolean) { if (id in moving) return; moving = moving + id; scope.launch { try { AnimeLists.put(id, a, on) } catch (e: CancellationException) { throw e } catch (e: Exception) { trouble(e) } finally { moving = moving - id } } }
    Column(modifier, Arrangement.spacedBy(10.dp)) {
        when {
            making || l?.isEmpty() == true -> ListEditor(null) { id -> making = false; toggle(id, true) }
            l == null && AnimeLists.failed -> ListNote("Koleksi buatanmu belum bisa dimuat.", "Coba lagi") { scope.launch { AnimeLists.load() } }
            l == null -> ListWait()
            else -> {
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(l, key = { it.id }) { x ->
                        val on = a.id in x.ids; val fill by animateColorAsState(if (on) listTint(x.tint) else Color.Transparent, tween(260), label = "pilih")
                        Row(Modifier.fillMaxWidth().semantics { selected = on }.clip(RoundedCornerShape(16.dp)).clickable { toggle(x.id, !on) }.padding(6.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
                            ListFan(x.covers, x.tint, art, Modifier.size(78.dp, 54.dp).clip(RoundedCornerShape(12.dp)))
                            Column(Modifier.weight(1f)) {
                                Text(x.name, color = Bright, fontSize = 14.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${x.ids.size} judul", color = Faint, fontSize = 12.sp, lineHeight = 16.sp)
                            }
                            Box(Modifier.size(28.dp).clip(CircleShape).background(fill).border(2.dp, if (on) Color.Transparent else Faint.copy(alpha = .6f), CircleShape), Alignment.Center) {
                                if (x.id in moving) CircularProgressIndicator(Modifier.size(14.dp), color = Bright, strokeWidth = 2.dp) else if (on) Icon(NnIcons.get("check", 3f), "Sudah ada di koleksi ini", tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(Raised).clickable { making = true }, Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    Icon(NnIcons.get("plus", 2.4f), null, tint = Gold, modifier = Modifier.size(16.dp)); Text("Koleksi baru", color = Bright, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Isi satu koleksi. [cols] = jumlah kolom; [top] dan [bottom] = ruang untuk bilah layar. */
@Composable
internal fun ListPage(id: Long, art: CoverArt, cols: Int, pad: Dp, modifier: Modifier = Modifier, top: Dp = 0.dp, bottom: Dp = 40.dp, onBack: () -> Unit, onEdit: () -> Unit, onOpen: (Anime) -> Unit) {
    val x = AnimeLists.find(id); val l = AnimeLists.items(id); val scope = rememberCoroutineScope()
    var failed by remember(id) { mutableStateOf(false) }; var kick by remember { mutableIntStateOf(0) }; var sorting by remember(id) { mutableStateOf(false) }; var sure by remember(id) { mutableStateOf(false) }; var going by remember(id) { mutableStateOf(emptySet<Int>()) }
    LaunchedEffect(id, kick) { failed = false; if (AnimeLists.lists == null) AnimeLists.load(); try { AnimeLists.open(id) } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = AnimeLists.items(id) == null } }
    fun take(s: SavedItem) { if (s.id in going) return; going = going + s.id; scope.launch { try { AnimeLists.put(id, s.anime, false) } catch (e: CancellationException) { throw e } catch (e: Exception) { trouble(e) } finally { going = going - s.id } } }
    fun drop() = scope.launch { try { AnimeLists.drop(id); NnToast.show("Koleksinya dihapus"); onBack() } catch (e: CancellationException) { throw e } catch (e: Exception) { trouble(e) } }
    LazyVerticalGrid(GridCells.Fixed(cols), modifier.fillMaxSize(), contentPadding = PaddingValues(start = pad, end = pad, top = top + 10.dp, bottom = bottom), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item("kepala", { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    RoundTool("back", "Kembali", onClick = onBack); Box(Modifier.weight(1f))
                    if (x != null) { RoundTool("pen", "Ubah nama dan warna", onClick = onEdit); RoundTool("trash", "Hapus koleksi", on = sure) { sure = !sure } }
                }
                if (sure && x != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Raised).padding(16.dp), Arrangement.spacedBy(12.dp)) {
                    Text("Hapus \"${x.name}\"? Judul di dalamnya tetap ada di Favorit dan Riwayat.", color = Bright, fontSize = 14.sp, lineHeight = 20.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { SmallPill("Batal", Well) { sure = false }; SmallPill("Hapus", Red) { drop() } }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    ListFan(x?.covers.orEmpty(), x?.tint ?: 7, art, Modifier.size(132.dp, 92.dp).clip(RoundedCornerShape(18.dp)))
                    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                        Text(x?.name ?: if (AnimeLists.lists == null) "" else "Koleksinya sudah tidak ada", color = Bright, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (x != null) Text("${x.ids.size} judul", color = Faint, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
                if (!l.isNullOrEmpty()) SmallPill(if (sorting) "Selesai" else "Keluarkan judul", if (sorting) Red else Raised) { sorting = !sorting }
            }
        }
        when {
            failed -> item("galat", { GridItemSpan(maxLineSpan) }) { ListNote("Isi koleksinya belum bisa dimuat.", "Coba lagi") { kick++ } }
            l == null -> item("tunggu", { GridItemSpan(maxLineSpan) }) { ListWait() }
            l.isEmpty() -> item("kosong", { GridItemSpan(maxLineSpan) }) { ListNote("Masih kosong. Buka halaman sebuah judul, lalu pilih Koleksi untuk memasukkannya ke sini.") }
            else -> items(l, key = { it.id }) { s ->
                Column(Modifier.animateItem().alpha(if (s.id in going) .4f else 1f).clip(RoundedCornerShape(14.dp)).clickable { if (sorting) take(s) else onOpen(s.anime) }, Arrangement.spacedBy(7.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(14.dp)).background(Raised)) {
                        art(s.cover, s.title, Modifier.fillMaxSize())
                        if (sorting) Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(30.dp).clip(CircleShape).background(Red), Alignment.Center) { Icon(NnIcons.get("x", 2.8f), "Keluarkan ${s.title}", tint = Color.White, modifier = Modifier.size(13.dp)) }
                    }
                    Text(s.title, color = Bright, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun RoundTool(icon: String, desc: String, on: Boolean = false, onClick: () -> Unit) = Box(Modifier.size(42.dp).clip(CircleShape).background(if (on) Red else Raised).clickable(onClick = onClick), Alignment.Center) { Icon(NnIcons.get(icon, 2f), desc, tint = Bright, modifier = Modifier.size(19.dp)) }
@Composable
internal fun SmallPill(text: String, fill: Color, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(modifier.height(38.dp).clip(CircleShape).background(fill).clickable(onClick = onClick).padding(horizontal = 18.dp), Alignment.Center) { Text(text, color = Bright, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
@Composable
private fun BigButton(text: String, ready: Boolean, busy: Boolean, onClick: () -> Unit) = Box(Modifier.fillMaxWidth().height(50.dp).alpha(if (ready || busy) 1f else .45f).clip(CircleShape).background(Red).clickable(enabled = ready, onClick = onClick), Alignment.Center) {
    if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.5.dp) else Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
}
@Composable
internal fun ListWait() = Box(Modifier.fillMaxWidth().height(120.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), color = Gold, strokeWidth = 2.5.dp) }
@Composable
internal fun ListNote(text: String, action: String? = null, onClick: () -> Unit = {}) = Column(Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
    Text(text, color = Faint, fontSize = 13.5.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
    if (action != null) SmallPill(action, Raised, onClick = onClick)
}
