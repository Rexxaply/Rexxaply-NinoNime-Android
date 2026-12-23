package com.ninonime.desktop.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.PLAYER_SHORTCUTS
import com.ninonime.desktop.nav.READER_SHORTCUTS
import com.ninonime.desktop.nav.SHORTCUTS
import com.ninonime.desktop.nav.Shortcut
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn

/** Daftar pintasan papan ketik (F1), tampil di atas halaman mana pun. Klik di luar atau Esc menutupnya. */
@Composable
fun ShortcutSheet() {
    val nav = LocalNavigator.current
    AnimatedVisibility(nav.help, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .62f)).clickable(remember { MutableInteractionSource() }, null) { nav.help = false }.padding(20.dp), Alignment.Center) {
            val shape = RoundedCornerShape(26.dp)
            Column(
                Modifier.animateEnterExit(scaleIn(spring(dampingRatio = .75f, stiffness = 400f), .92f), scaleOut(targetScale = .96f)).widthIn(max = 720.dp).fillMaxWidth()
                    .background(Nn.S1, shape).border(1.dp, Nn.Line, shape).clickable(remember { MutableInteractionSource() }, null) {}.verticalScroll(rememberScrollState()).padding(26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Tombol pintasan", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    IconBtn("x", "Tutup") { nav.help = false }
                }
                SHORTCUTS.chunked(if (LocalMetrics.current.compact) 1 else 2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) { row.forEach { Line(it, Modifier.weight(1f)) } }
                }
                for ((title, keys) in listOf("Saat menonton" to PLAYER_SHORTCUTS, "Saat membaca komik" to READER_SHORTCUTS)) {
                    Text(title, Modifier.padding(top = 10.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    keys.chunked(if (LocalMetrics.current.compact) 1 else 2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) { row.forEach { Line(it, Modifier.weight(1f)) } }
                    }
                }
                Text("Baris sampul bisa digenggam lalu digeser dengan tetikus.", fontSize = 13.sp, color = Nn.Mu)
            }
        }
    }
}

@Composable
private fun Line(s: Shortcut, modifier: Modifier) = Row(modifier.heightIn(min = 38.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Text(s.text, fontSize = 14.sp, color = Nn.Soft)
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { s.keys.forEach { KeyCap(it) } }
}

/** Gambar satu tombol papan ketik. */
@Composable
fun KeyCap(text: String, small: Boolean = false) = Box(
    Modifier.background(Color(0xFF0A0F17), RoundedCornerShape(8.dp)).padding(bottom = if (small) 1.5.dp else 2.5.dp).background(Nn.S2, RoundedCornerShape(8.dp)).border(1.dp, Nn.Line, RoundedCornerShape(8.dp))
        .widthIn(min = if (small) 22.dp else 32.dp).padding(horizontal = if (small) 6.dp else 9.dp, vertical = if (small) 2.dp else 5.dp), Alignment.Center,
) { Text(text, fontSize = if (small) 10.5.sp else 12.5.sp, fontWeight = FontWeight.Bold, color = if (small) Nn.Mu else Nn.Tx) }
