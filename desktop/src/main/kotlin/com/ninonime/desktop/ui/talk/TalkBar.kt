package com.ninonime.desktop.ui.talk

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.PendingPhoto
import com.ninonime.desktop.nav.InputKind
import com.ninonime.desktop.social.MAX_TEXT
import com.ninonime.desktop.social.Photos
import com.ninonime.desktop.theme.Jakarta
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn

/**
 * Kolom tulis chat dan komentar. Enter mengirim, Shift+Enter baris baru, Ctrl+V juga menempel gambar.
 * Foto juga bisa diseret ke sini. [prefix] = "@nama" yang akan mengawali balasan; [keys] menerima tombol lebih dulu (daftar saran);
 * [intake] diisi bila tempat melepas fotonya lebih luas dari kolom ini; [extra] = tombol tambahan; [above] = lampiran lain di atas tulisannya, dan
 * [armed] = lampiran itu sudah cukup untuk dikirim tanpa tulisan.
 */
@Composable
internal fun TalkBar(
    value: TextFieldValue, onValue: (TextFieldValue) -> Unit, hint: String, photo: PendingPhoto?, onPhoto: (PendingPhoto?) -> Unit, sending: Boolean, onSend: () -> Unit,
    modifier: Modifier = Modifier, focus: FocusRequester = remember { FocusRequester() }, prefix: String? = null, keys: (KeyEvent) -> Boolean = { false }, intake: PhotoIntake? = null, armed: Boolean = false, above: @Composable () -> Unit = {}, extra: @Composable RowScope.() -> Unit = {},
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val manager = LocalFocusManager.current
    val own = rememberPhotoIntake(onPhoto); val photos = intake ?: own
    var over by remember { mutableStateOf(false) }
    DisposableEffect(focused) {
        val leave = { manager.clearFocus() }
        if (focused) InputKind.leave = leave
        onDispose { if (InputKind.leave === leave) InputKind.leave = null }
    }
    val shape = RoundedCornerShape(22.dp)
    Column(modifier.fillMaxWidth().then(if (intake == null) Modifier.photoDrop(own) { over = it } else Modifier).background(if (over) Nn.S2 else Nn.S1, shape).border(if (over) 2.dp else 1.dp, if (over) Nn.Gold else if (focused) Nn.Gold.copy(alpha = .75f) else Nn.Line, shape)) {
        above()
        if (photo != null) Box(Modifier.padding(start = 12.dp, top = 12.dp)) {
            Image(photo.image, "Foto yang akan dikirim", Modifier.size(84.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            IconBtn("x", "Buang foto", Modifier.align(Alignment.TopEnd).padding(4.dp).background(Color(0xCC000000), CircleShape), Color.White, 28.dp) { onPhoto(null) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 4.dp), verticalAlignment = Alignment.Bottom) {
            if (photos.busy) Box(Modifier.size(40.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(17.dp), Nn.Gold, 2.dp) }
            else IconBtn("image", "Lampirkan foto", tint = if (photo != null) Nn.Gold else Nn.Soft, size = 40.dp) { Photos.choose()?.let { f -> photos.take { Photos.prepare(f) } } }
            Row(Modifier.weight(1f).heightIn(min = 40.dp).padding(horizontal = 4.dp, vertical = 9.dp), Arrangement.spacedBy(6.dp)) {
                if (prefix != null) Text(prefix, fontSize = 14.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1)
                Box(Modifier.weight(1f), Alignment.CenterStart) {
                    if (value.text.isEmpty() && prefix == null) Text(if (over) "Lepas foto di sini" else hint, fontSize = 14.5.sp, lineHeight = 21.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicTextField(
                        value, { if (it.text.length <= MAX_TEXT) onValue(it) },
                        Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = hint }.onPreviewKeyEvent { e ->
                            when {
                                keys(e) -> true
                                e.type != KeyEventType.KeyDown -> false
                                e.key == Key.Enter || e.key == Key.NumPadEnter -> { if (e.isShiftPressed) value.typed("\n")?.let(onValue) else onSend(); true }
                                e.key == Key.V && e.isCtrlPressed -> { val b = Photos.copied(); if (b != null) photos.take { Photos.pack(b) }; b != null }
                                else -> false
                            }
                        },
                        maxLines = 5, interactionSource = src, cursorBrush = SolidColor(Nn.Gold), textStyle = TextStyle(fontFamily = Jakarta, fontSize = 14.5.sp, lineHeight = 21.sp, color = Nn.Tx),
                    )
                }
            }
            extra()
            val ready = (value.text.isNotBlank() || photo != null || armed) && !sending
            if (sending) Box(Modifier.size(40.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(17.dp), Nn.RedT, 2.dp) }
            else IconBtn("send", "Kirim", if (ready) Modifier.background(Nn.Red, CircleShape) else Modifier, Color.White, 40.dp, ready, onSend)
        }
        if (value.text.length >= MAX_TEXT - 50) Text("${value.text.length}/$MAX_TEXT", Modifier.align(Alignment.End).padding(end = 12.dp, bottom = 6.dp), fontSize = 12.sp, color = if (value.text.length >= MAX_TEXT) Nn.RedT else Nn.Mu)
    }
}

/** [s] menggantikan yang sedang dipilih; null bila terlalu panjang. */
internal fun TextFieldValue.typed(s: String): TextFieldValue? {
    val next = text.substring(0, selection.min) + s + text.substring(selection.max)
    return if (next.length > MAX_TEXT) null else TextFieldValue(next, TextRange(selection.min + s.length))
}
