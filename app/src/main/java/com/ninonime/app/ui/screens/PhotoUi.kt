package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Media
import com.ninonime.app.data.PendingPhoto
import com.ninonime.app.data.Photo
import com.ninonime.app.data.Sticker
import com.ninonime.app.ui.theme.Jakarta
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/** Pemilih foto dari galeri: foto langsung dikompres di HP (WebP) dan diberikan ke [onReady]. */
@Stable
class PhotoPicker internal constructor(private val launch: () -> Unit, private val busyState: MutableState<Boolean>) {
    val busy: Boolean get() = busyState.value
    fun pick() { if (!busy) launch() }
}

@Composable
fun rememberPhotoPicker(onReady: (PendingPhoto) -> Unit): PhotoPicker {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val busy = remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy.value = true
        scope.launch {
            val r = runCatching { Media.preparePhoto(ctx, uri) }
            busy.value = false
            val p = r.getOrNull()
            if (p != null) onReady(p)
            else com.ninonime.app.ui.common.NnToast.show((r.exceptionOrNull() as? ApiError)?.message ?: "Foto tidak bisa dibuka.")
        }
    }
    return remember { PhotoPicker({ launcher.launch("image/*") }, busy) }
}

/** Tombol galeri kecil (kotak) untuk kolom tulis. */
@Composable
internal fun PhotoButton(picker: PhotoPicker, sz: Dp = 46.dp) {
    val shape = RoundedCornerShape(15.dp)
    Box(
        Modifier.size(sz).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable { picker.pick() },
        contentAlignment = Alignment.Center,
    ) {
        if (picker.busy) CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        else Icon(NnIcons.get("image", 2f), "Kirim foto", tint = Nn.Gold, modifier = Modifier.size(21.dp))
    }
}

/** Pratinjau foto yang akan dikirim, dengan tombol buang. */
@Composable
internal fun PendingPhotoChip(p: PendingPhoto, onRemove: () -> Unit) {
    Box(Modifier.padding(top = 6.dp, end = 6.dp)) {
        Image(
            p.bitmap.asImageBitmap(), "Foto yang akan dikirim", contentScale = ContentScale.Crop,
            modifier = Modifier.size(76.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, Nn.Line, RoundedCornerShape(14.dp)),
        )
        Box(
            Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).size(24.dp).clip(CircleShape).background(Color(0xE6000000)).clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) { Icon(NnIcons.get("x", 2.4f), "Buang foto", tint = Color.White, modifier = Modifier.size(12.dp)) }
    }
}

/** Foto di dalam pesan/komentar: tempat sesuai rasio aslinya (tidak "loncat" saat termuat). Ketuk → layar penuh. */
@Composable
internal fun PhotoBox(photo: Photo, maxW: Dp, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    var failed by remember(photo.key) { mutableStateOf(false) }
    Box(
        modifier.widthIn(max = maxW).fillMaxWidth().aspectRatio(photo.ratio).heightIn(max = 340.dp)
            .clip(RoundedCornerShape(14.dp)).background(Nn.S2).clickable(enabled = !failed, onClick = onOpen),
        contentAlignment = Alignment.Center,
    ) {
        if (failed) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(NnIcons.get("image", 2f), null, tint = Nn.Mu, modifier = Modifier.size(22.dp))
            Text("Foto tidak tersedia", fontSize = 11.sp, color = Nn.Mu, modifier = Modifier.padding(top = 4.dp))
        } else AsyncImage(photo.url, "Foto", Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { failed = true })
    }
}

/** Penampil foto layar penuh: cubit/ketuk dua kali untuk memperbesar, geser saat diperbesar. */
@Composable
internal fun PhotoViewer(url: String, onClose: () -> Unit) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var off by remember { mutableStateOf(Offset.Zero) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(
                url, "Foto", contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { if (zoom > 1.05f) { zoom = 1f; off = Offset.Zero } else zoom = 2.5f })
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, z, _ ->
                            zoom = (zoom * z).coerceIn(1f, 6f)
                            val lim = Offset(size.width * (zoom - 1) / 2f, size.height * (zoom - 1) / 2f)
                            off = if (zoom <= 1f) Offset.Zero
                            else Offset((off.x + pan.x).coerceIn(-lim.x, lim.x), (off.y + pan.y).coerceIn(-lim.y, lim.y))
                        }
                    }
                    .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = off.x; translationY = off.y },
            )
            Box(
                Modifier.statusBarsPadding().padding(10.dp).size(42.dp).clip(CircleShape).background(Color(0x99000000)).clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(NnIcons.get("x", 2.2f), "Tutup", tint = Color.White, modifier = Modifier.size(18.dp)) }
        }
    }
}

