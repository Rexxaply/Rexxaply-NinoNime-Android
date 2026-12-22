package com.ninonime.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Account
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.PcLogin
import com.ninonime.app.data.PcLoginCode
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private sealed interface Step { data object Scan : Step; data class Ask(val code: String, val device: String) : Step; data class Done(val device: String, val ok: Boolean) : Step }

/** Halaman Akun → Masuk di PC: pindai (atau tulis) kode dari layar PC, lalu setujui. */
@Composable
internal fun PcLoginPage(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<Step>(Step.Scan) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true; err = null
        scope.launch {
            try { block() } catch (e: CancellationException) { throw e } catch (e: ApiError) { err = e.message } catch (e: Exception) { err = "Belum berhasil. Periksa koneksi internetmu." } finally { busy = false }
        }
    }
    suspend fun look(code: String) { step = Step.Ask(code, PcLogin.look(code)) }

    AnimatedContent(step, transitionSpec = { fadeIn(tween(220, 60)) togetherWith fadeOut(tween(110)) }, label = "pc") { s ->
        when (s) {
            Step.Scan -> ScanStep(busy, err, onScan = {
                run {
                    when (val r = PcLogin.scan(ctx)) {
                        is PcLogin.Scan.Found -> look(r.code)
                        PcLogin.Scan.NotOurs -> err = "Itu bukan kode dari NinoNime PC."
                        PcLogin.Scan.Unavailable -> err = "Pemindai belum siap di HP ini. Coba sebentar lagi, atau tulis kodenya di bawah."
                        PcLogin.Scan.Cancelled -> Unit
                    }
                }
            }, onCode = { code -> run { look(code) } })
            is Step.Ask -> AskStep(s.device, busy, err) { ok -> run { try { PcLogin.answer(s.code, ok); step = Step.Done(s.device, ok) } catch (e: ApiError) { step = Step.Scan; throw e } } }
            is Step.Done -> DoneStep(s, onDone)
        }
    }
}

@Composable
private fun ScanStep(busy: Boolean, err: String?, onScan: () -> Unit, onCode: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val code = PcLoginCode.parse(text)
    PcCard {
        Badge("tv", Nn.Gold)
        Text("Buka NinoNime di PC", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text("Kode QR tampil di layar masuknya. Pindai kode itu untuk masuk di PC tanpa menulis password.", style = MaterialTheme.typography.bodyMedium, color = Nn.Mu, textAlign = TextAlign.Center)
        NnButton("Pindai kode QR", onScan, busy = busy && code == null, enabled = !busy)
        NnField(
            "Atau tulis kodenya", text, { text = it.uppercase().take(9) }, placeholder = "ABCD-2345", leading = "key",
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            actions = KeyboardActions(onDone = { code?.let(onCode) }),
        )
        if (code != null) NnButton("Lanjut", { onCode(code) }, primary = false, busy = busy)
        PcError(err)
    }
}

/** Nama PC ditampilkan supaya pengguna tahu apa yang disetujui: QR kiriman orang lain akan membuka akunnya di PC orang itu. */
@Composable
private fun AskStep(device: String, busy: Boolean, err: String?, onAnswer: (Boolean) -> Unit) = PcCard {
    Badge("shield", Nn.Gold)
    Text("Masuk di $device?", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    Text("PC ini akan membuka akun ${Account.displayName}, lengkap dengan favorit dan riwayatmu.", style = MaterialTheme.typography.bodyMedium, color = Nn.Soft, textAlign = TextAlign.Center)
    Text("Setujui hanya kalau kodenya ada di layar PC di depanmu. Kalau kode itu dikirim orang lain, tolak.", style = MaterialTheme.typography.bodyMedium, color = Nn.Mu, textAlign = TextAlign.Center)
    PcError(err)
    NnButton("Setujui", { onAnswer(true) }, busy = busy)
    NnButton("Tolak", { onAnswer(false) }, primary = false, enabled = !busy)
}

@Composable
private fun DoneStep(s: Step.Done, onDone: () -> Unit) = PcCard {
    Badge(if (s.ok) "check" else "x", if (s.ok) Nn.Ok else Nn.RedT)
    Text(if (s.ok) "Disetujui" else "Ditolak", style = MaterialTheme.typography.titleLarge)
    Text(
        if (s.ok) "NinoNime di ${s.device} sedang membuka akunmu. Untuk mengakhirinya, pilih Keluar di PC itu." else "${s.device} tidak jadi masuk ke akunmu.",
        style = MaterialTheme.typography.bodyMedium, color = Nn.Mu, textAlign = TextAlign.Center,
    )
    NnButton("Selesai", onDone)
}

@Composable
private fun PcCard(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Nn.S1).padding(22.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content,
)

@Composable
private fun Badge(icon: String, tint: Color) = Box(Modifier.size(64.dp).clip(CircleShape).background(tint.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
    Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(28.dp))
}

@Composable
private fun PcError(text: String?) { if (text != null) Text(text, style = MaterialTheme.typography.bodySmall, color = Nn.RedT, textAlign = TextAlign.Center) }
