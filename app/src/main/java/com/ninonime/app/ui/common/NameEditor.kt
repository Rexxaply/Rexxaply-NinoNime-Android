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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.ColorPick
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
    /** Warna yang sudah diatur untuk tiap efek, supaya tidak hilang saat melihat-lihat efek lain. */
    private val kept = HashMap<NameFx, List<Int>>()
    fun pick(l: NameLook) { touched = true; look = l; kept[l.fx] = l.colors }
    /** [look] memakai efek lain, dengan warna yang terakhir dipilih untuk efek itu. */
    fun with(fx: NameFx) = look.copy(fx = fx, colors = if (fx == look.fx) look.colors else kept[fx] ?: fx.palette)
    /** Pilihan dari server datang belakangan: ikuti selama belum ada yang diubah. */
    fun follow(l: NameLook?) { if (!touched) look = l ?: NameLook.START }
    fun reset() { touched = false; look = NameLooks.mine ?: NameLook.START }
}

private enum class NameTab(val title: String) { FONT("Huruf"), FX("Efek"), COLOR("Warna") }

/**
 * Pengaturan gaya nama, dipakai HP dan PC: pratinjau, tab huruf, efek, dan warna, lalu tombol simpan. Efek yang masih terkunci boleh dicoba, tapi baru bisa disimpan
 * sesudah levelnya cukup (server memeriksanya lagi). [scroll] = pilihannya menggulung sendiri di antara pratinjau dan tombolnya.
 */
