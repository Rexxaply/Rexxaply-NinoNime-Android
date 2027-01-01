package com.ninonime.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ChatMsg
import com.ninonime.app.data.ChatShare
import com.ninonime.app.data.PendingPhoto
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.SharePending
import com.ninonime.app.ui.common.SharePicker
import com.ninonime.app.ui.theme.Jakarta
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/**
 * Kolom tulis Chat Publik: satu kotak berisi stiker, tulisan, kartu anime, dan foto; tombol kirim di luarnya. Yang akan ikut terkirim (balasan, foto,
 * kartu anime) tampil di bagian atas kotaknya.
 */
@Composable
internal fun ChatWriteBar(
    input: TextFieldValue, onInput: (TextFieldValue) -> Unit, focus: FocusRequester, picker: PhotoPicker, sending: Boolean,
    reply: ChatMsg?, onDropReply: () -> Unit, photo: PendingPhoto?, onDropPhoto: () -> Unit, share: ChatShare?, onDropShare: () -> Unit,
    onSticker: () -> Unit, onShare: () -> Unit, onSend: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }; val focused by src.collectIsFocusedAsState()
    val edge by animateColorAsState(if (focused) Nn.Gold.copy(alpha = .55f) else Nn.Line, tween(220), label = "tepi")
    val shape = RoundedCornerShape(24.dp)
    Row(Modifier.fillMaxWidth().background(Nn.Bg).navigationBarsPadding().padding(horizontal = 10.dp, vertical = 9.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
        Column(Modifier.weight(1f).clip(shape).background(Nn.S1).border(1.dp, edge, shape)) {
            if (reply != null || photo != null || share != null) Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 11.dp, bottom = 3.dp), Arrangement.spacedBy(9.dp)) {
                reply?.let { ChatReplyBar(it, onDropReply) }
                share?.let { SharePending(it, { url, title, m -> CoverImage(url, title, m) }, onDrop = onDropShare) }
                photo?.let { PendingPhotoChip(it, onDropPhoto) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp), verticalAlignment = Alignment.Bottom) {
                Tool("smile", "Stiker", onClick = onSticker)
                // tumbuh sampai 5 baris, lalu isinya bisa digeser dari awal sampai akhir
                Box(Modifier.weight(1f).heightIn(min = 42.dp).padding(horizontal = 4.dp, vertical = 10.dp), Alignment.CenterStart) {
                    if (input.text.isEmpty()) Text(if (share != null || photo != null) "Tambah keterangan" else if (reply != null) "Tulis balasan" else "Tulis pesan", fontSize = 15.sp, lineHeight = 21.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicTextField(
                        value = input, onValueChange = { if (it.text.length <= 300) onInput(it) }, interactionSource = src,
                        textStyle = TextStyle(fontFamily = Jakarta, fontSize = 15.sp, lineHeight = 21.sp, color = Nn.Tx), cursorBrush = SolidColor(Nn.Gold), maxLines = 5,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                Tool("film", "Kirim rekomendasi anime", on = share != null, onClick = onShare)
                Tool("image", "Kirim foto", on = photo != null, busy = picker.busy) { picker.pick() }
            }
            if (input.text.length >= 250) Text("${input.text.length}/300", fontSize = 11.sp, color = if (input.text.length >= 300) Nn.RedT else Nn.Mu, modifier = Modifier.align(Alignment.End).padding(end = 16.dp, bottom = 7.dp))
        }
        val ready = (input.text.isNotBlank() || photo != null || share != null) && !sending
        val fill by animateColorAsState(if (ready || sending) Nn.Red else Nn.S1, tween(220), label = "kirim"); val grow by animateFloatAsState(if (ready) 1f else .94f, tween(220), label = "besar")
        Box(Modifier.size(50.dp).graphicsLayer { scaleX = grow; scaleY = grow }.clip(CircleShape).background(fill).border(1.dp, if (ready || sending) Color.Transparent else Nn.Line, CircleShape).clickable(enabled = ready, onClick = onSend), Alignment.Center) {
            if (sending) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(19.dp))
            else Icon(NnIcons.get("send", 1.9f), "Kirim", tint = if (ready) Color.White else Nn.Mu, modifier = Modifier.size(21.dp))
        }
    }
}

/** Ikon di dalam kotak tulis; semuanya sama besar dan sama tebal. [on] = isinya sedang menunggu dikirim. */
@Composable
private fun Tool(icon: String, desc: String, on: Boolean = false, busy: Boolean = false, onClick: () -> Unit) {
    val tint by animateColorAsState(if (on) Nn.Gold else Nn.Soft.copy(alpha = .8f), tween(220), label = "ikon")
    Box(Modifier.size(42.dp).clip(CircleShape).clickable(enabled = !busy, onClick = onClick), Alignment.Center) {
        if (busy) CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(18.dp)) else Icon(NnIcons.get(icon, 1.8f), desc, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** Memilih anime yang akan direkomendasikan di chat. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatShareSheet(onPick: (ChatShare) -> Unit, onClose: () -> Unit) = ModalBottomSheet(
    onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(Color(0xFF3A3F52))) },
) {
    Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight(.88f).navigationBarsPadding().imePadding().padding(horizontal = 20.dp)) {
        Text("Rekomendasikan anime", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
        SharePicker({ url, title, m -> CoverImage(url, title, m) }, Modifier.weight(1f).fillMaxWidth(), onPick = onPick)
    }
}
