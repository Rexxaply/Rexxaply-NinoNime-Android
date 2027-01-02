package com.ninonime.app.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Jakarta
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Tutup keyboard & lepas fokus. Dipakai juga saat daftar mulai digulir. */
@Composable
fun rememberKeyboardDismiss(): () -> Unit {
    val fm = androidx.compose.ui.platform.LocalFocusManager.current
    val view = androidx.compose.ui.platform.LocalView.current
    return {
        fm.clearFocus()
        runCatching { (view.context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(view.windowToken, 0) }
    }
}

/**
 * Ketuk area kosong = tutup keyboard + lepas fokus. Dipasang di wadah paling luar: ketukan yang sudah dipakai anak (kolom teks, tombol, kartu, chip)
 * sudah dikonsumsi anak itu sehingga tidak sampai ke sini, dan geseran/gulir bukan ketukan, jadi tidak ada yang tertelan.
 */
fun Modifier.dismissKeyboardOnTap(): Modifier = composed {
    val dismiss = rememberKeyboardDismiss()
    pointerInput(Unit) { detectTapGestures(onTap = { dismiss() }) }
}

/** Wadah tulisan bayangan dan ketikan di kolom tanpa tinggi tetap: keduanya rata tengah dan wadahnya tidak ikut menciut saat bayangannya hilang. */
@Composable
internal fun FieldBox(content: @Composable () -> Unit) = Box(Modifier.heightIn(min = 24.dp), contentAlignment = Alignment.CenterStart) { content() }

/** Kolom isian bergaya NinoNime: label kecil di atas, kotak gelap membulat, garis emas saat fokus. */
@Composable
fun NnField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    password: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    hint: String? = null,
    hintColor: Color = Nn.Mu,
    leading: String? = null,
    textStyle: TextStyle? = null,
    /** Judul contoh yang diketik bergantian di [placeholder] selama kolomnya kosong dan tidak aktif (lihat [TypingHint]). */
    typing: List<String> = emptyList(),
    /** Tombol kecil di ujung kanan kolom. */
    trailing: (@Composable () -> Unit)? = null,
) {
    var show by remember { mutableStateOf(false) }
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    if (leading == "search") ReleaseFocusWithKeyboard(focused)
    Column(modifier.fillMaxWidth()) {
        if (label.isNotEmpty()) Text(label, style = MaterialTheme.typography.labelMedium, color = Nn.Mu, modifier = Modifier.padding(start = 2.dp, bottom = 6.dp))
        val style = textStyle ?: TextStyle(fontFamily = Jakarta, fontSize = 15.sp, color = Nn.Tx)
        BasicTextField(
            value = value, onValueChange = onChange, singleLine = true, textStyle = style,
            cursorBrush = SolidColor(Nn.Gold), interactionSource = src,
            keyboardOptions = keyboard, keyboardActions = actions,
            visualTransformation = if (password && !show) PasswordVisualTransformation() else VisualTransformation.None,
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0E141F))
                        .border(1.dp, if (focused) Nn.Gold.copy(alpha = .8f) else Nn.Line, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (leading != null) {
                        Icon(NnIcons.get(leading, 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
                        Box(Modifier.size(10.dp))
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) if (typing.isEmpty()) Text(placeholder, style = style.copy(color = Nn.Mu.copy(alpha = .7f))) else TypingHint(typing, placeholder, typing = !focused, style.copy(color = Nn.Mu.copy(alpha = if (focused) .45f else .7f)), Modifier.padding(start = 2.dp))
                        inner()
                    }
                    trailing?.invoke()
                    if (password) {
                        Icon(
                            NnIcons.get("eye"), contentDescription = if (show) "Sembunyikan password" else "Tampilkan password",
                            tint = if (show) Nn.Gold else Nn.Mu,
                            modifier = Modifier.size(22.dp).clickable(remember { MutableInteractionSource() }, null) { show = !show },
                        )
                    }
                }
            },
        )
        if (!hint.isNullOrEmpty()) Text(hint, style = MaterialTheme.typography.bodySmall, color = hintColor, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
    }
}

/** Tombol utama (merah) / sekunder (transparan bergaris). Mengecil sedikit saat ditekan. */
@Composable
fun NnButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true, busy: Boolean = false, enabled: Boolean = true, icon: String? = null) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val bg = if (primary) Nn.Red else Color.Transparent
    Row(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .graphicsLayer { val s = if (pressed) .97f else 1f; scaleX = s; scaleY = s; alpha = if (enabled) 1f else .5f }
            .clip(RoundedCornerShape(26.dp))
            .background(bg)
            .then(if (primary) Modifier else Modifier.border(1.dp, Nn.Line, RoundedCornerShape(26.dp)))
            .clickable(src, null, enabled = enabled && !busy, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        else {
            if (icon != null) { Icon(com.ninonime.app.ui.komik.KomikIcons.get(icon, 2f), null, tint = Color.White, modifier = Modifier.size(if (icon == com.ninonime.app.ui.komik.KomikIcons.READ) 19.dp else 17.dp)); Box(Modifier.size(8.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White, textAlign = TextAlign.Center)
        }
    }
}

/** Getar kiri-kanan (input salah). Panggil shake() dari coroutine. */
class Shaker { val x = Animatable(0f)
    suspend fun shake() { for (v in listOf(-12f, 10f, -7f, 5f, -2f, 0f)) x.animateTo(v, tween(55)) }
}

/** Tombol melayang kembali ke paling atas (muncul saat daftar sudah digulir ke bawah). */
@Composable
fun ScrollTopButton(visible: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.8f),
        exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.8f),
    ) {
        val src = remember { MutableInteractionSource() }
        val pressed by src.collectIsPressedAsState()
        Box(
            Modifier
                .size(46.dp)
                .graphicsLayer { val s = if (pressed) 0.92f else 1f; scaleX = s; scaleY = s }
                .shadow(10.dp, CircleShape)
                .clip(CircleShape)
                .background(Color(0xEB161F2E))
                .border(1.dp, Color(0x2EFFFFFF), CircleShape)
                .clickable(src, null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                NnIcons.get("down", 2.2f),
                contentDescription = "Kembali ke atas",
                tint = Nn.Tx,
                modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = 180f },
            )
        }
    }
}