@Composable
internal fun NameEditor(name: String, draft: NameDraft, scroll: Boolean, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(NameTab.FONT) }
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
    /** Huruf, efek yang sudah terbuka, dan warnanya diacak; selalu berbeda dari yang sekarang. */
    fun shuffle() {
        val fx = NameFx.entries.filter { it != NameFx.PLAIN && it != look.fx && level >= NameLooks.need(it) }.random()
        draft.pick(NameLook(NameFont.entries.filter { it != look.font }.random(), fx, fx.ready.random()))
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Preview(name, look)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).height(42.dp).background(Ink, CircleShape).padding(4.dp)) {
                NameTab.entries.forEach { t ->
                    val on = t == tab
                    Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(if (on) Color(0xFF2E3648) else Color.Transparent).semantics { selected = on }.clickable { tab = t }, Alignment.Center) {
                        Text(t.title, color = if (on) Bright else Faint, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
            Box(Modifier.height(42.dp).clip(CircleShape).background(Color(0xFF232A3B)).clickable(!busy) { shuffle() }.padding(horizontal = 16.dp), Alignment.Center) { Text("Acak", color = Bright, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
        val body: @Composable () -> Unit = {
            when (tab) {
                NameTab.FONT -> Tiles(NameFont.entries, 96.dp, 54.dp, { it == look.font }, { it.title }, { draft.pick(look.copy(font = it)) }) { f, _ -> NameText(f.title, NameLook(f, NameFx.PLAIN), 17f, Bright, min = 10f) }
                NameTab.FX -> Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Group("Sederhana") { Effects(NameFx.entries.filter { !it.special }, draft, level) }
                    Group("Spesial", "Terbuka seiring naik level") { Effects(NameFx.entries.filter { it.special }, draft, level) }
                }
                NameTab.COLOR -> Colors(look, draft::pick)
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
private fun Effects(list: List<NameFx>, draft: NameDraft, level: Int) =
    Tiles(list, 104.dp, 66.dp, { it == draft.look.fx }, { x -> x.title + if (level < NameLooks.need(x)) ", terbuka di level ${NameLooks.need(x)}" else "" }, { draft.pick(draft.with(it)) }) { x, _ ->
        val need = NameLooks.need(x); val shut = level < need
        FxWhenVisible { Box(if (shut) Modifier.padding(bottom = 15.dp).alpha(.8f) else Modifier) { NameText(x.title, draft.with(x), 18f, Bright, min = 11f) } }
        if (shut) Box(Modifier.fillMaxWidth().height(66.dp).padding(bottom = 6.dp), Alignment.BottomCenter) {
            Text("Lv. $need", Modifier.background(Color(0xE6232A3B), CircleShape).padding(horizontal = 7.dp, vertical = 1.dp), color = Faint, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }

/** Warna siap pakai, lalu tiap bagian efeknya bisa diatur bebas: digeser di bidang warna atau diketik kodenya. */
@Composable
private fun Colors(look: NameLook, onPick: (NameLook) -> Unit) {
    val fx = look.fx
    var part by remember(fx) { mutableIntStateOf(0) }
    val at = part.coerceIn(0, look.colors.lastIndex); val color = look.colors[at]
    var hsv by remember(fx, at) { mutableStateOf(ColorPick.hsv(color)) }; val now = ColorPick.follow(hsv, color)
    var typed by remember(fx, at) { mutableStateOf<String?>(null) }      // kode yang belum selesai diketik
    fun put(c: Int) = onPick(look.copy(colors = look.colors.toMutableList().also { it[at] = c and 0xFFFFFF }))
    fun move(c: ColorPick.Hsv) { hsv = c; typed = null; put(ColorPick.rgb(c)) }
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Group("Siap pakai") {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
                fx.ready.forEach { c ->
                    val sel = c == look.colors
                    Box(
                        Modifier.weight(1f, fill = false).widthIn(max = 44.dp).aspectRatio(1f).clip(CircleShape).semantics { selected = sel; contentDescription = "Warna siap pakai" }.clickable { typed = null; onPick(look.copy(colors = c)) }
                            .border(2.dp, if (sel) Bright else Color.Transparent, CircleShape).padding(4.dp).background(if (c.size == 1) SolidColor(solid(c[0])) else Brush.linearGradient(c.map(::solid)), CircleShape).fillMaxWidth(),
                    )
                }
            }
        }
        Group("Atur sendiri") {
            if (fx.parts.size > 1) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(7.dp)) {
                fx.parts.forEachIndexed { i, title ->
                    val on = i == at; val shape = RoundedCornerShape(14.dp)
                    Column(
                        Modifier.weight(1f).clip(shape).background(Ink).border(if (on) 2.dp else 1.dp, if (on) Gold else Edge, shape).semantics { selected = on }.clickable { part = i }.padding(vertical = 9.dp, horizontal = 4.dp),
                        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(24.dp).background(solid(look.colors[i]), CircleShape).border(1.dp, Color(0x33FFFFFF), CircleShape))
                        Text(title, color = if (on) Bright else Faint, fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            ColorField(now, 150.dp) { move(it) }
            HueBar(now) { move(it) }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).background(solid(color), CircleShape).border(1.dp, Color(0x33FFFFFF), CircleShape))
                val bad = typed?.let { ColorPick.parse(it, ColorPick.Format.HEX) == null } == true
                BasicTextField(
                    typed ?: ColorPick.text(color, ColorPick.Format.HEX),
                    { t -> val c = ColorPick.clean(t, ColorPick.Format.HEX); typed = c; ColorPick.parse(c, ColorPick.Format.HEX)?.let(::put) },
                    Modifier.weight(1f).semantics { contentDescription = "Kode warna" }, singleLine = true, cursorBrush = SolidColor(Gold),
                    textStyle = LocalTextStyle.current.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (bad) Color(0xFFFF6B70) else Bright),
                    decorationBox = { inner -> Box(Modifier.fillMaxWidth().height(42.dp).background(Ink, CircleShape).border(1.dp, Edge, CircleShape).padding(horizontal = 14.dp), Alignment.CenterStart) { inner() } },
                )
                val own = look.colors == fx.palette
                Box(Modifier.height(42.dp).clip(CircleShape).background(Color(0xFF232A3B)).clickable(!own) { typed = null; onPick(look.copy(colors = fx.palette)) }.padding(horizontal = 15.dp), Alignment.Center) {
                    Text("Warna asli", color = if (own) Faint else Bright, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

private fun solid(rgb: Int) = Color(0xFF000000.toInt() or rgb)

@Composable
private fun Action(text: String, enabled: Boolean, main: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.height(48.dp).clip(RoundedCornerShape(15.dp)).background(if (main && enabled) Gold else Color(0xFF232A3B)).clickable(enabled, onClick = onClick), Alignment.Center,
) { Text(text, color = if (main && enabled) Color(0xFF14100A) else if (enabled) Bright else Faint, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