/**
 * Kolom tulis komentar: teks multi-baris (geser untuk melihat semua) + stiker + foto + kirim.
 * [onSend] mengembalikan true bila terkirim (kolom lalu dikosongkan). [onCancel] ≠ null → tombol Batal (balasan di tempat).
 * [autoFocus] → keyboard langsung terbuka. [onSticker] → tombol stiker di dalam kolom; stiker langsung terkirim saat dipilih dan ketikannya tidak hilang.
 */
@Composable
internal fun CommentComposer(
    placeholder: String, onSend: suspend (String, PendingPhoto?) -> Boolean,
    modifier: Modifier = Modifier, onCancel: (() -> Unit)? = null, autoFocus: Boolean = false, leading: (@Composable () -> Unit)? = null,
    prefix: String? = null, onSticker: (suspend (Sticker) -> Boolean)? = null,
) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<PendingPhoto?>(null) }
    var sending by remember { mutableStateOf(false) }
    var stickers by remember { mutableStateOf(false) }
    val picker = rememberPhotoPicker { photo = it }
    val focus = remember { FocusRequester() }
    LaunchedEffect(autoFocus) { if (autoFocus) runCatching { focus.requestFocus() } }

    fun send() {
        if (sending || (text.isBlank() && photo == null)) return
        sending = true
        scope.launch {
            if (onSend(text.trim(), photo)) { text = ""; photo = null }
            sending = false
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        photo?.let { p -> Row(Modifier.padding(start = if (leading != null) 44.dp else 0.dp)) { PendingPhotoChip(p) { photo = null } } }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            leading?.let { Box(Modifier.padding(bottom = 5.dp)) { it() } }
            val shape = RoundedCornerShape(16.dp)
            Box(
                Modifier.weight(1f).heightIn(min = 46.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                // [prefix] "@nama": tampil sejak mengetik, persis seperti hasil balasan nanti (tidak ikut terkirim sebagai teks)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    if (prefix != null) Text(
                        "$prefix ", fontSize = 14.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold, maxLines = 1,
                    )
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) Text(placeholder, fontSize = 14.5.sp, color = Nn.Mu.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicTextField(
                            value = text, onValueChange = { if (it.length <= 300) text = it },
                            textStyle = TextStyle(fontFamily = Jakarta, fontSize = 14.5.sp, lineHeight = 20.sp, color = Nn.Tx),
                            cursorBrush = SolidColor(Nn.Gold), maxLines = 5,
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    }
                    if (onSticker != null) Box(Modifier.padding(start = 6.dp).size(22.dp).clip(CircleShape).clickable(enabled = !sending) { stickers = true }, Alignment.Center) {
                        Icon(NnIcons.get("smile", 2f), "Stiker", tint = Nn.Gold, modifier = Modifier.fillMaxSize())
                    }
                }
            }
            PhotoButton(picker)
            val ok = (text.isNotBlank() || photo != null) && !sending
            Box(
                Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(if (ok) Nn.Red else Nn.S2).clickable(enabled = ok) { send() },
                contentAlignment = Alignment.Center,
            ) {
                if (sending) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                else Icon(NnIcons.get("send", 2f), "Kirim", tint = if (ok) Color.White else Nn.Mu, modifier = Modifier.size(20.dp))
            }
        }
        if (onCancel != null || text.length >= 250) Row(verticalAlignment = Alignment.CenterVertically) {
            if (text.length >= 250) Text("${text.length}/300", fontSize = 11.sp, color = if (text.length >= 300) Nn.RedT else Nn.Mu)
            Box(Modifier.weight(1f))
            if (onCancel != null) Text(
                "Batal", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = !sending, onClick = onCancel).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
    if (stickers && onSticker != null) StickerPanel(
        onPick = { s -> stickers = false; if (!sending) { sending = true; scope.launch { try { onSticker(s) } finally { sending = false } } } },
        onClose = { stickers = false },
    )
}
