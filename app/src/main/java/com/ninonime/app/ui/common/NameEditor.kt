package com.ninonime.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Level
import com.ninonime.app.data.NameFont
import com.ninonime.app.data.NameFx
import com.ninonime.app.data.NameLook
import com.ninonime.app.data.NameLooks
import com.ninonime.app.ui.screens.FxWhenVisible
import kotlinx.coroutines.launch

private val Ink = Color(0xFF0F121C)
private val Edge = Color(0xFF2B3142)
private val Bright = Color(0xFFF2F4F8)
private val Faint = Color(0xFFA3ACBD)
private val Gold = Color(0xFFF2B33D)

/** Gaya yang sedang dicoba, belum tentu dipasang. */
internal class NameDraft {
    var look by mutableStateOf(NameLooks.mine ?: NameLook.START)
        private set
    private var touched = false
    fun pick(l: NameLook) { touched = true; look = l }
    /** Pilihan dari server datang belakangan: ikuti selama belum ada yang diubah. */
    fun follow(l: NameLook?) { if (!touched) look = l ?: NameLook.START }
    fun reset() { touched = false; look = NameLooks.mine ?: NameLook.START }
}

/**
 * Pengaturan gaya nama, dipakai HP dan PC: pratinjau, huruf, efek, warna, lalu tombol simpan. Efek yang masih terkunci boleh dicoba, tapi baru bisa disimpan sesudah
 * levelnya cukup (server memeriksanya lagi). [scroll] = pilihannya menggulung sendiri di antara pratinjau dan tombolnya.
 */
@Composable
internal fun NameEditor(name: String, draft: NameDraft, scroll: Boolean, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val look = draft.look
    val p = Account.profile; val level = if (p?.role == "moderator") 99 else Level.of(p?.exp ?: 0L, p?.role.orEmpty()).lv
    LaunchedEffect(Unit) { NameLooks.sync() }
    LaunchedEffect(NameLooks.mine) { draft.follow(NameLooks.mine) }
    fun save(l: NameLook?) {
        if (busy) return
        busy = true
        scope.launch {
            val error = NameLooks.wear(l); busy = false
            if (error == null) draft.reset()
            NnToast.show(error ?: if (l == null) "Namamu kembali biasa" else "Gaya nama dipasang")
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Preview(name, look)
        val body: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Group("Huruf") { Tiles(NameFont.entries, 96.dp, 54.dp, { it == look.font }, { it.title }, { draft.pick(look.copy(font = it)) }) { f, _ -> NameText(f.title, NameLook(f, NameFx.PLAIN, 0xF2F4F8, 0xF2F4F8), 17f, Bright, min = 11f) } }
                Group("Efek") { Effects(NameFx.entries.filter { !it.special }, look, level, draft::pick) }
                if (look.fx.colors > 0) Group("Warna") {
                    Swatches(look.c1) { draft.pick(look.copy(c1 = it)) }
                    if (look.fx.colors > 1) Swatches(look.c2) { draft.pick(look.copy(c2 = it)) }
                }
                Group("Efek spesial", "Terbuka seiring naik level") { Effects(NameFx.entries.filter { it.special }, look, level, draft::pick) }
            }
        }
        if (scroll) Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { body() } else body()
        val need = NameLooks.need(look.fx); val open = level >= need; val same = look == (NameLooks.mine ?: NameLook.START)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (NameLooks.mine != null) Action("Kembali biasa", !busy, false, Modifier.weight(1f)) { save(null) }
            Action(if (!open) "Terbuka di level $need" else if (busy) "Menyimpan…" else if (same) "Sedang dipakai" else "Simpan", open && !busy && !same, true, Modifier.weight(1f)) { save(look) }
        }
    }
}

@Composable
private fun Preview(name: String, look: NameLook) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1B2133), Ink))).border(1.dp, Edge, RoundedCornerShape(20.dp)).padding(horizontal = 18.dp, vertical = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Box(Modifier.height(84.dp), Alignment.Center) { NameText(name, look, 34f, Bright, min = 16f) }
    // ukuran sebenarnya di chat
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp)) {
        NameText(name, look, 13f, Bright)
        Text("Begini namamu di chat", Modifier.background(Color(0xFF232A3B), RoundedCornerShape(4.dp, 14.dp, 14.dp, 14.dp)).padding(horizontal = 12.dp, vertical = 8.dp), color = Bright, fontSize = 13.5.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun Group(title: String, note: String? = null, body: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = Bright, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (note != null) Text(note, color = Faint, fontSize = 12.sp)
    }
    body()
}

/** Kisi pilihan yang jumlah kolomnya mengikuti lebar tempatnya. */
@Composable
private fun <T> Tiles(list: List<T>, least: Dp, tall: Dp, on: (T) -> Boolean, label: (T) -> String, onPick: (T) -> Unit, cell: @Composable (T, Boolean) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val cols = ((maxWidth + 8.dp) / (least + 8.dp)).toInt().coerceAtLeast(2); val shape = RoundedCornerShape(14.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.chunked(cols).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { x ->
                    val sel = on(x)
                    Box(
                        Modifier.weight(1f).height(tall).clip(shape).background(Ink).border(if (sel) 2.dp else 1.dp, if (sel) Gold else Edge, shape).semantics { selected = sel; contentDescription = label(x) }.clickable { onPick(x) }.padding(horizontal = 8.dp),
                        Alignment.Center,
                    ) { cell(x, sel) }
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Contoh tiap efek adalah namanya sendiri, dengan huruf yang sedang dipilih. */
@Composable
private fun Effects(list: List<NameFx>, look: NameLook, level: Int, onPick: (NameLook) -> Unit) =
    Tiles(list, 104.dp, 66.dp, { it == look.fx }, { x -> x.title + if (level < NameLooks.need(x)) ", terbuka di level ${NameLooks.need(x)}" else "" }, { onPick(look.copy(fx = it)) }) { x, _ ->
        val need = NameLooks.need(x); val shut = level < need
        FxWhenVisible { Box(if (shut) Modifier.padding(bottom = 15.dp).alpha(.8f) else Modifier) { NameText(x.title, look.copy(fx = x), 18f, Bright, min = 11f) } }
        if (shut) Box(Modifier.fillMaxWidth().height(66.dp).padding(bottom = 6.dp), Alignment.BottomCenter) {
            Text("Lv. $need", Modifier.background(Color(0xE6232A3B), CircleShape).padding(horizontal = 7.dp, vertical = 1.dp), color = Faint, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }

@Composable
private fun Swatches(now: Int, onPick: (Int) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp)) {
    NameLook.COLORS.forEach { c ->
        val sel = c == now
        Box(
            Modifier.weight(1f, fill = false).widthIn(max = 40.dp).aspectRatio(1f).clip(CircleShape).semantics { selected = sel; contentDescription = "Warna" }.clickable { onPick(c) }
                .border(2.dp, if (sel) Bright else Color.Transparent, CircleShape).padding(4.dp).background(Color(0xFF000000.toInt() or c), CircleShape).fillMaxWidth(),
        )
    }
}

@Composable
private fun Action(text: String, enabled: Boolean, main: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.height(48.dp).clip(RoundedCornerShape(15.dp)).background(if (main && enabled) Gold else Color(0xFF232A3B)).clickable(enabled, onClick = onClick), Alignment.Center,
) { Text(text, color = if (main && enabled) Color(0xFF14100A) else if (enabled) Bright else Faint, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
