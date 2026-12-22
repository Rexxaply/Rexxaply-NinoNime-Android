package com.ninonime.desktop.ui.auth.scan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.PcLoginCode
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.auth.LocalAuthLayout
import com.ninonime.desktop.ui.common.GhostButton

/** Masuk dengan memindai QR dari aplikasi HP yang sudah masuk. */
@Composable
fun ScanPanel() {
    var turn by remember { mutableIntStateOf(0) }
    val flow = remember(turn) { ScanFlow(ServerPcLogin) }
    LaunchedEffect(flow) { flow.run() }
    ScanContent(flow.state) { turn++ }
}

@Composable
fun ScanContent(state: ScanState, onRetry: () -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
    Text("Masuk lewat HP", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    QrTile(state, LocalAuthLayout.current.qr)
    // tingginya dijaga supaya kartu tidak berubah ukuran saat keadaannya berganti
    Column(Modifier.fillMaxWidth().heightIn(min = 92.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        when (state) {
            is ScanState.Stopped -> {
                Text(state.title, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                Text(state.text, fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Mu, textAlign = TextAlign.Center)
                if (state.retry) GhostButton("Buat kode baru", icon = "refresh", onClick = onRetry)
            }
            is ScanState.Seen -> Hint("Sudah dipindai. Ketuk Setujui di HP untuk masuk.")
            is ScanState.Opening -> Hint("Disetujui. Sebentar lagi masuk.")
            else -> {
                Text(buildAnnotatedString {
                    append("Di aplikasi NinoNime, buka "); bold("Akun"); append(" lalu "); bold("Masuk di PC"); append(", dan arahkan kamera ke kode ini.")
                }, fontSize = 13.5.sp, lineHeight = 20.sp, color = Nn.Mu, textAlign = TextAlign.Center)
                if (state is ScanState.Ready) Text(buildAnnotatedString { append("Tanpa kamera, tulis "); bold(PcLoginCode.pretty(state.code)) }, fontSize = 13.5.sp, color = Nn.Mu)
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, fontSize = 13.5.sp, lineHeight = 20.sp, color = Nn.Soft, textAlign = TextAlign.Center)

private fun androidx.compose.ui.text.AnnotatedString.Builder.bold(text: String) = withStyle(SpanStyle(color = Nn.Tx, fontWeight = FontWeight.Bold)) { append(text) }
