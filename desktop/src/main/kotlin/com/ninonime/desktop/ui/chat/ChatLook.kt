package com.ninonime.desktop.ui.chat

import com.ninonime.desktop.platform.WallPhoto
import kotlinx.coroutines.launch
import com.ninonime.desktop.ui.account.Plate
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.ColumnScope
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.ui.common.WallMakeTile
import com.ninonime.app.ui.common.WallEditor
import com.ninonime.app.ui.common.SetupTabs
import com.ninonime.app.ui.common.SetupTab
import com.ninonime.app.ui.common.PlatePicker
import com.ninonime.app.ui.common.PhotoWall
import com.ninonime.app.ui.common.PhotoDim
import com.ninonime.app.ui.common.OwnWallpaper
import com.ninonime.app.ui.common.BubblePicker
import com.ninonime.desktop.ui.party.RoundFace
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.account.Looks
import com.ninonime.app.ui.common.EnterPicker
import com.ninonime.app.ui.common.EnterCard
import com.ninonime.app.data.Entrance
import com.ninonime.app.data.Enters
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.ninonime.app.data.Account
import com.ninonime.app.data.ChatWall
import com.ninonime.app.data.NameLooks
import com.ninonime.app.ui.common.ChatWallpaper
import com.ninonime.app.ui.common.ChatWalls
import com.ninonime.app.ui.common.NameDraft
import com.ninonime.app.ui.common.NameEditor
import com.ninonime.app.ui.common.NameText
import com.ninonime.desktop.platform.Idle
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Tombol pengaturan chat di kepala panel, dengan pilihan latarnya. */
@Composable
internal fun ChatLook() = Box {
    var open by remember { mutableStateOf(false) }
    IconBtn("palette", "Pengaturan chat", tint = if (open) Nn.Tx else Nn.Mu) { open = true }
    if (open) Popup(Alignment.TopEnd, IntOffset(0, with(LocalDensity.current) { 48.dp.roundToPx() }), { open = false }, PopupProperties(focusable = true)) { ChatOptions() }
}

private enum class Sub { NAME, MAKE }

/** Isi pengaturan chat: latar, bubble, dan efek masuk; gaya nama dan latar buatan sendiri menggantikan isinya sementara. */
@Composable
internal fun ChatOptions() {
    var sub by remember { mutableStateOf<Sub?>(null) }; var tab by remember { mutableStateOf(SetupTab.WALL) }
    LaunchedEffect(Unit) { WallPhoto.load() }
    when (sub) {
        Sub.NAME -> NamePicker { sub = null }
        Sub.MAKE -> Inner("Buat latar sendiri", { sub = null }) { Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { WallEditor(remember { ChatWalls.draft }, Looks.moving, awake = { Idle.awake() }) { ChatWalls.pick(it); sub = null } } }
        null -> WallPicker(if (ChatWalls.photoOn || ChatWalls.own != null) null else ChatWalls.now, { sub = Sub.NAME }, ChatWalls::pick, tab == SetupTab.WALL) {
            SetupTabs(tab, Modifier.padding(top = 14.dp)) { tab = it }
            Box(Modifier.padding(top = 14.dp)) { when (tab) { SetupTab.WALL -> MakeRow { sub = Sub.MAKE }; SetupTab.BUBBLE -> BubblePicker(Looks.moving); SetupTab.ENTER -> EnterBlock() } }
        }
    }
}

/** Latar buatan sendiri dan foto, di atas latar siap pakai. */
@Composable
private fun MakeRow(onMake: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val scope = rememberCoroutineScope(); val photo = ChatWalls.photo; val o = ChatWalls.own
    val open = { scope.launch { WallPhoto.choose() }; Unit }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WallMakeTile("Buatanmu", !ChatWalls.photoOn && o != null, Modifier.weight(1f), if (o == null) "Buat\nsendiri" else "Ubah", onMake) { if (o != null) OwnWallpaper(o, Looks.moving, Modifier.fillMaxSize(), view = 340f, awake = { Idle.awake() }) }
        WallMakeTile("Foto", ChatWalls.photoOn, Modifier.weight(1f), if (photo == null) "Dari\nPC" else if (ChatWalls.photoOn) "Dipakai" else "Pakai", { if (photo == null) open() else ChatWalls.usePhoto(null) }) { if (photo != null) PhotoWall(photo, ChatWalls.dim, Modifier.fillMaxSize()) }
        Box(Modifier.weight(1f))
    }
    if (ChatWalls.photoOn && photo != null) PhotoDim(onChange = open) { WallPhoto.drop() }
}

