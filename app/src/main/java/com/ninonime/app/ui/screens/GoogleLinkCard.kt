package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Account
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.auth.GoogleLogo
import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnTextButton
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Kartu "Akun Google (Opsional)" di halaman Akun: status tautan dari identities akun (GET /auth/v1/user),
 * tombol Tautkan (Manual Linking + PKCE lewat Chrome Custom Tab) dan Putuskan tautan (dikonfirmasi; dinonaktifkan bila Google satu-satunya cara masuk).
 */
@Composable
fun GoogleLinkCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var ids by remember { mutableStateOf<List<Supa.Identity>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var askUnlink by remember { mutableStateOf(false) }
    val tick = Account.googleTick
    // dimuat saat dibuka dan tiap tautan berubah (googleTick naik saat tautan balik dari Custom Tab selesai diproses)
    LaunchedEffect(tick) {
        msg = null            // pesan "Selesaikan di browser…" tidak boleh tertinggal setelah tautan selesai
        failed = false
        try { ids = Account.identities() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { failed = true }
    }
    val list = ids
    val google = list?.firstOrNull { it.provider == "google" }
    val canUnlink = google != null && (list?.size ?: 0) >= 2
    val shape = RoundedCornerShape(20.dp)

    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Nn.S1.copy(alpha = .62f))
            .background(Brush.linearGradient(listOf(Color(0x26FFFFFF), Color(0x0AFFFFFF))))     // kilau kaca
            .border(1.dp, Color(0x1FFFFFFF), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) { GoogleLogo(Modifier.size(20.dp)) }
            Column(Modifier.weight(1f)) {
                Text("Akun Google (Opsional)", style = MaterialTheme.typography.titleSmall)
                Text(
                    when {
                        list == null && !failed -> "Memeriksa status…"
                        failed -> "Status belum bisa dimuat."
                        google != null -> "Tertaut" + (google.email?.let { " · $it" } ?: "")
                        else -> "Belum ditautkan. Bisa masuk dengan Google di lain waktu."
                    },
                    style = MaterialTheme.typography.bodySmall, color = if (google != null) Nn.Ok else Color.Unspecified,
                )
            }
        }
        if (list != null && google == null) {
            NnButton("Tautkan Google", {
                if (!busy) {
                    busy = true; msg = null
                    scope.launch {
                        try { Account.startGoogleLink(ctx); msg = "Selesaikan di browser, lalu kembali ke NinoNime." }
                        catch (e: CancellationException) { throw e }
                        catch (e: ApiError) { msg = e.message } catch (e: Exception) { msg = "Gagal membuka browser. Coba lagi." }
                        busy = false
                    }
                }
            }, busy = busy)
        } else if (google != null) {
            NnButton("Putuskan tautan", { askUnlink = true }, primary = false, enabled = canUnlink && !busy)
            if (!canUnlink) Text("Google adalah satu-satunya cara masuk, jadi tautan tidak bisa diputus supaya akunmu tidak terkunci.", style = MaterialTheme.typography.bodySmall)
        } else if (failed) {
            NnButton("Coba lagi", { scope.launch { failed = false; try { ids = Account.identities() } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true } } }, primary = false)
        }
        msg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.startsWith("Selesaikan")) Nn.Mu else Nn.RedT) }
    }

    if (askUnlink && google != null) NnAlert(
        iconName = "shield", danger = true,
        onDismissRequest = { askUnlink = false }, containerColor = Nn.S2,
        title = { Text("Putuskan tautan Google?", style = MaterialTheme.typography.titleMedium) },
        text = { Text("Kamu tidak bisa lagi masuk dengan Google. Akun dan datamu tetap ada dan bisa dipakai masuk dengan password.", style = MaterialTheme.typography.bodyMedium) },
        dismissButton = { NnTextButton({ askUnlink = false }) { Text("Batal") } },
        confirmButton = {
            NnTextButton({
                askUnlink = false; busy = true; msg = null
                scope.launch {
                    try { Account.unlinkIdentity(google.identityId); NnToast.show("Tautan Google diputus") }
                    catch (e: CancellationException) { throw e }
                    catch (e: ApiError) { msg = e.message } catch (e: Exception) { msg = "Gagal memutus tautan. Coba lagi." }
                    busy = false
                }
            }) { Text("Putuskan") }
        },
    )
}
