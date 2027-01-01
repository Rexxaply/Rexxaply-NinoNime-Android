package com.ninonime.app.ui.screens

import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import com.ninonime.app.ui.common.WallMakeTile
import com.ninonime.app.ui.common.WallEditor
import com.ninonime.app.ui.common.SetupTabs
import com.ninonime.app.ui.common.SetupTab
import com.ninonime.app.ui.common.PlatePicker
import com.ninonime.app.ui.common.PhotoWall
import com.ninonime.app.ui.common.PhotoDim
import com.ninonime.app.ui.common.OwnWallpaper
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.BubblePicker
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.ChatWall
import com.ninonime.app.data.Enters
import com.ninonime.app.data.Entrance
import com.ninonime.app.data.Social
import com.ninonime.app.ui.common.EnterCard
import com.ninonime.app.ui.common.EnterPicker
import com.ninonime.app.data.NameLooks
import com.ninonime.app.ui.common.ChatWallpaper
import com.ninonime.app.ui.common.ChatWalls
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.reduceMotion
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Pengaturan Chat Publik: latar yang dipilih langsung terpasang. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatWallSheet(onClose: () -> Unit) {
    val still = reduceMotion()
    var naming by remember { mutableStateOf(false) }; var making by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(SetupTab.WALL) }
    val ctx = LocalContext.current; val pickPhoto = rememberWallPicker(); val openTab = LocalOpenTab.current
    LaunchedEffect(Unit) { WallPhoto.load(ctx) }
    ModalBottomSheet(
        onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(Color(0xFF3A3F52))) },
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * .82f).dp).navigationBarsPadding()) {
            val cols = ((maxWidth.value - 40f) / 118f).toInt().coerceIn(3, 6)
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                Text("Pengaturan chat", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp))
                Text("Semua pilihan di sini ikut terpasang di HP dan PC.", fontSize = 13.sp, lineHeight = 18.sp, color = Nn.Mu, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
                NameRow { naming = true }
                SetupTabs(tab, Modifier.padding(top = 14.dp, bottom = 14.dp)) { tab = it }
                when (tab) {
                    SetupTab.WALL -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        val photo = ChatWalls.photo
                        if (ChatWalls.photoOn && photo != null) PhotoDim(onChange = pickPhoto) { WallPhoto.drop(ctx) }
                        // dua ubin pertama: buatan sendiri dan foto
                        (listOf("own", "photo") + ChatWall.entries).chunked(cols).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { w ->
                                    val m = Modifier.weight(1f); val plain = !ChatWalls.photoOn && ChatWalls.own == null
                                    when (w) {
                                        "own" -> { val o = ChatWalls.own; WallMakeTile("Buatanmu", !ChatWalls.photoOn && o != null, m, if (o == null) "Buat\nsendiri" else "Ubah", { making = true }) { if (o != null) OwnWallpaper(o, !still, Modifier.fillMaxSize(), view = 340f) } }
                                        "photo" -> WallMakeTile("Foto", ChatWalls.photoOn, m, if (photo == null) "Dari\ngaleri" else if (ChatWalls.photoOn) "Dipakai" else "Pakai", { if (photo == null) pickPhoto() else ChatWalls.usePhoto(null) }) { if (photo != null) PhotoWall(photo, ChatWalls.dim, Modifier.fillMaxSize()) }
                                        is ChatWall -> WallTile(w, plain && w == ChatWalls.now, !still, m) { ChatWalls.pick(w) }
                                    }
                                }
                                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    SetupTab.BUBBLE -> BubblePicker(!still)
                    SetupTab.ENTER -> Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                        val face = Social.myAvatar; val plate = Enters.plateOf(Enters.plate)
                        EnterPicker(if (Enters.plate.isEmpty()) Enters.mine else null, sample = {
                            EnterCard(Entrance("", Account.displayName, face, Enters.mine), still, face = { Avatar(Account.displayName, face, 36) }, item = plate, plate = { NameplateBg(it, Modifier.fillMaxSize(), animated = !still, cover = true) }) { NameText(Account.displayName, NameLooks.mine, 16f, Color.White) }
                        }, onPick = Enters::pick)
                        PlatePicker(onShop = { onClose(); AkunStore.page = "store"; openTab("akun") }) { c -> NameplateBg(c, Modifier.fillMaxSize(), animated = false, cover = true) }
                    }
                }
            }
        }
    }
    if (naming) NameStyleSheet { naming = false }
    if (making) WallMakeSheet { making = false }
}

/** Jalan pintas ke gaya nama; itu yang dilihat semua orang di chat. */
@Composable
private fun NameRow(onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().clip(shape).border(1.dp, Nn.Line, shape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Gaya nama", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Huruf, warna, dan efek. Terlihat oleh semua orang.", fontSize = 12.sp, lineHeight = 16.sp, color = Nn.Mu)
        }
        NameText(Account.displayName, NameLooks.mine, 15f, Nn.Tx, Modifier.widthIn(max = 110.dp))
        Icon(NnIcons.get("chev", 2f), null, tint = Nn.Mu, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun WallTile(w: ChatWall, on: Boolean, moving: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(shape).semantics { selected = on }.clickable(onClickLabel = "Pakai latar ini", onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(.64f).clip(shape)) {
            ChatWallpaper(w, moving, Modifier.fillMaxSize(), view = 340f)
            Box(Modifier.fillMaxSize().border(if (on) 2.5.dp else 1.dp, if (on) Nn.Red else Nn.Line, shape))
            if (w.moves) Text(
                "Bergerak", fontSize = 9.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1,
                modifier = Modifier.align(Alignment.BottomStart).padding(7.dp).clip(CircleShape).background(Color(0xB30B1018)).padding(horizontal = 7.dp, vertical = 3.dp),
            )
            if (on) Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(22.dp).clip(CircleShape).background(Nn.Red), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("check", 3f), "Dipakai", tint = Color.White, modifier = Modifier.size(13.dp))
            }
        }
        Text(w.title, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (on) Nn.Tx else Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 3.dp, end = 3.dp, top = 7.dp, bottom = 3.dp))
    }
}

/** Membuat latar sendiri, di atas pengaturan chat. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WallMakeSheet(onClose: () -> Unit) = ModalBottomSheet(
    onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(Color(0xFF3A3F52))) },
) {
    Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * .88f).dp).navigationBarsPadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 16.dp), Arrangement.spacedBy(14.dp)) {
        Text("Buat latar sendiri", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp))
        WallEditor(remember { ChatWalls.draft }, !reduceMotion()) { ChatWalls.pick(it); onClose() }
    }
}