/** Halaman di dalam pengaturan chat, dengan tombol kembali. */
@Composable
private fun Inner(title: String, onBack: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.width(380.dp).heightIn(max = 700.dp).background(Nn.S2, shape).border(1.dp, Nn.Line, shape).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { IconBtn("back", "Kembali", size = 34.dp, onClick = onBack); Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        body()
    }
}

@Composable
private fun NamePicker(onBack: () -> Unit) { val draft = remember { NameDraft() }; Inner("Gaya nama", onBack) { NameEditor(Account.displayName, draft, scroll = true, Modifier.weight(1f, fill = false)) } }

@Composable
internal fun WallPicker(now: ChatWall?, onName: () -> Unit, onPick: (ChatWall) -> Unit, tiles: Boolean = true, more: @Composable () -> Unit = {}) {
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.width(348.dp).heightIn(max = 620.dp).background(Nn.S2, shape).border(1.dp, Nn.Line, shape).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Pengaturan chat", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("Pilihanmu ikut terpasang di HP dan PC. Khusus foto latar, hanya tersimpan di perangkat ini.", Modifier.padding(top = 3.dp, bottom = 14.dp), fontSize = 12.5.sp, lineHeight = 18.sp, color = Nn.Mu)
        val src = remember { MutableInteractionSource() }; val cell = RoundedCornerShape(13.dp)
        Row(Modifier.fillMaxWidth().press(src, cell, onClick = onName).background(if (src.hovered()) Nn.S1 else Color.Transparent).border(1.dp, Nn.Line, cell).padding(horizontal = 13.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Gaya nama", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                Text("Terlihat oleh semua orang", fontSize = 12.sp, color = Nn.Mu)
            }
            NameText(Account.displayName, NameLooks.mine, 14f, Nn.Tx, Modifier.widthIn(max = 120.dp)); Ic("chev", size = 14.dp, tint = Nn.Mu)
        }
        more()
        if (tiles) Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp)) {
            ChatWall.entries.chunked(3).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { w -> Tile(w, w == now, Modifier.weight(1f)) { onPick(w) } } } }
        }
    }
}

/** Nameplate memenuhi kartu masuk. */
@Composable
internal fun PlateArt(c: CosmeticItem, move: Boolean) = Plate(c, Modifier.fillMaxSize(), move)

/** Efek masuk; kartunya berisi nama dan foto sendiri. */
@Composable
private fun EnterBlock() = Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
    val me = Person.me(); remember { Enters.load() }; val plate = Enters.plateOf(Enters.plate)
    EnterPicker(if (Enters.plate.isEmpty()) Enters.mine else null, sample = { EnterCard(Entrance("", me.name, me.avatar, Enters.mine), !Looks.moving, face = { RoundFace(me.name, me.avatar, 36f) }, item = plate, plate = { PlateArt(it, Looks.moving) }) { NameText(me.name, NameLooks.mine, 16f, Color.White) } }, onPick = Enters::pick)
    PlatePicker(onShop = null) { c -> PlateArt(c, false) }
}

@Composable
private fun Tile(w: ChatWall, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val shape = RoundedCornerShape(13.dp)
    Column(modifier.semantics { selected = on }.press(src, shape, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(.68f).clip(shape)) {
            // yang bergerak hanya diputar saat didekati atau sedang dipakai
            ChatWallpaper(w, on || src.hovered(), Modifier.fillMaxSize(), view = 340f, awake = { Idle.awake() })
            Box(Modifier.fillMaxSize().border(if (on) 2.5.dp else 1.dp, if (on) Nn.Red else if (src.hovered()) Nn.Mu else Nn.Line, shape))
            if (w.moves) Text("Bergerak", Modifier.align(Alignment.BottomStart).padding(6.dp).background(Nn.Bg.copy(alpha = .7f), CircleShape).padding(horizontal = 7.dp, vertical = 2.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            if (on) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(21.dp).background(Nn.Red, CircleShape), Alignment.Center) { Ic("check", "Dipakai", 13.dp, Color.White) }
        }
        Text(w.title, Modifier.padding(start = 2.dp, end = 2.dp, top = 6.dp, bottom = 2.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (on || src.hovered()) Nn.Tx else Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
