package com.ninonime.app.ui.auth

import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.CubicBezierEasing
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.R
import com.ninonime.app.data.Account
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.common.Shaker
import com.ninonime.app.ui.theme.Jakarta
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Nomor bot WhatsApp pembuat keypass (sama dengan WA_BOT di config.js versi web). */
private const val WA_BOT = "6285190814446"

/** Format saat mengetik → NK-ABCD-EFGH-JKLM. Mengembalikan (teks, lengkap 12 karakter?). Sama dengan fmtKeypass versi web. */
fun fmtKeypass(input: String): Pair<String, Boolean> {
    val all = input.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
    val pre = all.startsWith("NK") && all.length != 12
    val body = (if (pre) all.drop(2) else all).take(12)
    val text = (if (pre) (if (body.isNotEmpty()) "NK-" else "NK") else "") + body.chunked(4).joinToString("-")
    return text to (body.length == 12)
}

/**
 * Gerbang keypass: akun yang sudah masuk tapi belum punya keypass. Tulis 12 karakter → langsung diperiksa;
 * salah → pesan + getar; benar → NinoNime terbuka. "Belum mempunyai keypass" → WhatsApp bot dengan kode aktivasi.
 */
@Composable
fun GateScreen() {
    var code by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(0) }    // 0 biasa, 2 menunggu, 1 benar, -1 salah
    var busy by remember { mutableStateOf(false) }
    val shaker = remember { Shaker() }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    val density = LocalDensity.current.density

    fun check() {
        if (busy) return
        busy = true; msg = "Memeriksa…"; kind = 2
        scope.launch {
            try {
                Account.redeem(code)
                msg = "Keypass benar. Membuka NinoNime…"; kind = 1; focus.clearFocus()
                com.ninonime.app.ui.common.NnToast.show("NinoNime terbuka. Selamat menonton!")
            } catch (e: Exception) {
                msg = e.message ?: "Keypass tidak valid."; kind = -1; busy = false
                shaker.shake()
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().imePadding().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(56.dp))
        Image(painterResource(R.drawable.logo), "NinoNime", Modifier.height(48.dp))
        Spacer(Modifier.height(28.dp))
        Column(
            Modifier
                .widthIn(max = 460.dp).fillMaxWidth()
                .graphicsLayer { translationX = shaker.x.value * density }
                .clip(RoundedCornerShape(26.dp)).background(Nn.S1)
                .border(1.dp, if (kind == 1) Nn.Ok.copy(alpha = .6f) else Color.White.copy(alpha = .06f), RoundedCornerShape(26.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val icBg = if (kind == 1) Brush.linearGradient(listOf(Color(0xFF2FBF71), Color(0xFF1B7F4C))) else Brush.linearGradient(listOf(Nn.Red, Color(0xFF8E1A3F)))
            val icScale by animateFloatAsState(if (kind == 1) 1.12f else 1f, tween(450, easing = CubicBezierEasing(.2f, .9f, .3f, 1.4f)), label = "kpIc")
            Box(Modifier.size(58.dp).graphicsLayer { scaleX = icScale; scaleY = icScale }.clip(RoundedCornerShape(20.dp)).background(icBg), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get(if (kind == 1) "check" else "key", 2f), null, tint = Color.White, modifier = Modifier.size(26.dp))
            }
            Text("Masukkan keypass", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 14.dp))
            Text(
                "NinoNime dibuka dengan keypass. Cukup sekali, setelah itu tersimpan di halaman Akun.",
                style = MaterialTheme.typography.bodyMedium, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
            )
            NnField(
                "", code,
                onChange = { v ->
                    val (t, full) = fmtKeypass(v); code = t
                    if (!busy) { msg = ""; kind = 0 }
                    if (full) check()
                },
                placeholder = "NK-XXXX-XXXX-XXXX", leading = "key",
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                textStyle = TextStyle(fontFamily = Jakarta, fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, color = Nn.Tx),
            )
            if (msg.isNotEmpty()) Text(
                msg, style = MaterialTheme.typography.bodySmall,
                color = when (kind) { 1 -> Nn.Ok; -1 -> Nn.RedT; else -> Nn.Mu },
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp),
            )
            Spacer(Modifier.height(18.dp))
            var waBusy by remember { mutableStateOf(false) }
            Row(
                Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = !waBusy) {
                waBusy = true
                scope.launch {
                    try {
                        val (act, _) = Account.requestActivation()      // email sengaja tidak ikut dikirim ke chat bot
                        val text = "Kode aktivasi : ```$act```\n\n⚠️ Jangan hapus atau ubah pesan ini. Langsung kirim saja."
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$WA_BOT?text=" + Uri.encode(text))))
                    } catch (e: Exception) {
                        com.ninonime.app.ui.common.NnToast.show(e.message ?: "Gagal membuka WhatsApp.")
                    }
                    delay(400); waBusy = false
                }
            }.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(NnIcons.get("wa", 2f), null, tint = Nn.Gold, modifier = Modifier.size(16.dp))
                Text(if (waBusy) "Membuka…" else "Belum mempunyai keypass", color = Nn.Gold, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, textDecoration = TextDecoration.Underline)
            }
            Text(
                "Kirim pesan ke bot WhatsApp, lalu salin kode keypass yang dibalas bot di bawah pesan itu. Setelah itu kembali ke aplikasi dan tempel kodenya di kolom di atas.",
                style = MaterialTheme.typography.bodySmall, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
            )
        }
        Spacer(Modifier.height(140.dp))
    }
}
