package com.ninonime.app.ui.auth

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ninonime.app.R
import com.ninonime.app.data.Account
import com.ninonime.app.data.RealName
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.common.Shaker
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/**
 * Gerbang Nama Asli: akun yang sudah punya keypass tetapi belum mengisi nama asli ditahan di sini sampai selesai
 * (Account.needName). Nama disimpan pribadi di server dan tidak tampil ke pengguna lain.
 */
@Composable
fun NameGateScreen() {
    var name by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val shaker = remember { Shaker() }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val density = LocalDensity.current.density

    fun save() {
        if (busy) return
        RealName.error(name)?.let { msg = it; scope.launch { shaker.shake() }; return }
        busy = true; msg = "Menyimpan…"
        scope.launch {
            try {
                Account.saveRealName(name)
                focus.clearFocus()
                com.ninonime.app.ui.common.NnToast.show("Terima kasih! NinoNime terbuka.")
            } catch (e: Exception) {
                msg = e.message ?: "Gagal menyimpan nama asli."; busy = false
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
                .border(1.dp, Color.White.copy(alpha = .06f), RoundedCornerShape(26.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(58.dp).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(Nn.Red, Color(0xFF8E1A3F)))),
                contentAlignment = Alignment.Center,
            ) { Icon(NnIcons.get("user", 2f), null, tint = Color.White, modifier = Modifier.size(26.dp)) }
            Text("Isi nama asli", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 14.dp))
            Text(
                "Untuk memakai NinoNime, tuliskan nama aslimu. Nama ini hanya tersimpan di database dan tidak tampil ke pengguna lain.",
                style = MaterialTheme.typography.bodyMedium, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
            )
            NnField(
                "", name,
                onChange = { name = it.take(RealName.MAX + 10); if (!busy) msg = "" },
                placeholder = "Nama asli", leading = "user",
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, autoCorrectEnabled = false),
            )
            if (msg.isNotEmpty()) Text(
                msg, style = MaterialTheme.typography.bodySmall,
                color = if (busy) Nn.Mu else Nn.RedT,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp),
            )
            Spacer(Modifier.height(18.dp))
            NnButton("Simpan & buka NinoNime", onClick = { save() }, modifier = Modifier.fillMaxWidth(), busy = busy, enabled = !busy && RealName.error(name) == null)
            Text(
                "Nama asli bisa diubah lagi sehari setelah disimpan.",
                style = MaterialTheme.typography.bodySmall, color = Nn.Mu, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp),
            )
        }
        Spacer(Modifier.height(140.dp))
    }
}
